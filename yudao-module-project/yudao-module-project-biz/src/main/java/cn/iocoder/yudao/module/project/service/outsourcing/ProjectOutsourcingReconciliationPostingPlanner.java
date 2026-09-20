package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueLotFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptServiceFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_SETTLEMENT_INVALID;

@Component
public class ProjectOutsourcingReconciliationPostingPlanner {

    private static final String BUSINESS_TYPE = "OUTSOURCING_RECONCILIATION";
    private static final String SERVICE_FEE = "SERVICE_FEE";
    private static final String LOSS_DEDUCTION = "LOSS_DEDUCTION";
    private static final String OTHER_ADJUSTMENT = "OTHER_ADJUSTMENT";
    private static final String FIXED = "FIXED";
    private static final String PROCESSED_OUTPUT = "PROCESSED_OUTPUT";
    private static final String REPAIRED_RETURN = "REPAIRED_RETURN";
    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");

    private final ProjectOutsourcingAllocationService allocationService;
    private final ProjectOutsourcingSettlementCalculator calculator;

    public ProjectOutsourcingReconciliationPostingPlanner(ProjectOutsourcingAllocationService allocationService,
            ProjectOutsourcingSettlementCalculator calculator) {
        this.allocationService = allocationService;
        this.calculator = calculator;
    }

    public Plan prepare(ProjectOutsourcingReconciliationDO reconciliation, ProjectOutsourcingOrderDO order,
            List<ProjectOutsourcingOrderItemDO> orderItems, List<ProjectOutsourcingReconciliationLossDO> losses,
            List<ProjectOutsourcingIssueLotFactDO> issueFacts, Map<Long, BigDecimal> receiptAllocated,
            Map<Long, BigDecimal> receiptQuantities,
            List<ProjectOutsourcingReceiptServiceFactDO> processedFacts, String adjustmentReason) {
        Map<Long, ProjectOutsourcingOrderItemDO> itemById = indexItems(orderItems);
        PreparedLosses preparedLosses = prepareLosses(
                reconciliation, order, losses, itemById, issueFacts, receiptAllocated);
        PreparedCharges preparedCharges = prepareCharges(reconciliation, orderItems, losses,
                preparedLosses.amountByLossId, receiptQuantities, processedFacts, adjustmentReason);
        ProjectOutsourcingSettlementCalculator.Summary summary = calculator.summarize(
                preparedCharges.moneyLines, preparedLosses.companyAmount,
                preparedLosses.vendorAmount, reconciliation.getAdjustmentAmount());
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots = prepareCancellationSnapshots(
                reconciliation.getId(), orderItems, issueFacts, receiptQuantities);
        return new Plan(preparedLosses.values, preparedLosses.stockMutations,
                preparedCharges.rows, snapshots, summary);
    }

    private PreparedLosses prepareLosses(ProjectOutsourcingReconciliationDO reconciliation,
            ProjectOutsourcingOrderDO order, List<ProjectOutsourcingReconciliationLossDO> losses,
            Map<Long, ProjectOutsourcingOrderItemDO> itemById, List<ProjectOutsourcingIssueLotFactDO> issueFacts,
            Map<Long, BigDecimal> receiptAllocated) {
        Map<Long, BigDecimal> reconciliationAllocated = new LinkedHashMap<>();
        List<LossValuation> values = new ArrayList<>();
        List<ProjectStockMutationDTO> mutations = new ArrayList<>();
        Map<Long, BigDecimal> amountByLossId = new LinkedHashMap<>();
        BigDecimal company = BigDecimal.ZERO;
        BigDecimal vendor = BigDecimal.ZERO;
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            List<ProjectOutsourcingAllocationService.IssueLot> candidates = new ArrayList<>();
            for (ProjectOutsourcingIssueLotFactDO fact : issueFacts) {
                if (!Objects.equals(loss.getOrderItemId(), fact.getOrderItemId())) {
                    continue;
                }
                BigDecimal allocated = receiptAllocated.getOrDefault(fact.getIssueItemId(), BigDecimal.ZERO)
                        .add(reconciliationAllocated.getOrDefault(fact.getIssueItemId(), BigDecimal.ZERO));
                candidates.add(new ProjectOutsourcingAllocationService.IssueLot(fact.getIssueItemId(),
                        fact.getTargetStockLedgerId(), fact.getConfirmedAt(), fact.getIssuedQuantity(), allocated,
                        fact.getInventoryUnitCost()));
            }
            List<ProjectOutsourcingAllocationService.VirtualOutflowAllocation> allocations =
                    allocationService.allocateVirtualOutflow(loss.getQuantity(), candidates);
            BigDecimal amount = allocations.stream().map(ProjectOutsourcingAllocationService
                            .VirtualOutflowAllocation::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal unitCost = amount.divide(loss.getQuantity(), 2, RoundingMode.HALF_UP);
            if ("VENDOR".equals(loss.getResponsibility()) && amount.signum() <= 0) {
                throw invalid("vendor loss deduction must be positive");
            }
            for (ProjectOutsourcingAllocationService.VirtualOutflowAllocation allocation : allocations) {
                reconciliationAllocated.merge(allocation.getSourceIssueItemId(), allocation.getQuantity(),
                        BigDecimal::add);
            }
            values.add(new LossValuation(loss, unitCost, amount, allocations));
            amountByLossId.put(loss.getId(), amount);
            if ("COMPANY".equals(loss.getResponsibility())) {
                company = company.add(amount);
            } else {
                vendor = vendor.add(amount);
            }
            ProjectOutsourcingOrderItemDO item = itemById.get(loss.getOrderItemId());
            if (item == null || !"INPUT".equals(item.getItemRole())) {
                throw invalid("loss order item is invalid");
            }
            // Loss is supplier-side usage of material already issued from physical stock.

        }
        requireExactInputConsumption(issueFacts, receiptAllocated, reconciliationAllocated);
        return new PreparedLosses(values, mutations, amountByLossId,
                company.setScale(2, RoundingMode.UNNECESSARY),
                vendor.setScale(2, RoundingMode.UNNECESSARY));
    }

    private void requireExactInputConsumption(List<ProjectOutsourcingIssueLotFactDO> issueFacts,
            Map<Long, BigDecimal> receiptAllocated, Map<Long, BigDecimal> reconciliationAllocated) {
        for (ProjectOutsourcingIssueLotFactDO fact : issueFacts) {
            BigDecimal allocated = receiptAllocated.getOrDefault(fact.getIssueItemId(), BigDecimal.ZERO)
                    .add(reconciliationAllocated.getOrDefault(fact.getIssueItemId(), BigDecimal.ZERO));
            if (fact.getIssuedQuantity() == null || allocated.compareTo(fact.getIssuedQuantity()) != 0) {
                throw invalid("issued quantity must equal receipt and reconciliation allocations");
            }
        }
    }

    private PreparedCharges prepareCharges(ProjectOutsourcingReconciliationDO reconciliation,
            List<ProjectOutsourcingOrderItemDO> orderItems, List<ProjectOutsourcingReconciliationLossDO> losses,
            Map<Long, BigDecimal> amountByLossId, Map<Long, BigDecimal> receiptQuantities,
            List<ProjectOutsourcingReceiptServiceFactDO> processedFacts, String adjustmentReason) {
        Map<Long, ProjectOutsourcingOrderItemDO> itemById = indexItems(orderItems);
        Map<Long, ProjectOutsourcingOrderItemDO> repairedOutputByInputId = indexRepairedOutputs(orderItems);
        Map<Long, ProjectOutsourcingOrderItemDO> processedItems = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : orderItems) {
            if (PROCESSED_OUTPUT.equals(item.getSettlementBasis())) {
                if (!"OUTPUT".equals(item.getItemRole())) {
                    throw invalid("processed output settlement item must be an output");
                }
                processedItems.put(item.getId(), item);
            }
        }
        Map<Long, ProjectOutsourcingReceiptServiceFactDO> processedByItem = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptServiceFactDO fact : processedFacts) {
            if (fact == null || !processedItems.containsKey(fact.getOrderItemId())
                    || fact.getReceiptQuantity() == null || fact.getReceiptQuantity().signum() < 0
                    || processedByItem.put(fact.getOrderItemId(), fact) != null) {
                throw invalid("processed output service facts do not match settlement items");
            }
        }
        for (Long itemId : processedItems.keySet()) {
            BigDecimal received = receiptQuantities.getOrDefault(itemId, BigDecimal.ZERO);
            ProjectOutsourcingReceiptServiceFactDO fact = processedByItem.get(itemId);
            BigDecimal allocated = fact == null ? BigDecimal.ZERO : fact.getReceiptQuantity();
            if (received == null || received.signum() < 0 || received.compareTo(allocated) != 0) {
                throw invalid("processed output receipt and service allocation quantities must be equal");
            }
        }
        List<ProjectOutsourcingReconciliationChargeDO> rows = new ArrayList<>();
        List<ProjectOutsourcingSettlementCalculator.MoneyLine> moneyLines = new ArrayList<>();
        for (ProjectOutsourcingOrderItemDO item : orderItems) {
            BigDecimal quantity;
            ProjectOutsourcingSettlementCalculator.MoneyLine money;
            if (PROCESSED_OUTPUT.equals(item.getSettlementBasis())) {
                ProjectOutsourcingReceiptServiceFactDO fact = processedByItem.get(item.getId());
                if (fact == null || fact.getReceiptQuantity().signum() == 0) {
                    continue;
                }
                quantity = fact.getReceiptQuantity();
                money = copiedMoney(fact);
            } else if (FIXED.equals(item.getSettlementBasis())) {
                quantity = item.getSettlementQuantity();
                money = calculator.calculateServiceLine(quantity, item.getTaxIncludedUnitPrice(), item.getTaxRate());
            } else if (REPAIRED_RETURN.equals(item.getSettlementBasis())) {
                ProjectOutsourcingOrderItemDO output = repairedOutputByInputId.get(item.getId());
                if (!"INPUT".equals(item.getItemRole()) || output == null
                        || !"OUTPUT".equals(output.getItemRole())) {
                    throw invalid("repaired return output/input pair is missing");
                }
                quantity = receiptQuantities.getOrDefault(output.getId(), BigDecimal.ZERO);
                if (quantity.signum() == 0) {
                    continue;
                }
                money = calculator.calculateServiceLine(quantity, item.getTaxIncludedUnitPrice(), item.getTaxRate());
            } else {
                throw invalid("unsupported settlement basis");
            }
            rows.add(serviceCharge(reconciliation.getId(), item, quantity, money));
            moneyLines.add(money);
        }
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            if ("VENDOR".equals(loss.getResponsibility())) {
                BigDecimal amount = amountByLossId.get(loss.getId());
                rows.add(ProjectOutsourcingReconciliationChargeDO.builder()
                        .reconciliationId(reconciliation.getId()).chargeType(LOSS_DEDUCTION).lossId(loss.getId())
                        .grossAmount(amount).netAmount(amount).taxAmount(ZERO_MONEY).remark(loss.getReason()).build());
            }
        }
        if (reconciliation.getAdjustmentAmount().signum() != 0) {
            rows.add(ProjectOutsourcingReconciliationChargeDO.builder()
                    .reconciliationId(reconciliation.getId()).chargeType(OTHER_ADJUSTMENT)
                    .grossAmount(reconciliation.getAdjustmentAmount()).netAmount(reconciliation.getAdjustmentAmount())
                    .taxAmount(ZERO_MONEY).remark(adjustmentReason).build());
        }
        return new PreparedCharges(rows, moneyLines);
    }

    private ProjectOutsourcingSettlementCalculator.MoneyLine copiedMoney(
            ProjectOutsourcingReceiptServiceFactDO fact) {
        if (fact.getGrossAmount() == null || fact.getNetAmount() == null || fact.getTaxAmount() == null
                || fact.getGrossAmount().signum() < 0 || fact.getNetAmount().signum() < 0
                || fact.getNetAmount().add(fact.getTaxAmount()).compareTo(fact.getGrossAmount()) != 0) {
            throw invalid("processed output service fact is invalid");
        }
        return new ProjectOutsourcingSettlementCalculator.MoneyLine(
                fact.getGrossAmount(), fact.getNetAmount(), fact.getTaxAmount());
    }

    private List<ProjectOutsourcingReconciliationCancelSnapshotDO> prepareCancellationSnapshots(Long id,
            List<ProjectOutsourcingOrderItemDO> orderItems, List<ProjectOutsourcingIssueLotFactDO> issueFacts,
            Map<Long, BigDecimal> receiptQuantities) {
        Map<Long, BigDecimal> issued = new LinkedHashMap<>();
        for (ProjectOutsourcingIssueLotFactDO fact : issueFacts) {
            issued.merge(fact.getOrderItemId(), fact.getIssuedQuantity(), BigDecimal::add);
        }
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots = new ArrayList<>();
        for (ProjectOutsourcingOrderItemDO item : orderItems) {
            BigDecimal actual = "INPUT".equals(item.getItemRole())
                    ? issued.getOrDefault(item.getId(), BigDecimal.ZERO)
                    : receiptQuantities.getOrDefault(item.getId(), BigDecimal.ZERO);
            BigDecimal before = item.getCancelledQuantity() == null ? BigDecimal.ZERO : item.getCancelledQuantity();
            BigDecimal available = item.getPlannedQuantity().subtract(before);
            if (actual.signum() < 0 || actual.compareTo(available) > 0) {
                throw invalid("confirmed child quantity exceeds net order quantity");
            }
            BigDecimal delta = available.subtract(actual);
            if (delta.signum() > 0) {
                snapshots.add(ProjectOutsourcingReconciliationCancelSnapshotDO.builder().reconciliationId(id)
                        .orderItemId(item.getId()).cancelledQuantityBefore(before)
                        .cancelledQuantityDelta(delta).build());
            }
        }
        return snapshots;
    }

    private ProjectOutsourcingReconciliationChargeDO serviceCharge(Long id,
            ProjectOutsourcingOrderItemDO item, BigDecimal quantity,
            ProjectOutsourcingSettlementCalculator.MoneyLine money) {
        return ProjectOutsourcingReconciliationChargeDO.builder().reconciliationId(id)
                .chargeType(SERVICE_FEE).orderItemId(item.getId()).settlementBasis(item.getSettlementBasis())
                .quantity(quantity).taxIncludedUnitPrice(item.getTaxIncludedUnitPrice()).taxRate(item.getTaxRate())
                .grossAmount(money.getGrossAmount()).netAmount(money.getNetAmount())
                .taxAmount(money.getTaxAmount()).remark(item.getRemark()).build();
    }

    private Map<Long, ProjectOutsourcingOrderItemDO> indexItems(List<ProjectOutsourcingOrderItemDO> items) {
        Map<Long, ProjectOutsourcingOrderItemDO> values = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (item == null || item.getId() == null || values.put(item.getId(), item) != null) {
                throw invalid("order item facts are invalid");
            }
        }
        return values;
    }

    private Map<Long, ProjectOutsourcingOrderItemDO> indexRepairedOutputs(
            List<ProjectOutsourcingOrderItemDO> items) {
        Map<Long, ProjectOutsourcingOrderItemDO> values = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (!"OUTPUT".equals(item.getItemRole()) || item.getReturnOfItemId() == null) {
                continue;
            }
            if (values.put(item.getReturnOfItemId(), item) != null) {
                throw invalid("repaired return input has multiple outputs");
            }
        }
        return values;
    }

    private String lossStockKey(Long reconciliationId, Long lossId) {
        return "OSRC:" + reconciliationId + ":" + lossId + ":LOSS:P";
    }

    private ServiceException invalid(String message) {
        return new ServiceException(OUTSOURCING_SETTLEMENT_INVALID.getCode(), message);
    }

    @Getter
    @AllArgsConstructor
    public static final class Plan {
        private final List<LossValuation> lossValuations;
        private final List<ProjectStockMutationDTO> stockMutations;
        private final List<ProjectOutsourcingReconciliationChargeDO> charges;
        private final List<ProjectOutsourcingReconciliationCancelSnapshotDO> cancelSnapshots;
        private final ProjectOutsourcingSettlementCalculator.Summary summary;
    }

    @Getter
    @AllArgsConstructor
    public static final class LossValuation {
        private final ProjectOutsourcingReconciliationLossDO loss;
        private final BigDecimal unitCost;
        private final BigDecimal amount;
        private final List<ProjectOutsourcingAllocationService.VirtualOutflowAllocation> allocations;
    }

    private static final class PreparedLosses {
        private final List<LossValuation> values;
        private final List<ProjectStockMutationDTO> stockMutations;
        private final Map<Long, BigDecimal> amountByLossId;
        private final BigDecimal companyAmount;
        private final BigDecimal vendorAmount;

        private PreparedLosses(List<LossValuation> values, List<ProjectStockMutationDTO> stockMutations,
                Map<Long, BigDecimal> amountByLossId, BigDecimal companyAmount, BigDecimal vendorAmount) {
            this.values = values;
            this.stockMutations = stockMutations;
            this.amountByLossId = amountByLossId;
            this.companyAmount = companyAmount;
            this.vendorAmount = vendorAmount;
        }
    }

    private static final class PreparedCharges {
        private final List<ProjectOutsourcingReconciliationChargeDO> rows;
        private final List<ProjectOutsourcingSettlementCalculator.MoneyLine> moneyLines;

        private PreparedCharges(List<ProjectOutsourcingReconciliationChargeDO> rows,
                List<ProjectOutsourcingSettlementCalculator.MoneyLine> moneyLines) {
            this.rows = rows;
            this.moneyLines = moneyLines;
        }
    }

}
