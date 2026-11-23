package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.*;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRepairQuantityPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 按已确认返回计算维修参考费用，并按对账单的金额口径确定应付。 */
@Component
@Slf4j
public class ProjectOutsourcingRepairSettlementPlanner {
    private final ProjectOutsourcingSettlementCalculator calculator;
    public ProjectOutsourcingRepairSettlementPlanner(ProjectOutsourcingSettlementCalculator calculator) {
        this.calculator = calculator;
    }

    public Plan prepare(ProjectOutsourcingReconciliationDO document, List<ProjectOutsourcingOrderItemDO> items,
                        Map<Long, BigDecimal> issued, Map<Long, BigDecimal> receiptQuantities, String adjustmentReason) {
        boolean finalSettlement = document.getFinalPayableAmount() != null;
        Map<Long, BigDecimal> returned = ProjectOutsourcingRepairQuantityPolicy.confirmedByInput(items, receiptQuantities);
        Map<Long, ProjectOutsourcingOrderItemDO> outputs = new HashMap<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if ("OUTPUT".equals(item.getItemRole())) outputs.put(item.getReturnOfItemId(), item);
        }
        List<ProjectOutsourcingReconciliationChargeDO> charges = new ArrayList<>();
        List<ProjectOutsourcingSettlementCalculator.MoneyLine> moneyLines = new ArrayList<>();
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots = new ArrayList<>();
        boolean preciseReference = false;
        for (ProjectOutsourcingOrderItemDO input : items) {
            if (!"INPUT".equals(input.getItemRole())) continue;
            BigDecimal sent = issued.getOrDefault(input.getId(), BigDecimal.ZERO);
            if (sent.compareTo(returned.getOrDefault(input.getId(), BigDecimal.ZERO)) != 0) {
                log.warn("外协维修对账失败：明细{}发出数量与修好及未修好返回合计不相等", input.getId());
                throw invalidParamException("外协维修对账失败：发出数量必须等于修好返回与未修好返回合计");
            }
            ProjectOutsourcingOrderItemDO output = outputs.get(input.getId());
            if (output == null) throw invalidParamException("外协维修对账失败：缺少产品返回配对");
            BigDecimal good = receiptQuantities.getOrDefault(output.getId(), BigDecimal.ZERO);
            if (good.signum() > 0) {
                boolean hasTaxSnapshot = finalSettlement && input.getNetUnitPrice() != null;
                preciseReference |= hasTaxSnapshot;
                ProjectOutsourcingSettlementCalculator.MoneyLine money = hasTaxSnapshot
                        ? calculator.calculateReferenceServiceLine(good, input.getTaxIncludedUnitPrice(), input.getTaxRate())
                        : calculator.calculateServiceLine(good, input.getTaxIncludedUnitPrice(), input.getTaxRate());
                charges.add(ProjectOutsourcingReconciliationChargeDO.builder().reconciliationId(document.getId())
                        .chargeType("SERVICE_FEE").orderItemId(input.getId()).settlementBasis("REPAIRED_RETURN")
                        .quantity(good).taxIncludedUnitPrice(input.getTaxIncludedUnitPrice()).taxRate(input.getTaxRate())
                        .grossAmount(money.getGrossAmount()).netAmount(money.getNetAmount()).taxAmount(money.getTaxAmount())
                        .remark(input.getRemark()).build());
                moneyLines.add(money);
            }
            // 沿用最终对账关闭未执行计划量；返回配对按全部返回计，不把坏件算作取消或损耗。
            addCancellation(snapshots, document.getId(), input, sent);
            addCancellation(snapshots, document.getId(), output, sent);
        }
        BigDecimal adjustment = document.getAdjustmentAmount();
        if (adjustment != null && adjustment.signum() != 0) {
            charges.add(ProjectOutsourcingReconciliationChargeDO.builder().reconciliationId(document.getId())
                    .chargeType("OTHER_ADJUSTMENT").grossAmount(adjustment).netAmount(adjustment)
                    .taxAmount(BigDecimal.ZERO).remark(adjustmentReason).build());
        }
        ProjectOutsourcingSettlementCalculator.Summary summary =
                calculator.summarize(moneyLines, BigDecimal.ZERO, BigDecimal.ZERO, adjustment, preciseReference);
        BigDecimal finalPayableAmount = document.getFinalPayableAmount();
        if (finalPayableAmount != null) {
            summary = new ProjectOutsourcingSettlementCalculator.Summary(summary.getServiceGrossAmount(),
                    summary.getServiceNetAmount(), summary.getServiceTaxAmount(), summary.getCompanyLossCost(),
                    summary.getVendorLossDeduction(), summary.getAdjustmentAmount(), document.getEffectivePayableAmount());
        }
        return new Plan(charges, snapshots, summary, finalPayableAmount, document.getFinalTaxRate(),
                document.getFinalNetPayableAmount());
    }

    private void addCancellation(List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots, Long id,
                                 ProjectOutsourcingOrderItemDO item, BigDecimal actual) {
        BigDecimal before = item.getCancelledQuantity() == null ? BigDecimal.ZERO : item.getCancelledQuantity();
        BigDecimal delta = item.getPlannedQuantity().subtract(before).subtract(actual);
        if (delta.signum() < 0) throw invalidParamException("外协维修对账失败：已确认数量超过订单计划数量");
        if (delta.signum() > 0) snapshots.add(ProjectOutsourcingReconciliationCancelSnapshotDO.builder()
                .reconciliationId(id).orderItemId(item.getId()).cancelledQuantityBefore(before).cancelledQuantityDelta(delta).build());
    }
    @Getter @AllArgsConstructor
    public static class Plan {
        private final List<ProjectOutsourcingReconciliationChargeDO> charges;
        private final List<ProjectOutsourcingReconciliationCancelSnapshotDO> cancelSnapshots;
        private final ProjectOutsourcingSettlementCalculator.Summary summary;
        private final BigDecimal finalPayableAmount;
        private final BigDecimal finalTaxRate;
        private final BigDecimal finalNetPayableAmount;
    }
}
