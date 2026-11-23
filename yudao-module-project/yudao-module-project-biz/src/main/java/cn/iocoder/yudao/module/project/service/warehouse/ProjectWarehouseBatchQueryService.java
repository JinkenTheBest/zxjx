package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseBatchPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseBatchRespVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseBatchRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchFactsMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchFactsMapper.SourceFact;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchTraceDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockFifoReversalService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchTraceService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Supplier;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 本仓批次只读组装；业务关联由Trace核验，余额、原始耗用与有效价格各自保留。 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class ProjectWarehouseBatchQueryService {
    private static final String NODE = "仓库批次查询失败：";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    @Resource private ProjectStockBatchFactsMapper factsMapper;
    @Resource private ProjectStockBatchTraceService traceService;
    @Resource private ProjectWarehouseMapper warehouseMapper;
    @Resource private AdminUserApi userApi;
    @Resource private ProjectStockFifoReversalService fifoReversalService;

    public PageResult<ProjectWarehouseBatchRespVO> getBatchPage(ProjectWarehouseBatchPageReqVO request) {
        return read(() -> {
            if (request == null) throw failure("分页参数不正确");
            Long warehouseId = id(request.getWarehouseId()), materialId = id(request.getMaterialId());
            Integer page = request.getPageNo(), size = request.getPageSize();
            if (page == null || page < 1 || size == null || size < 1 || size > 200) throw failure("分页参数不正确");
            Long tenant = tenant();
            warehouse(tenant, warehouseId);
            if (factsMapper.selectMaterial(tenant, materialId) == null) throw failure("物料不存在或不属于当前租户");
            long total = factsMapper.countBatches(tenant, warehouseId, materialId);
            List<ProjectWarehouseBatchRespVO> rows = new ArrayList<>();
            for (Long batchId : factsMapper.selectBatchIds(tenant, warehouseId, materialId, (page.longValue() - 1) * size, size)) {
                ProjectStockBatchTraceDTO trace = traceService.traceBatch(warehouseId, batchId);
                if (!Objects.equals(materialId, trace.getBatch().getMaterialId())) throw failure("批次来源记录缺失或关联不一致");
                rows.add(fillRow(new ProjectWarehouseBatchRespVO(), tenant, trace, fifoReversalService.readReversals(trace.getConsumptions())));
            }
            fillNames(rows);
            return new PageResult<>(rows, total);
        });
    }

    public Detail getBatchDetail(String warehouseId, String batchId) {
        return read(() -> {
            Long warehouseKey = id(warehouseId), batchKey = id(batchId), tenant = tenant();
            ProjectWarehouseDO warehouse = warehouse(tenant, warehouseKey);
            ProjectStockBatchTraceDTO trace = traceService.traceBatch(warehouseKey, batchKey);
            ProjectStockBatchDO batch = trace.getBatch();
            if (factsMapper.selectMaterial(tenant, batch.getMaterialId()) == null) throw failure("物料不存在或不属于当前租户");
            Map<Long, ProjectStockLedgerDO> reversals = fifoReversalService.readReversals(trace.getConsumptions());
            Detail result = (Detail) fillRow(new Detail(), tenant, trace, reversals);
            ProjectStockBalanceDO balance = factsMapper.selectBalance(tenant, warehouse.getCode(), batch.getMaterialId());
            if (balance == null || balance.getCurrentQty() == null || balance.getAvailableQty() == null) {
                throw failure("库存余额记录缺失或不完整");
            }
            result.setCurrentStock(decimal(balance.getCurrentQty()));
            result.setAvailableStock(decimal(balance.getAvailableQty()));
            result.setStockLedgerId(requiredId(batch.getStockLedgerId()));
            result.setPurchasePlanItemId(optionalId(batch.getPurchasePlanItemId()));
            List<Consumption> consumptions = new ArrayList<>();
            for (ProjectStockBatchConsumptionDO use : trace.getConsumptions()) consumptions.add(consumption(tenant, use, reversals.get(use.getStockLedgerId())));
            result.setConsumptions(consumptions);
            List<PriceRevision> revisions = new ArrayList<>();
            for (ProjectStockBatchPriceRevisionDO revision : trace.getPriceRevisions()) {
                PriceRevision row = new PriceRevision();
                row.setRevisionId(requiredId(revision.getId()));
                if (revision.getVersion() == null) throw failure("批次事实记录不完整");
                row.setVersion(revision.getVersion()); row.setCostAdjustmentId(requiredId(revision.getCostAdjustmentId()));
                row.setBeforeUnitPrice(decimal(revision.getBeforeUnitPrice())); row.setAfterUnitPrice(decimal(revision.getAfterUnitPrice()));
                row.setBeforeGrossUnitPrice(nullableDecimal(revision.getBeforeGrossUnitPrice()));
                row.setBeforeTaxRate(nullableDecimal(revision.getBeforeTaxRate()));
                row.setBeforeNetUnitPrice(nullableDecimal(revision.getBeforeNetUnitPrice()));
                row.setAfterGrossUnitPrice(nullableDecimal(revision.getAfterGrossUnitPrice()));
                row.setAfterTaxRate(nullableDecimal(revision.getAfterTaxRate()));
                row.setAfterNetUnitPrice(nullableDecimal(revision.getAfterNetUnitPrice()));
                row.setReason(revision.getReason()); row.setOperatorUserId(auditId(revision.getCreator())); row.setOperateTime(time(revision.getCreateTime()));
                revisions.add(row);
            }
            result.setPriceRevisions(revisions);
            fillNames(Collections.singletonList(result));
            return result;
        });
    }

    private ProjectWarehouseBatchRespVO fillRow(ProjectWarehouseBatchRespVO result, Long tenant, ProjectStockBatchTraceDTO trace, Map<Long, ProjectStockLedgerDO> reversals) {
        ProjectStockBatchDO batch = trace.getBatch();
        result.setBatchId(requiredId(batch.getId())); result.setWarehouseId(requiredId(batch.getWarehouseId()));
        result.setWarehouseCode(batch.getWarehouseCode()); result.setWarehouseName(batch.getWarehouseName());
        result.setMaterialId(requiredId(batch.getMaterialId())); result.setMaterialCode(batch.getMaterialCode());
        result.setMaterialName(batch.getMaterialName()); result.setSpecModel(batch.getSpecModel()); result.setUnit(batch.getUnit());
        result.setSourceType(batch.getSourceType()); result.setSourceId(requiredId(batch.getSourceId()));
        result.setSourceDocumentId(requiredId(batch.getSourceDocumentId()));
        if (batch.getInboundTime() == null || batch.getPriceVersion() == null) throw failure("批次事实记录不完整");
        result.setInboundTime(time(batch.getInboundTime())); result.setInboundQty(decimal(batch.getInboundQty()));
        result.setRemainingQty(decimal(batch.getRemainingQty())); result.setOriginalUnitPrice(nullableDecimal(batch.getOriginalUnitPrice()));
        result.setEffectiveUnitPrice(nullableDecimal(batch.getEffectiveUnitPrice())); result.setPriceVersion(batch.getPriceVersion());
        result.setOriginalTaxRate(nullableDecimal(batch.getOriginalTaxRate())); result.setOriginalNetUnitPrice(nullableDecimal(batch.getOriginalNetUnitPrice()));
        result.setEffectiveGrossUnitPrice(nullableDecimal(batch.getEffectiveGrossUnitPrice()==null?batch.getEffectiveUnitPrice():batch.getEffectiveGrossUnitPrice()));
        result.setEffectiveTaxRate(nullableDecimal(batch.getEffectiveTaxRate())); result.setEffectiveNetUnitPrice(nullableDecimal(batch.getEffectiveNetUnitPrice()));
        result.setEffectiveAdjustmentId(batch.getEffectiveAdjustmentId()==null?null:batch.getEffectiveAdjustmentId().toString());
        result.setEffectiveRemainingAmount(batch.getEffectiveUnitPrice()==null?null:nullableDecimal(batch.getRemainingQty().multiply(batch.getEffectiveUnitPrice())));
        BigDecimal consumed = BigDecimal.ZERO;
        for (ProjectStockBatchConsumptionDO use : trace.getConsumptions()) {
            if (!reversals.containsKey(use.getStockLedgerId())) consumed = consumed.add(use.getQty());
        }
        result.setConsumedQty(decimal(consumed));
        SourceFact source;
        if (ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION.equals(batch.getSourceType())) {
            result.setSourceTypeName("首次库存初始化");
            ProjectOperationLogDO confirmation = factsMapper.selectInitialization(tenant, batch.getSourceId());
            if (confirmation == null) throw failure("批次来源记录缺失或关联不一致");
            result.setOperatorUserId(optionalId(confirmation.getOperatorUserId()));
            result.setOperateTime(time(confirmation.getOperateTime()));
            // 初始化没有采购单号和独立业务日期，不能把技术ID或确认时间冒充它们。
            return result;
        } else if (ProjectBizTypeConstants.PURCHASE_INBOUND.equals(batch.getSourceType())) {
            result.setSourceTypeName("采购入库"); source = factsMapper.selectPurchaseInbound(tenant, batch.getSourceDocumentId());
        } else if (ProjectBizTypeConstants.PRODUCT_INBOUND.equals(batch.getSourceType())) {
            result.setSourceTypeName("验收入库"); source = factsMapper.selectProductInbound(tenant, batch.getSourceDocumentId());
        } else throw failure("批次来源记录缺失或关联不一致");
        requireSource(source, batch.getSourceDocumentId());
        result.setSourceDocumentNo(source.getDocumentNo());
        result.setSourceBusinessDate(source.getBusinessDate() == null ? null : source.getBusinessDate().toString());
        result.setOperatorUserId(optionalId(source.getOperatorUserId())); result.setOperateTime(time(source.getOperateTime()));
        return result;
    }

    private Consumption consumption(Long tenant, ProjectStockBatchConsumptionDO use, ProjectStockLedgerDO reverse) {
        ProjectStockLedgerDO ledger = factsMapper.selectLedger(tenant, use.getStockLedgerId());
        if (ledger == null) throw failure("批次来源记录缺失或关联不一致");
        Consumption result = new Consumption();
        result.setConsumptionId(requiredId(use.getId())); result.setStockLedgerId(requiredId(use.getStockLedgerId()));
        result.setBizId(requiredId(use.getBizId())); result.setBizItemId(requiredId(use.getBizItemId())); result.setBizType(use.getBizType());
        result.setQty(decimal(use.getQty())); result.setUnitPrice(nullableDecimal(use.getUnitPrice())); result.setAmount(nullableDecimal(use.getAmount()));
        result.setTaxRate(nullableDecimal(use.getTaxRate())); result.setNetUnitPrice(nullableDecimal(use.getNetUnitPrice())); result.setNetAmount(nullableDecimal(use.getNetAmount()));
        result.setPriceVersion(use.getPriceVersion());
        SourceFact source;
        if (ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(use.getBizType())) {
            result.setBizTypeName("领料出库"); source = factsMapper.selectRequisition(tenant, use.getBizId());
            result.setOutboundTime(time(ledger.getCreateTime()));
            result.setOperatorUserId(auditId(ledger.getCreator())); result.setOperateTime(time(ledger.getCreateTime()));
        } else if (ProjectBizTypeConstants.PRODUCT_OUTBOUND.equals(use.getBizType())) {
            result.setBizTypeName("成品出库"); source = factsMapper.selectProductOutbound(tenant, use.getBizId());
            requireSource(source, use.getBizId());
            result.setOutboundDate(source.getBusinessDate() == null ? null : source.getBusinessDate().toString());
            result.setOutboundTime(time(source.getOperateTime()));
            result.setOperatorUserId(optionalId(source.getOperatorUserId())); result.setOperateTime(time(source.getOperateTime()));
        } else throw failure("批次来源记录缺失或关联不一致");
        requireSource(source, use.getBizId()); result.setSourceDocumentNo(source.getDocumentNo());
        if (reverse != null) {
            Reversal restored = new Reversal();
            restored.setStockLedgerId(requiredId(reverse.getId())); restored.setReverseSourceId(requiredId(reverse.getReverseSourceId()));
            restored.setQty(decimal(reverse.getChangeQty())); restored.setUnitPrice(nullableDecimal(reverse.getUnitPrice())); restored.setAmount(nullableDecimal(reverse.getAmount()));
            restored.setTaxRate(nullableDecimal(reverse.getTaxRate())); restored.setNetUnitPrice(nullableDecimal(reverse.getNetUnitPrice())); restored.setNetAmount(nullableDecimal(reverse.getNetAmount()));
            restored.setOperatorUserId(auditId(reverse.getCreator())); restored.setOperateTime(time(reverse.getCreateTime()));
            result.setReversal(restored);
        }
        return result;
    }

    private void fillNames(List<? extends ProjectWarehouseBatchRespVO> rows) {
        Set<Long> ids = new HashSet<>();
        for (ProjectWarehouseBatchRespVO row : rows) {
            addId(ids, row.getOperatorUserId());
            if (row instanceof Detail) {
                Detail detail = (Detail) row;
                for (Consumption use : detail.getConsumptions()) {
                    addId(ids, use.getOperatorUserId());
                    if (use.getReversal() != null) addId(ids, use.getReversal().getOperatorUserId());
                }
                for (PriceRevision revision : detail.getPriceRevisions()) addId(ids, revision.getOperatorUserId());
            }
        }
        if (ids.isEmpty()) return;
        Map<String, String> names = new HashMap<>();
        try {
            List<AdminUserRespDTO> users = userApi.getUserList(ids);
            if (users == null) throw failure("人员信息读取失败，请联系管理员");
            for (AdminUserRespDTO user : users) if (user != null && user.getId() != null && ids.contains(user.getId())) names.put(user.getId().toString(), user.getNickname());
        } catch (RuntimeException error) {
            log.error("仓库批次查询失败：人员信息读取异常", error);
            throw failure("人员信息读取失败，请联系管理员");
        }
        for (ProjectWarehouseBatchRespVO row : rows) {
            row.setOperatorName(names.get(row.getOperatorUserId()));
            if (row instanceof Detail) {
                for (Consumption use : ((Detail) row).getConsumptions()) {
                    use.setOperatorName(names.get(use.getOperatorUserId()));
                    if (use.getReversal() != null) use.getReversal().setOperatorName(names.get(use.getReversal().getOperatorUserId()));
                }
                for (PriceRevision revision : ((Detail) row).getPriceRevisions()) revision.setOperatorName(names.get(revision.getOperatorUserId()));
            }
        }
    }

    private void requireSource(SourceFact source, Long id) {
        if (source == null || !Objects.equals(id, source.getId())) throw failure("批次来源记录缺失或关联不一致");
    }
    private ProjectWarehouseDO warehouse(Long tenant, Long id) {
        ProjectWarehouseDO warehouse = warehouseMapper.selectOne(new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getTenantId, tenant).eq(ProjectWarehouseDO::getId, id));
        if (warehouse == null) throw failure("仓库不存在或不属于当前租户");
        return warehouse;
    }
    private Long tenant() {
        Long tenant = TenantContextHolder.getTenantId();
        if (tenant == null || tenant < 0) throw failure("当前租户信息缺失");
        return tenant;
    }
    private Long id(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) throw failure("编号必须为有效正整数");
        try { return Long.valueOf(value); } catch (NumberFormatException error) { throw failure("编号必须为有效正整数"); }
    }
    private String requiredId(Long value) { if (value == null || value <= 0) throw failure("批次事实记录不完整"); return value.toString(); }
    private String optionalId(Long value) { return value == null ? null : requiredId(value); }
    private String auditId(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) return null;
        try { return Long.valueOf(value).toString(); } catch (NumberFormatException error) { return null; }
    }
    private void addId(Set<Long> ids, String id) { if (id != null) ids.add(Long.valueOf(id)); }
    private String nullableDecimal(BigDecimal value) { return value == null ? null : value.toPlainString(); }
    private String decimal(BigDecimal value) { if (value == null) throw failure("批次事实记录不完整"); return value.toPlainString(); }
    private String time(LocalDateTime value) { return value == null ? null : TIME.format(value); }
    private <T> T read(Supplier<T> query) {
        try { return query.get(); }
        catch (DataAccessException error) { log.error("仓库批次查询失败：库存事实数据库读取异常", error); throw failure("库存数据读取失败，请联系管理员"); }
        catch (ServiceException error) {
            if (error.getMessage() != null && error.getMessage().startsWith(NODE)) throw error;
            log.warn("仓库批次查询失败：内部追溯校验未通过，原因={}", error.getMessage());
            throw failure(traceReason(error.getMessage()));
        }
    }
    /** 仅映射已知追溯节点，避免界面把缺失流水误判成缺失仓库或展示底层异常。 */
    private String traceReason(String message) {
        if (message == null || !message.startsWith("批次追溯查询失败：")) return "批次事实记录不完整";
        String reason = message.substring("批次追溯查询失败：".length());
        switch (reason) {
            case "仓库不存在或不属于当前租户":
            case "批次不存在或不属于当前租户":
            case "批次不属于当前仓库":
            case "当前租户信息缺失":
                return reason;
            case "数据库读取失败，请联系管理员":
                return "库存数据读取失败，请联系管理员";
            case "批次入库来源与原入库流水不一致":
            case "批次入库来源类型不正确":
            case "批次入库来源单或明细与原流水不一致":
            case "非采购批次不能关联采购明细":
            case "批次初始化来源记录缺失或关联不一致":
            case "批次与库存流水的仓库或物料不一致":
            case "批次仓库编号与仓编码不一致":
            case "入库流水关联编号缺失":
            case "入库流水不存在或不属于当前租户":
            case "出库流水关联编号缺失":
            case "出库流水不存在或不属于当前租户":
            case "批次耗用与出库流水的业务单或明细不一致":
            case "耗用业务类型必须为领料或成品出库":
                return "批次来源记录缺失或关联不一致";
            default:
                return "批次事实记录不完整";
        }
    }
    private ServiceException failure(String reason) { log.warn(NODE + reason); return new ServiceException(BAD_REQUEST.getCode(), NODE + reason); }
}
