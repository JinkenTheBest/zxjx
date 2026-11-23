package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.service.material.ProjectStockFifoFacts.*;

/** FIFO领域入口；领料批准由应用服务在源单事务内编排。 */
@Slf4j
@Service
public class ProjectStockFifoService {
    @Resource private ProjectWarehouseService warehouseService;
    @Resource private ProjectUnifiedStockService unifiedStockService;
    @Resource private ProjectStockBalanceService stockBalanceService;
    @Resource private ProjectStockFifoMapper fifoMapper;
    @Resource private ProjectStockBatchConsumptionMapper consumptionMapper;

    /** 调用方持源单锁。只核全单已有事实；null仅表示完全没有新FIFO事实的历史单。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public ProjectStockFifoResultDTO requireConsumed(ProjectStockFifoReqDTO request) {
        Long tenant = TenantContextHolder.getTenantId();
        require(tenant != null && tenant >= 0 && request != null && positive(request.getBizId()), "租户或来源单据无效");
        List<ProjectStockLedgerDO> ledgers = fifoMapper.lockDocumentLedgers(tenant, request.getBizType(), request.getBizId());
        List<ProjectStockBatchConsumptionDO> consumptions = fifoMapper.lockDocumentConsumptions(tenant, request.getBizType(), request.getBizId());
        if (consumptions.isEmpty() && ledgers.stream().noneMatch(row -> row.getIdempotencyKey() != null
                && row.getIdempotencyKey().startsWith("fifo:"))) return null;
        require(ledgers.stream().noneMatch(row -> Boolean.TRUE.equals(row.getDeleted()))
                && consumptions.stream().noneMatch(row -> Boolean.TRUE.equals(row.getDeleted())),
                "原FIFO耗用或库存流水已删除，禁止重放或补录");
        validate(request, false);
        Set<Long> expected = request.getLines().stream().map(ProjectStockFifoReqDTO.Line::getBizItemId).collect(Collectors.toSet());
        require(expected.equals(ledgers.stream().map(ProjectStockLedgerDO::getBizItemId).collect(Collectors.toSet()))
                && expected.equals(consumptions.stream().map(ProjectStockBatchConsumptionDO::getBizItemId).collect(Collectors.toSet())),
                "全单耗用或流水明细集合不完整或存在额外记录");
        List<ProjectStockFifoResultDTO.Line> lines = new ArrayList<>();
        for (ProjectStockFifoReqDTO.Line line : request.getLines()) {
            // 重放允许后来停用的仓库/物料，不再次执行可用性校验或重新选择批次。
            ProjectWarehouseDO warehouse = warehouseService.getWarehouse(line.getWarehouseId());
            require(warehouse != null, "原仓库事实不存在");
            lines.add(verify(tenant, request, line, warehouse,
                    consumptions.stream().filter(row -> line.getBizItemId().equals(row.getBizItemId())).collect(Collectors.toList()),
                    ledgers.stream().filter(row -> line.getBizItemId().equals(row.getBizItemId())).collect(Collectors.toList())));
        }
        BigDecimal total = totalAmount(lines);
        boolean legacy = consumptions.stream().allMatch(row -> row.getTaxRate() == null);
        return ProjectStockFifoResultDTO.builder().lines(lines).totalAmount(total)
                .bookingAmount(total == null ? null : total.setScale(legacy ? 2 : 8, RoundingMode.HALF_UP)).build();
    }

    /** 在consume/requireConsumed完整核验后读取真实流水日期，不使用当前调用时间。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public LocalDate getConsumedDate(String bizType, Long bizId) {
        Long tenant = TenantContextHolder.getTenantId();
        require(tenant != null && tenant >= 0 && positive(bizId), "租户或来源单据无效");
        List<ProjectStockLedgerDO> ledgers = fifoMapper.lockDocumentLedgers(tenant, bizType, bizId);
        require(!ledgers.isEmpty() && ledgers.stream().allMatch(row -> row.getCreateTime() != null
                && "out".equals(row.getDirection()) && row.getIdempotencyKey() != null && row.getIdempotencyKey().startsWith("fifo:")),
                "实际出库日期事实不完整");
        return ledgers.stream().map(ProjectStockLedgerDO::getCreateTime).max(Comparator.naturalOrder()).get().toLocalDate();
    }

    /** 只供持领料源单排他锁、刚判定PROCESSING/APPROVED的首次批准使用。
     * 源单状态与全部事实同事务提交；普通查询不承担重放或跨事务幂等判断。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public ProjectStockFifoResultDTO consumeForNewlyApproved(ProjectStockFifoReqDTO request) {
        require(request != null && ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(request.getBizType()), "首次批准来源类型无效");
        return consumeInternal(request, true);
    }

    /** 首次创建后按返回的真实流水ID取日期；不锁空来源范围，不依赖旧快照。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public LocalDate getConsumedDate(ProjectStockFifoResultDTO result) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        List<LocalDateTime> times = new ArrayList<>();
        for (ProjectStockFifoResultDTO.Line line : result.getLines()) {
            for (ProjectStockFifoResultDTO.Allocation allocation : line.getAllocations()) {
                ProjectStockLedgerDO row = fifoMapper.lockLedger(tenant, allocation.getStockLedgerId());
                require(row != null && row.getCreateTime() != null && "out".equals(row.getDirection()), "实际出库日期事实不完整");
                times.add(row.getCreateTime());
            }
        }
        require(!times.isEmpty(), "实际出库日期事实不完整");
        return Collections.max(times).toLocalDate();
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public ProjectStockFifoResultDTO consume(ProjectStockFifoReqDTO request) {
        return consumeInternal(request, false);
    }

    private ProjectStockFifoResultDTO consumeInternal(ProjectStockFifoReqDTO request, boolean firstApproval) {
        try {
            validate(request, true);
            Long tenant = TenantContextHolder.getTenantId();
            require(tenant != null && tenant >= 0, "当前租户信息缺失");
            if (firstApproval) require(fifoMapper.readDocumentLedgers(tenant, request.getBizType(), request.getBizId()).isEmpty()
                    && fifoMapper.readDocumentConsumptions(tenant, request.getBizType(), request.getBizId()).isEmpty(),
                    "首次批准与已有库存流水或耗用事实不一致，禁止补扣或修复状态");
            List<ProjectStockBatchConsumptionDO> created = firstApproval ? new ArrayList<>() : null;
            List<ProjectStockFifoReqDTO.Line> ordered = new ArrayList<>(request.getLines());
            ordered.sort(Comparator.comparing(ProjectStockFifoReqDTO.Line::getMaterialId)
                    .thenComparing(ProjectStockFifoReqDTO.Line::getWarehouseId)
                    .thenComparing(ProjectStockFifoReqDTO.Line::getBizItemId));
            // 固定顺序：全部仓S锁 → 全部物料X锁 → 全部相关物料余额 → 批次。
            Map<Long, ProjectWarehouseDO> warehouses = warehouseService.requireAvailableInOrder(
                    ordered.stream().map(ProjectStockFifoReqDTO.Line::getWarehouseId).collect(Collectors.toList()), "批次FIFO出库");
            Map<Long, ProjectMaterialDO> materials = new LinkedHashMap<>();
            for (ProjectStockFifoReqDTO.Line line : ordered) {
                if (!materials.containsKey(line.getMaterialId())) {
                    materials.put(line.getMaterialId(), unifiedStockService.lockMaterial(line.getMaterialId()));
                }
            }
            for (Long material : materials.keySet()) fifoMapper.lockBalances(tenant, material);
            Map<Long, ProjectStockFifoResultDTO.Line> results = new HashMap<>();
            for (ProjectStockFifoReqDTO.Line line : ordered) {
                results.put(line.getBizItemId(), consumeLine(tenant, request, line,
                        warehouses.get(line.getWarehouseId()), materials.get(line.getMaterialId()), created));
            }
            List<ProjectStockFifoResultDTO.Line> lines = request.getLines().stream()
                    .map(line -> results.get(line.getBizItemId())).collect(Collectors.toList());
            if (firstApproval) {
                Set<Long> ledgerIds = lines.stream().flatMap(line -> line.getAllocations().stream())
                        .map(ProjectStockFifoResultDTO.Allocation::getStockLedgerId).collect(Collectors.toSet());
                Set<Long> consumptionIds = created.stream().map(ProjectStockBatchConsumptionDO::getId).collect(Collectors.toSet());
                require(ledgerIds.equals(fifoMapper.readDocumentLedgers(tenant, request.getBizType(), request.getBizId()).stream()
                        .map(ProjectStockLedgerDO::getId).collect(Collectors.toSet()))
                        && consumptionIds.equals(fifoMapper.readDocumentConsumptions(tenant, request.getBizType(), request.getBizId()).stream()
                        .map(ProjectStockBatchConsumptionDO::getId).collect(Collectors.toSet())), "首次批准自写事实集合存在额外或缺失记录");
            }
            BigDecimal total = totalAmount(lines);
            log.info("批次FIFO出库完成：业务类型={}，单据={}，行数={}，完整金额={}",
                    request.getBizType(), request.getBizId(), lines.size(), total);
            return ProjectStockFifoResultDTO.builder().lines(lines).totalAmount(total)
                    .bookingAmount(total == null ? null : total.setScale(8, RoundingMode.HALF_UP)).build();
        } catch (ServiceException ex) {
            log.warn("批次FIFO出库失败：{}", ex.getMessage());
            if (ex.getMessage() != null && ex.getMessage().startsWith("批次FIFO出库失败：")) throw ex;
            if (firstApproval && MATERIAL_STOCK_NOT_ENOUGH.getCode().equals(ex.getCode())
                    && ex.getMessage() != null && ex.getMessage().startsWith("领料审批失败：")) throw ex;
            throw failure(ex.getMessage());
        } catch (Exception ex) {
            log.error("批次FIFO出库失败：库存或耗用记录写入异常，已取消操作", ex);
            throw failure("库存或耗用记录写入异常，已取消操作，请联系管理员核对");
        }
    }

    private ProjectStockFifoResultDTO.Line consumeLine(Long tenant, ProjectStockFifoReqDTO request,
            ProjectStockFifoReqDTO.Line line, ProjectWarehouseDO warehouse, ProjectMaterialDO material,
            List<ProjectStockBatchConsumptionDO> created) {
        boolean firstApproval = created != null;
        // FOR UPDATE为当前读；外层审批可能已在RR建立快照，不能依赖本方法的RC声明。
        List<ProjectStockLedgerDO> ledgers = firstApproval ? new ArrayList<>() : ledgers(tenant, request, line);
        List<ProjectStockBatchConsumptionDO> consumptions = firstApproval ? new ArrayList<>() : consumptions(tenant, request, line);
        if (!ledgers.isEmpty() || !consumptions.isEmpty()) {
            return verify(tenant, request, line, warehouse, consumptions, ledgers);
        }
        List<ProjectStockBatchDO> batches = fifoMapper.lockBatches(tenant, line.getWarehouseId(), line.getMaterialId());
        for (ProjectStockBatchDO batch : batches) {
            require(batch.getInboundTime() != null && batch.getRemainingQty() != null
                    && batch.getRemainingQty().signum() >= 0, "所选仓库批次时间或剩余数量异常");
        }
        batches.sort(Comparator.comparing(ProjectStockBatchDO::getInboundTime).thenComparing(ProjectStockBatchDO::getId));
        BigDecimal needed = line.getQty();
        int index = 0;
        for (ProjectStockBatchDO batch : batches) {
            if (needed.signum() == 0) break;
            if (batch.getRemainingQty().signum() == 0) continue;
            require(Objects.equals(warehouse.getCode(), batch.getWarehouseCode()), "所选仓库批次关联不一致");
            boolean unknown = unpricedProduct(request, batch) && Boolean.FALSE.equals(warehouse.getInitialPriceRequired());
            require((unknown || batch.getEffectiveUnitPrice() != null && batch.getEffectiveUnitPrice().signum() >= 0)
                    && batch.getPriceVersion() != null && batch.getPriceVersion() >= 0, "批次未定价或价格版本异常，材料领料必须先有价");
            BigDecimal qty = needed.min(batch.getRemainingQty());
            BigDecimal gross = batch.getEffectiveGrossUnitPrice() == null ? batch.getEffectiveUnitPrice() : batch.getEffectiveGrossUnitPrice();
            BigDecimal net = batch.getEffectiveNetUnitPrice();
            BigDecimal rate = unknown ? null : batch.getEffectiveTaxRate() == null ? BigDecimal.ZERO : batch.getEffectiveTaxRate();
            require(unknown || decimalEquals(batch.getEffectiveUnitPrice(), net == null ? gross : net), "批次有效单价与版本价税不一致");
            BigDecimal amount = gross == null ? null : qty.multiply(gross);
            BigDecimal netAmount = net == null ? null : qty.multiply(net);
            String key = key(request, line.getBizItemId(), index++);
            stockBalanceService.decreaseStock(ProjectStockAdjustReqDTO.builder().materialId(line.getMaterialId())
                    .projectId(request.getProjectId()).warehouseCode(warehouse.getCode()).warehouseName(warehouse.getName())
                    .unit(material.getUnit()).qty(qty).unitPrice(gross).amount(amount)
                    .taxRate(rate).netUnitPrice(net).netAmount(netAmount)
                    .bizType(request.getBizType()).bizNo(request.getBizNo()).bizId(request.getBizId()).bizItemId(line.getBizItemId())
                    .operatorUserId(request.getOperatorUserId()).idempotencyKey(key).build());
            ProjectStockLedgerDO ledger = findWrittenLedger(firstApproval ? fifoMapper.readWrittenLedger(tenant, key) : ledgers(tenant, request, line), key);
            if (firstApproval) {
                ledger = fifoMapper.lockLedger(tenant, ledger.getId());
                require(ledger != null, "自写库存流水缺失");
                ledgers.add(ledger);
            }
            require(decimalEquals(qty.negate(), ledger.getChangeQty()) && nullableDecimalEquals(amount, ledger.getAmount())
                    && nullableDecimalEquals(gross, ledger.getUnitPrice()) && nullableDecimalEquals(rate, ledger.getTaxRate())
                    && nullableDecimalEquals(net, ledger.getNetUnitPrice()) && nullableDecimalEquals(netAmount, ledger.getNetAmount()),
                    "库存流水记录精度不足，已取消操作");
            require(fifoMapper.decreaseBatch(tenant, batch.getId(), qty, request.getOperatorUserId().toString()) == 1,
                    "批次扣减记录异常，已取消操作");
            ProjectStockBatchConsumptionDO consumption = ProjectStockBatchConsumptionDO.builder()
                    .batchId(batch.getId()).stockLedgerId(ledger.getId()).bizType(request.getBizType())
                    .bizId(request.getBizId()).bizItemId(line.getBizItemId()).qty(qty)
                    .unitPrice(gross).amount(amount).taxRate(rate).netUnitPrice(net).netAmount(netAmount)
                    .priceVersion(batch.getPriceVersion()).build();
            consumption.setTenantId(tenant);
            consumption.setCreator(request.getOperatorUserId().toString());
            consumption.setCreateTime(LocalDateTime.now());
            require(consumptionMapper.insert(consumption) == 1, "耗用记录写入异常，已取消操作");
            if (firstApproval) {
                ProjectStockBatchConsumptionDO stored = fifoMapper.lockConsumption(tenant, consumption.getId());
                require(stored != null, "自写耗用记录缺失");
                consumptions.add(stored);created.add(stored);
            }
            needed = needed.subtract(qty);
        }
        if (firstApproval && needed.signum() > 0) {
            throw new ServiceException(MATERIAL_STOCK_NOT_ENOUGH.getCode(),
                    "领料审批失败：所选仓库批次库存不足，申请数量 " + line.getQty().stripTrailingZeros().toPlainString()
                            + "，批次可出库数量 " + line.getQty().subtract(needed).stripTrailingZeros().toPlainString());
        }
        require(needed.signum() == 0, "所选仓库真实批次数量不足，不能借用其他仓库或估价补足");
        return verify(tenant, request, line, warehouse, firstApproval ? consumptions : consumptions(tenant, request, line),
                firstApproval ? ledgers : ledgers(tenant, request, line));
    }

    private ProjectStockFifoResultDTO.Line verify(Long tenant, ProjectStockFifoReqDTO request,
            ProjectStockFifoReqDTO.Line line, ProjectWarehouseDO warehouse,
            List<ProjectStockBatchConsumptionDO> consumptions, List<ProjectStockLedgerDO> ledgers) {
        return ProjectStockFifoFacts.verify(tenant, request, line, warehouse, consumptions, ledgers,
                id -> fifoMapper.lockBatch(tenant, id));
    }

    private List<ProjectStockLedgerDO> ledgers(Long tenant, ProjectStockFifoReqDTO request, ProjectStockFifoReqDTO.Line line) {
        return fifoMapper.lockLedgers(tenant, request.getBizType(), request.getBizId(), line.getBizItemId());
    }

    private List<ProjectStockBatchConsumptionDO> consumptions(Long tenant, ProjectStockFifoReqDTO request, ProjectStockFifoReqDTO.Line line) {
        return fifoMapper.lockConsumptions(tenant, request.getBizType(), request.getBizId(), line.getBizItemId());
    }

    private ProjectStockLedgerDO findWrittenLedger(List<ProjectStockLedgerDO> ledgers, String key) {
        List<ProjectStockLedgerDO> matches = ledgers.stream().filter(ledger -> key.equals(ledger.getIdempotencyKey()))
                .collect(Collectors.toList());
        require(matches.size() == 1, "库存流水记录不完整，已取消操作");
        return matches.get(0);
    }

    private void validate(ProjectStockFifoReqDTO request, boolean posting) {
        require(request != null, "请求不能为空");
        require(ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(request.getBizType())
                || ProjectBizTypeConstants.PRODUCT_OUTBOUND.equals(request.getBizType()), "不支持该业务类型");
        require(positive(request.getBizId()), "业务单据编号无效");
        require(!posting || positive(request.getOperatorUserId()), "实际操作人缺失");
        require(request.getProjectId() != null && request.getProjectId() >= 0, "成本归属缺失");
        require(request.getLines() != null && !request.getLines().isEmpty(), "业务明细不能为空");
        Set<Long> ids = new HashSet<>();
        for (ProjectStockFifoReqDTO.Line line : request.getLines()) {
            require(line != null && positive(line.getBizItemId()), "业务明细编号无效");
            require(ids.add(line.getBizItemId()), "请求包含重复业务行");
            require(positive(line.getWarehouseId()), "请选择具体仓库");
            require(positive(line.getMaterialId()), "请选择具体物料");
            BigDecimal qty = line.getQty();
            require(qty != null && qty.signum() > 0, "出库数量必须大于零");
            require(qty.scale() <= 4 && (long) qty.precision() - qty.scale() <= 14, "出库数量最多14位整数和4位小数");
        }
    }

    private boolean positive(Long id) {
        return id != null && id > 0;
    }
}
