package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptPostingPlanner.OutputCostSegment;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReceiptCostPolicy;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;

/**
 * Validates locked receipt facts and exposes the frozen values used by reversal posting.
 */
@Component
public class ProjectOutsourcingReceiptFrozenFactValidator {

    private final ProjectOutsourcingReceiptCostPolicy costPolicy;

    public ProjectOutsourcingReceiptFrozenFactValidator(ProjectOutsourcingReceiptCostPolicy costPolicy) {
        this.costPolicy = costPolicy;
    }

    public ValidatedFrozenFacts validate(Long receiptId,
            List<ProjectOutsourcingReceiptItemDO> items,
            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations,
            List<ProjectOutsourcingOutputCostAllocationDO> outputCosts) {
        try {
            return validateFacts(receiptId, items, mappings, allocations, outputCosts);
        } catch (RuntimeException ex) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private ValidatedFrozenFacts validateFacts(Long receiptId,
            List<ProjectOutsourcingReceiptItemDO> items,
            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations,
            List<ProjectOutsourcingOutputCostAllocationDO> outputCosts) {
        if (receiptId == null || items == null || items.isEmpty()
                || mappings == null || allocations == null || outputCosts == null) {
            throw new IllegalArgumentException();
        }
        Map<Long, ProjectOutsourcingReceiptItemDO> itemById = indexItems(receiptId, items);
        Map<Long, ProjectOutsourcingVirtualOutflowAllocationDO> allocationById =
                indexAllocations(receiptId, allocations, itemById);
        Map<Long, FrozenValue> frozenValues = validateVirtualItems(items, allocations);
        List<OutputCostSegment> expectedSegments = costPolicy.bindExplicitMappings(
                receiptId, mappings, itemById, allocations);
        Map<String, OutputCostSegment> expectedByKey = new LinkedHashMap<>();
        for (OutputCostSegment segment : expectedSegments) {
            Long allocationId = allocations.get(segment.getAllocationIndex()).getId();
            if (expectedByKey.put(key(allocationId, segment.getOutputReceiptItemId()), segment) != null) {
                throw new IllegalArgumentException();
            }
        }
        Map<Long, List<ProjectOutsourcingOutputCostAllocationDO>> costsByOutput = new LinkedHashMap<>();
        Set<String> actualKeys = new LinkedHashSet<>();
        for (ProjectOutsourcingOutputCostAllocationDO cost : outputCosts) {
            validateCostRow(cost, itemById, allocationById, expectedByKey, actualKeys);
            costsByOutput.computeIfAbsent(cost.getOutputReceiptItemId(), ignored -> new ArrayList<>()).add(cost);
        }
        if (!actualKeys.equals(expectedByKey.keySet())) {
            throw new IllegalArgumentException();
        }
        for (ProjectOutsourcingReceiptItemDO item : items) {
            if (!"PROCESSED_OUTPUT".equals(item.getItemType())) {
                continue;
            }
            List<ProjectOutsourcingOutputCostAllocationDO> costs = costsByOutput.get(item.getId());
            if (costs == null || costs.isEmpty()) {
                throw new IllegalArgumentException();
            }
            frozenValues.put(item.getId(), validateOutputValue(item, costs));
        }
        return new ValidatedFrozenFacts(frozenValues);
    }

    private static Map<Long, ProjectOutsourcingReceiptItemDO> indexItems(
            Long receiptId, List<ProjectOutsourcingReceiptItemDO> items) {
        Map<Long, ProjectOutsourcingReceiptItemDO> result = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO item : items) {
            if (item == null || item.getId() == null || !Objects.equals(receiptId, item.getReceiptId())
                    || !isPositiveQuantity(item.getQuantity()) || result.put(item.getId(), item) != null
                    || item.getTargetWarehouseCode() != null && item.getTargetStockLedgerId() == null) {
                throw new IllegalArgumentException();
            }
        }
        return result;
    }

    private static Map<Long, ProjectOutsourcingVirtualOutflowAllocationDO> indexAllocations(
            Long receiptId, List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations,
            Map<Long, ProjectOutsourcingReceiptItemDO> itemById) {
        Map<Long, ProjectOutsourcingVirtualOutflowAllocationDO> result = new LinkedHashMap<>();
        for (ProjectOutsourcingVirtualOutflowAllocationDO allocation : allocations) {
            ProjectOutsourcingReceiptItemDO item = allocation == null ? null
                    : itemById.get(allocation.getOutflowItemId());
            if (allocation == null || allocation.getId() == null
                    || !"OUTSOURCING_RECEIPT".equals(allocation.getOutflowType())
                    || !Objects.equals(receiptId, allocation.getOutflowId()) || item == null
                    || !isVirtualOutflow(item.getItemType()) || allocation.getSourceIssueItemId() == null
                    || allocation.getSourceStockLedgerId() == null
                    || !isPositiveQuantity(allocation.getQuantity())
                    || !isNonNegativeMoney(allocation.getUnitCost())
                    || !isNonNegativeMoney(allocation.getAmount())
                    || result.put(allocation.getId(), allocation) != null) {
                throw new IllegalArgumentException();
            }
        }
        return result;
    }

    private static Map<Long, FrozenValue> validateVirtualItems(
            List<ProjectOutsourcingReceiptItemDO> items,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations) {
        Map<Long, FrozenValue> result = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO item : items) {
            if (!isVirtualOutflow(item.getItemType())) {
                continue;
            }
            BigDecimal quantity = BigDecimal.ZERO;
            BigDecimal amount = BigDecimal.ZERO;
            for (ProjectOutsourcingVirtualOutflowAllocationDO allocation : allocations) {
                if (Objects.equals(item.getId(), allocation.getOutflowItemId())) {
                    quantity = quantity.add(allocation.getQuantity());
                    amount = amount.add(allocation.getAmount());
                }
            }
            if (quantity.compareTo(item.getQuantity()) != 0 || quantity.signum() <= 0 || !isNonNegativeMoney(amount)) {
                throw new IllegalArgumentException();
            }
            result.put(item.getId(), new FrozenValue(
                    amount.divide(quantity, 2, RoundingMode.HALF_UP), amount));
        }
        return result;
    }

    private static void validateCostRow(ProjectOutsourcingOutputCostAllocationDO cost,
            Map<Long, ProjectOutsourcingReceiptItemDO> itemById,
            Map<Long, ProjectOutsourcingVirtualOutflowAllocationDO> allocationById,
            Map<String, OutputCostSegment> expectedByKey, Set<String> actualKeys) {
        ProjectOutsourcingReceiptItemDO output = cost == null ? null
                : itemById.get(cost.getOutputReceiptItemId());
        ProjectOutsourcingVirtualOutflowAllocationDO allocation = cost == null ? null
                : allocationById.get(cost.getConsumptionAllocationId());
        String key = cost == null ? null : key(cost.getConsumptionAllocationId(), cost.getOutputReceiptItemId());
        OutputCostSegment expected = expectedByKey.get(key);
        if (cost == null || output == null || !"PROCESSED_OUTPUT".equals(output.getItemType())
                || allocation == null || expected == null || !actualKeys.add(key)
                || cost.getAllocatedInputQuantity() == null
                || cost.getAllocatedInputQuantity().compareTo(expected.getQuantity()) != 0
                || cost.getAllocatedInputCost() == null
                || cost.getAllocatedInputCost().compareTo(expected.getAmount()) != 0
                || cost.getOutputQuantity() == null
                || cost.getOutputQuantity().compareTo(output.getQuantity()) != 0
                || !isNonNegativeMoney(cost.getServiceGrossAmount())
                || !isNonNegativeMoney(cost.getServiceNetAmount()) || !isMoney(cost.getServiceTaxAmount())
                || cost.getServiceGrossAmount().compareTo(
                        cost.getServiceNetAmount().add(cost.getServiceTaxAmount())) != 0
                || !isNonNegativeMoney(cost.getOutputUnitCost()) || !isMoney(cost.getRoundingRemainder())) {
            throw new IllegalArgumentException();
        }
    }

    private static FrozenValue validateOutputValue(ProjectOutsourcingReceiptItemDO output,
            List<ProjectOutsourcingOutputCostAllocationDO> costs) {
        costs.sort(Comparator.comparing(ProjectOutsourcingOutputCostAllocationDO::getConsumptionAllocationId));
        ProjectOutsourcingOutputCostAllocationDO carrier = costs.get(costs.size() - 1);
        BigDecimal inputCost = BigDecimal.ZERO;
        BigDecimal serviceNet = BigDecimal.ZERO;
        BigDecimal remainder = BigDecimal.ZERO;
        BigDecimal unitCost = carrier.getOutputUnitCost();
        for (ProjectOutsourcingOutputCostAllocationDO cost : costs) {
            if (cost != carrier && (cost.getServiceGrossAmount().signum() != 0
                    || cost.getServiceNetAmount().signum() != 0 || cost.getServiceTaxAmount().signum() != 0
                    || cost.getRoundingRemainder().signum() != 0)
                    || cost.getOutputUnitCost().compareTo(unitCost) != 0) {
                throw new IllegalArgumentException();
            }
            inputCost = inputCost.add(cost.getAllocatedInputCost());
            serviceNet = serviceNet.add(cost.getServiceNetAmount());
            remainder = remainder.add(cost.getRoundingRemainder());
        }
        BigDecimal roundedOutputAmount = money(output.getQuantity().multiply(unitCost));
        BigDecimal frozenAmount = roundedOutputAmount.add(remainder);
        if (!isNonNegativeMoney(frozenAmount)
                || money(inputCost.add(serviceNet)).compareTo(frozenAmount) != 0) {
            throw new IllegalArgumentException();
        }
        return new FrozenValue(unitCost, frozenAmount);
    }

    private static String key(Long allocationId, Long outputId) {
        return allocationId + ":" + outputId;
    }

    private static boolean isVirtualOutflow(String type) {
        return "INPUT_CONSUMPTION".equals(type) || "UNUSED_INPUT_RETURN".equals(type)
                || "REPAIRED_RETURN".equals(type);
    }

    private static boolean isPositiveQuantity(BigDecimal value) {
        return isDecimal(value, 4) && value.signum() > 0;
    }

    private static boolean isMoney(BigDecimal value) {
        return isDecimal(value, 2);
    }

    private static boolean isNonNegativeMoney(BigDecimal value) {
        return isMoney(value) && value.signum() >= 0;
    }

    private static boolean isDecimal(BigDecimal value, int scale) {
        if (value == null) {
            return false;
        }
        try {
            return value.setScale(scale, RoundingMode.UNNECESSARY).precision() <= 18;
        } catch (ArithmeticException ex) {
            return false;
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public static final class ValidatedFrozenFacts {

        private final Map<Long, FrozenValue> valueByItemId;

        private ValidatedFrozenFacts(Map<Long, FrozenValue> valueByItemId) {
            this.valueByItemId = Collections.unmodifiableMap(new LinkedHashMap<>(valueByItemId));
        }

        public FrozenValue getValue(Long itemId) {
            FrozenValue value = valueByItemId.get(itemId);
            if (value == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            return value;
        }

    }

    public static final class FrozenValue {

        private final BigDecimal unitCost;
        private final BigDecimal amount;

        private FrozenValue(BigDecimal unitCost, BigDecimal amount) {
            this.unitCost = unitCost;
            this.amount = amount;
        }

        public BigDecimal getUnitCost() {
            return unitCost;
        }

        public BigDecimal getAmount() {
            return amount;
        }

    }

}
