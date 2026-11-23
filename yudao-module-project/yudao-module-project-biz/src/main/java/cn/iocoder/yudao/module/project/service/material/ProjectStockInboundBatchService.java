package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockInboundBatchMapper.Source;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 已确认入库来源与原库存流水的批次化，只加入调用方事务，不重复记库存。 */
@Service
@Slf4j
public class ProjectStockInboundBatchService {
    @Resource private ProjectStockInboundBatchMapper sourceMapper;
    @Resource private ProjectStockBatchMapper batchMapper;
    @Resource private ProjectStockFifoMapper fifoMapper;
    @Resource private ProjectWarehouseService warehouseService;
    @Resource private ProjectUnifiedStockService unifiedStockService;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public List<Long> createForInbound(String sourceType, Long sourceDocumentId, Long warehouseId) {
        return verifyInbound(sourceType, sourceDocumentId, warehouseId, true, false);
    }

    /** 调用方须持有源单锁且在本事务首次完成确认；已有确认单必须走原当前读核验入口。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public List<Long> createForNewlyConfirmedInbound(String sourceType, Long sourceDocumentId, Long warehouseId) {
        return verifyInbound(sourceType, sourceDocumentId, warehouseId, true, true);
    }

    /** 冲销资格只验证完整既有批次，禁止借此为历史单据补建批次。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public List<Long> requireExistingForInbound(String sourceType, Long sourceDocumentId, Long warehouseId) {
        return verifyInbound(sourceType, sourceDocumentId, warehouseId, false, false);
    }

    private List<Long> verifyInbound(String sourceType, Long sourceDocumentId, Long warehouseId,
            boolean allowCreate, boolean newlyConfirmed) {
        try {
            boolean purchase = ProjectBizTypeConstants.PURCHASE_INBOUND.equals(sourceType);
            require(purchase || ProjectBizTypeConstants.PRODUCT_INBOUND.equals(sourceType), "不支持该来源类型");
            Long tenant = TenantContextHolder.getTenantId();
            require(tenant != null && tenant >= 0, "当前租户信息缺失");
            require(positive(sourceDocumentId) && positive(warehouseId), "来源单据或仓库编号无效");
            // 沿原确认流程先锁主单和明细；其后仓S → 物料按ID X → 余额 → 原流水/批次。
            List<Source> sources = purchase ? sourceMapper.lockPurchaseSources(tenant, sourceDocumentId)
                    : sourceMapper.lockProductSources(tenant, sourceDocumentId);
            require(!sources.isEmpty(), "原单或明细不存在、不属于当前租户或已删除");
            sources.sort(Comparator.comparing(Source::getSourceId));
            validateSources(tenant, sourceDocumentId, warehouseId, purchase, sources);
            ProjectWarehouseDO warehouse = warehouseService.requireAvailable(warehouseId, "入库来源批次生成");
            Map<Long, ProjectMaterialDO> materials = new TreeMap<>();
            for (Source source : sources) {
                require(Objects.equals(warehouse.getCode(), source.getWarehouseCode()), "来源行仓库标识与当前仓库不一致");
                materials.put(source.getMaterialId(), null);
            }
            for (Long material : materials.keySet()) materials.put(material, unifiedStockService.lockMaterial(material));
            for (Long material : materials.keySet()) fifoMapper.lockBalances(tenant, material);
            List<ProjectStockLedgerDO> ledgers = sourceMapper.lockLedgers(tenant, sourceType, sourceDocumentId);
            Map<Long, ProjectStockLedgerDO> byLine = validateLedgers(tenant, sourceType, sources, ledgers);
            // 首次确认直接INSERT，唯一冲突整单回滚，避免锁空来源范围后并发插入互相等待。
            List<ProjectStockBatchDO> existing = newlyConfirmed ? Collections.emptyList()
                    : sourceMapper.lockBatches(tenant, sourceType, sourceDocumentId);
            boolean created = existing.isEmpty();
            require(allowCreate || !created, "原单缺少已建立批次，不能推断历史耗用或补建批次");
            if (created) {
                List<Long> insertedIds = new ArrayList<>();
                for (Source source : sources) {
                    ProjectStockLedgerDO ledger = byLine.get(source.getSourceId());
                    ProjectMaterialDO material = materials.get(source.getMaterialId());
                    ProjectStockBatchDO batch = ProjectStockBatchDO.builder().sourceType(sourceType)
                            .sourceId(source.getSourceId()).sourceDocumentId(sourceDocumentId)
                            .purchasePlanItemId(source.getPurchasePlanItemId()).stockLedgerId(ledger.getId())
                            .warehouseId(warehouseId).warehouseCode(source.getWarehouseCode()).warehouseName(ledger.getWarehouseName())
                            .materialId(source.getMaterialId()).materialCode(material.getMaterialCode()).materialName(source.getMaterialName())
                            .specModel(purchase && source.getSpecModel() == null ? material.getSpecModel() : source.getSpecModel()).unit(source.getUnit())
                            // 单据入库日期才是FIFO时间；系统确认时间保留在关联原单供审计。
                            .inboundTime(source.getInboundDate().atStartOfDay()).inboundQty(source.getQty()).remainingQty(source.getQty())
                            .originalUnitPrice(source.getUnitPrice()).originalTaxRate(source.getTaxRate()).originalNetUnitPrice(source.getNetUnitPrice())
                            .effectiveGrossUnitPrice(source.getUnitPrice()).effectiveTaxRate(source.getTaxRate()).effectiveNetUnitPrice(source.getNetUnitPrice())
                            .effectiveUnitPrice(ProjectTaxMoney.effective(source.getUnitPrice(),source.getNetUnitPrice())).priceVersion(0).build();
                    batch.setTenantId(tenant);
                    batch.setCreator(ledger.getCreator());
                    batch.setUpdater(ledger.getCreator());
                    require(batchMapper.insert(batch) == 1, "批次写入数量异常，已取消操作");
                    insertedIds.add(batch.getId());
                }
                existing = newlyConfirmed ? readNewlyCreatedBatches(tenant, sourceType, sourceDocumentId, insertedIds)
                        : sourceMapper.lockBatches(tenant, sourceType, sourceDocumentId);
            }
            List<Long> ids = verifyStored(tenant, sourceType, sources, byLine, existing, created);
            log.info("入库来源批次生成完成：来源类型={}，原单={}，仓库={}，批次数量={}", sourceType, sourceDocumentId, warehouseId, ids.size());
            return ids;
        } catch (ServiceException ex) {
            log.warn("入库来源批次生成失败：{}", ex.getMessage());
            if (ex.getMessage() != null && ex.getMessage().startsWith("入库来源批次生成失败：")) throw ex;
            throw failure(ex.getMessage());
        } catch (Exception ex) {
            log.error("入库来源批次生成失败：原单、流水或批次数据库操作异常，已取消操作", ex);
            throw failure("原单、流水或批次数据库操作异常，已取消操作，请联系管理员核对");
        }
    }

    private List<ProjectStockBatchDO> readNewlyCreatedBatches(Long tenant, String type, Long document, List<Long> insertedIds) {
        Set<Long> expected = new HashSet<>();
        List<ProjectStockBatchDO> batches = new ArrayList<>();
        for (Long id : insertedIds) {
            require(positive(id) && expected.add(id), "首建批次返回编号无效或重复");
            ProjectStockBatchDO batch = fifoMapper.lockBatch(tenant, id);
            require(batch != null, "首建批次写入后记录缺失");
            batches.add(batch);
        }
        // 仅用于持源单锁的合法首建：本事务已写入的行可见；不替代重放所需的当前读。
        // 全量保留deleted事实，禁止接纳额外批次或静默部分补建。
        List<ProjectStockBatchDO> stored = sourceMapper.selectBatchesForDocument(tenant, type, document);
        Set<Long> actual = new HashSet<>();
        for (ProjectStockBatchDO batch : stored) actual.add(batch.getId());
        require(stored.size() == insertedIds.size() && expected.equals(actual), "首建批次与原单实际批次集合不一致");
        return batches;
    }

    private void validateSources(Long tenant, Long document, Long warehouse, boolean purchase, List<Source> sources) {
        BigDecimal total = BigDecimal.ZERO;
        Set<Long> ids = new HashSet<>();
        for (Source source : sources) {
            require(Objects.equals(tenant, source.getTenantId()) && Objects.equals(document, source.getSourceDocumentId())
                    && positive(source.getSourceId()) && ids.add(source.getSourceId()), "原单与明细关联不完整或重复");
            require(ProjectInboundStatusEnum.CONFIRMED.getStatus().equals(source.getStatus())
                    && !Boolean.TRUE.equals(source.getReversed()) && source.getReverseSourceId() == null,
                    "来源单据尚未确认或已冲销");
            require(source.getInboundDate() != null && positive(source.getConfirmUserId()) && source.getConfirmTime() != null,
                    "来源入库日期或确认审计记录缺失");
            require(Objects.equals(warehouse, source.getWarehouseId()) && positive(source.getMaterialId()), "来源行仓库或物料不一致");
            require(!purchase || positive(source.getPurchasePlanItemId()), "采购来源明细关联缺失");
            require(source.getMaterialName() != null && !source.getMaterialName().trim().isEmpty(), "来源物料名称缺失");
            require(source.getQty() != null && source.getQty().signum() > 0 && fits(source.getQty(), 14, 4), "来源数量无效或超出精度");
            require(source.getUnitPrice() != null && source.getUnitPrice().signum() >= 0 && fits(source.getUnitPrice(), 16, 8), "来源单价缺失、为负或超出精度");
            require(decimalEquals(source.getQty().multiply(source.getUnitPrice()), source.getAmount()), "原行金额精度与数量乘单价不一致，已取消操作");
            BigDecimal rate=ProjectTaxMoney.rate(source.getTaxRate(),"入库来源批次生成");
            require(sameDecimal(source.getNetUnitPrice(),ProjectTaxMoney.net(source.getUnitPrice(),rate))
                    && sameDecimal(source.getNetAmount(),ProjectTaxMoney.net(source.getAmount(),rate)),"原行税后价或金额与税率不一致");
            total = total.add(source.getQty());
        }
        require(decimalEquals(total, sources.get(0).getTotalQty()), "原单总数量与来源行不一致");
    }

    private Map<Long, ProjectStockLedgerDO> validateLedgers(Long tenant, String type, List<Source> sources, List<ProjectStockLedgerDO> ledgers) {
        require(ledgers.size() == sources.size(), "来源原流水数量不完整或存在额外流水");
        Map<Long, ProjectStockLedgerDO> byLine = new HashMap<>();
        for (ProjectStockLedgerDO ledger : ledgers) require(byLine.put(ledger.getBizItemId(), ledger) == null, "来源原流水行重复");
        for (Source source : sources) {
            ProjectStockLedgerDO ledger = byLine.get(source.getSourceId());
            require(ledger != null && Objects.equals(tenant, ledger.getTenantId()) && type.equals(ledger.getBizType())
                    && Objects.equals(source.getSourceDocumentId(), ledger.getBizId())
                    && Objects.equals(source.getSourceNo(), ledger.getBizNo())
                    && Objects.equals(source.getProjectId(), ledger.getProjectId())
                    && Objects.equals(source.getMaterialId(), ledger.getMaterialId())
                    && Objects.equals(source.getWarehouseCode(), ledger.getWarehouseCode())
                    && "in".equals(ledger.getDirection()) && !Boolean.TRUE.equals(ledger.getReverseFlag())
                    && ledger.getReverseSourceId() == null && !Boolean.TRUE.equals(ledger.getDeleted()), "来源行与原库存流水关联不一致");
            require(decimalEquals(source.getQty(), ledger.getChangeQty()) && decimalEquals(source.getUnitPrice(), ledger.getUnitPrice())
                    && decimalEquals(source.getAmount(), ledger.getAmount()), "原库存流水数量、单价或金额精度与来源行不一致");
            require(sameDecimal(source.getTaxRate(),ledger.getTaxRate())
                    && sameDecimal(source.getNetUnitPrice(),ledger.getNetUnitPrice())
                    && sameDecimal(source.getNetUnitPrice()==null?null:source.getQty().multiply(source.getNetUnitPrice()),ledger.getNetAmount()),
                    "原库存流水与来源行价税不一致");
            require(ledger.getCreator() != null && ledger.getCreator().matches("[1-9][0-9]*")
                    && ledger.getCreateTime() != null && ledger.getWarehouseName() != null, "原库存流水操作审计或仓库快照缺失");
        }
        return byLine;
    }

    private List<Long> verifyStored(Long tenant, String type, List<Source> sources,
            Map<Long, ProjectStockLedgerDO> ledgers, List<ProjectStockBatchDO> batches, boolean created) {
        require(batches.size() == sources.size(), "已存批次与来源行数量不一致");
        Map<Long, ProjectStockBatchDO> bySource = new HashMap<>();
        for (ProjectStockBatchDO batch : batches) require(bySource.put(batch.getSourceId(), batch) == null, "已存批次来源重复");
        List<Long> ids = new ArrayList<>();
        for (Source source : sources) {
            ProjectStockBatchDO batch = bySource.get(source.getSourceId());
            require(batch != null && Objects.equals(tenant, batch.getTenantId()) && type.equals(batch.getSourceType())
                    && Objects.equals(source.getSourceDocumentId(), batch.getSourceDocumentId())
                    && Objects.equals(source.getPurchasePlanItemId(), batch.getPurchasePlanItemId())
                    && Objects.equals(ledgers.get(source.getSourceId()).getId(), batch.getStockLedgerId())
                    && Objects.equals(source.getWarehouseId(), batch.getWarehouseId())
                    && Objects.equals(source.getWarehouseCode(), batch.getWarehouseCode())
                    && Objects.equals(source.getMaterialId(), batch.getMaterialId())
                    && source.getInboundDate().atStartOfDay().equals(batch.getInboundTime())
                    && decimalEquals(source.getQty(), batch.getInboundQty())
                    && decimalEquals(source.getUnitPrice(), batch.getOriginalUnitPrice())
                    && sameDecimal(source.getTaxRate(),batch.getOriginalTaxRate())
                    && sameDecimal(source.getNetUnitPrice(),batch.getOriginalNetUnitPrice()), "已存批次原始事实与来源行或原流水不一致");
            if (created) require(decimalEquals(source.getQty(), batch.getRemainingQty())
                    && decimalEquals(ProjectTaxMoney.effective(source.getUnitPrice(),source.getNetUnitPrice()), batch.getEffectiveUnitPrice())
                    && Integer.valueOf(0).equals(batch.getPriceVersion()), "新批次剩余量或有效价格精度与来源不一致");
            // 剩余数量和有效价格属于后续耗用/调价事实，重放只核原始快照，绝不覆盖。
            ids.add(batch.getId());
        }
        return ids;
    }

    private boolean fits(BigDecimal value, int integers, int fractions) {
        return value.scale() <= fractions && (long) value.precision() - value.scale() <= integers;
    }

    private boolean decimalEquals(BigDecimal first, BigDecimal second) {
        return first != null && second != null && first.compareTo(second) == 0;
    }
    private boolean sameDecimal(BigDecimal first,BigDecimal second) {
        return first==null?second==null:decimalEquals(first,second);
    }

    private boolean positive(Long value) { return value != null && value > 0; }

    private void require(boolean valid, String reason) { if (!valid) throw failure(reason); }

    private ServiceException failure(String reason) {
        return new ServiceException(BAD_REQUEST.getCode(), "入库来源批次生成失败：" + reason);
    }
}
