package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 已记账行的完整性核验，不依据当前剩余数量或已修订价格重新分配。 */
public final class ProjectStockFifoFacts {
    private ProjectStockFifoFacts() { }

    static String key(ProjectStockFifoReqDTO request, Long itemId, int index) {
        // 首笔键不包含物料/仓库/批次：并发篡改同一业务行时也由原流水唯一键拒绝，事务整体回滚。
        return "fifo:" + request.getBizType() + ":" + request.getBizId() + ":" + itemId + ":" + index;
    }

    static ProjectStockFifoResultDTO.Line verify(Long tenant, ProjectStockFifoReqDTO request,
            ProjectStockFifoReqDTO.Line line, ProjectWarehouseDO warehouse,
            List<ProjectStockBatchConsumptionDO> consumptions, List<ProjectStockLedgerDO> ledgers,
            Function<Long, ProjectStockBatchDO> batches) {
        require(!consumptions.isEmpty() && consumptions.size() == ledgers.size(), "耗用与流水记录不完整");
        consumptions.sort(Comparator.comparing(ProjectStockBatchConsumptionDO::getId));
        Map<Long, ProjectStockLedgerDO> byId = new HashMap<>();
        for (ProjectStockLedgerDO ledger : ledgers) {
            require(byId.put(ledger.getId(), ledger) == null, "库存流水记录重复");
        }
        BigDecimal qty = BigDecimal.ZERO, amount = BigDecimal.ZERO;
        List<ProjectStockFifoResultDTO.Allocation> allocations = new ArrayList<>();
        Set<Long> seenBatches = new HashSet<>();
        for (int i = 0; i < consumptions.size(); i++) {
            ProjectStockBatchConsumptionDO c = consumptions.get(i);
            ProjectStockLedgerDO ledger = byId.remove(c.getStockLedgerId());
            ProjectStockBatchDO batch = batches.apply(c.getBatchId());
            require(ledger != null && batch != null && seenBatches.add(c.getBatchId()), "耗用关联记录不完整或重复");
            require(Objects.equals(tenant, c.getTenantId()) && Objects.equals(tenant, ledger.getTenantId())
                    && Objects.equals(tenant, batch.getTenantId())
                    && Objects.equals(request.getBizType(), c.getBizType())
                    && Objects.equals(request.getBizId(), c.getBizId())
                    && Objects.equals(line.getBizItemId(), c.getBizItemId())
                    && Objects.equals(request.getBizType(), ledger.getBizType())
                    && Objects.equals(request.getBizId(), ledger.getBizId())
                    && Objects.equals(line.getBizItemId(), ledger.getBizItemId()), "耗用与业务来源记录不一致");
            require(Objects.equals(line.getMaterialId(), batch.getMaterialId())
                    && Objects.equals(line.getWarehouseId(), batch.getWarehouseId())
                    && Objects.equals(warehouse.getCode(), batch.getWarehouseCode())
                    && Objects.equals(line.getMaterialId(), ledger.getMaterialId())
                    && Objects.equals(warehouse.getCode(), ledger.getWarehouseCode())
                    && Objects.equals(request.getProjectId(), ledger.getProjectId()), "重复业务行的物料、仓库或成本归属不一致");
            boolean unknown = unpricedProduct(request, batch) && c.getUnitPrice() == null && c.getAmount() == null;
            require(c.getQty() != null && c.getQty().signum() > 0
                    && (unknown || c.getUnitPrice() != null && c.getUnitPrice().signum() >= 0)
                    && c.getPriceVersion() != null && c.getPriceVersion() >= 0,
                    "耗用数量、价格或版本记录异常");
            BigDecimal product = unknown ? null : c.getQty().multiply(c.getUnitPrice());
            require(nullableDecimalEquals(product, c.getAmount()) && decimalEquals(c.getQty().negate(), ledger.getChangeQty())
                    && nullableDecimalEquals(c.getUnitPrice(), ledger.getUnitPrice()) && nullableDecimalEquals(product, ledger.getAmount())
                    && taxMatches(c, ledger)
                    && "out".equals(ledger.getDirection()) && !Boolean.TRUE.equals(ledger.getReverseFlag())
                    && ledger.getReverseSourceId() == null
                    && key(request, line.getBizItemId(), i).equals(ledger.getIdempotencyKey())
                    && ledger.getCreator() != null && ledger.getCreator().matches("[1-9][0-9]*")
                    && ledger.getCreator().equals(c.getCreator()), "耗用与库存流水记录不一致或精度不足");
            qty = qty.add(c.getQty());
            BigDecimal effective = c.getNetAmount() == null ? product : c.getNetAmount();
            amount = amount == null || effective == null ? null : amount.add(effective);
            allocations.add(ProjectStockFifoResultDTO.Allocation.builder().batchId(c.getBatchId())
                    .stockLedgerId(c.getStockLedgerId()).qty(c.getQty()).unitPrice(c.getUnitPrice())
                    .amount(c.getAmount()).taxRate(c.getTaxRate()).netUnitPrice(c.getNetUnitPrice()).netAmount(c.getNetAmount())
                    .priceVersion(c.getPriceVersion()).build());
        }
        require(decimalEquals(qty, line.getQty()), "重复业务行的数量不一致");
        return ProjectStockFifoResultDTO.Line.builder().bizItemId(line.getBizItemId())
                .qty(qty).amount(amount).allocations(allocations).build();
    }

    static boolean unpricedProduct(ProjectStockFifoReqDTO request, ProjectStockBatchDO batch) {
        return ProjectBizTypeConstants.PRODUCT_OUTBOUND.equals(request.getBizType())
                && ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION.equals(batch.getSourceType())
                && batch.getOriginalUnitPrice() == null && batch.getEffectiveUnitPrice() == null
                && Integer.valueOf(0).equals(batch.getPriceVersion());
    }
    public static boolean taxMatches(ProjectStockBatchConsumptionDO use, ProjectStockLedgerDO ledger) {
        return nullableDecimalEquals(use.getTaxRate(), ledger.getTaxRate())
                && nullableDecimalEquals(use.getNetUnitPrice(), ledger.getNetUnitPrice())
                && nullableDecimalEquals(use.getNetUnitPrice(), ProjectTaxMoney.net(use.getUnitPrice(), use.getTaxRate()))
                && nullableDecimalEquals(use.getNetAmount(), ledger.getNetAmount())
                && nullableDecimalEquals(use.getNetAmount(), use.getNetUnitPrice() == null ? null : use.getQty().multiply(use.getNetUnitPrice()));
    }
    static boolean nullableDecimalEquals(BigDecimal first, BigDecimal second) {
        return first == null ? second == null : decimalEquals(first, second);
    }
    static BigDecimal totalAmount(List<ProjectStockFifoResultDTO.Line> lines) {
        BigDecimal total = BigDecimal.ZERO;
        for (ProjectStockFifoResultDTO.Line line : lines) {
            if (line.getAmount() == null) return null;
            total = total.add(line.getAmount());
        }
        return total;
    }
    static boolean decimalEquals(BigDecimal first, BigDecimal second) {
        return first != null && second != null && first.compareTo(second) == 0;
    }

    static void require(boolean valid, String reason) {
        if (!valid) throw failure(reason);
    }

    static ServiceException failure(String reason) {
        return new ServiceException(BAD_REQUEST.getCode(), "批次FIFO出库失败：" + reason);
    }
}
