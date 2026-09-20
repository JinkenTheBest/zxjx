package cn.iocoder.yudao.module.project.service.outsourcing;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_NOT_BALANCED;

@Service
public class ProjectOutsourcingAllocationServiceImpl implements ProjectOutsourcingAllocationService {

    private static final int DECIMAL_PRECISION = 18;
    private static final int QUANTITY_SCALE = 4;
    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal MAX_CUMULATIVE_ROUNDING_DELTA = new BigDecimal("0.01");

    @Override
    public List<VirtualOutflowAllocation> allocateVirtualOutflow(BigDecimal requestedQuantity,
                                                                 List<IssueLot> candidates) {
        requirePositive(requestedQuantity);
        if (candidates == null || candidates.isEmpty()) {
            throw exception(OUTSOURCING_QUANTITY_EXCEEDED);
        }
        List<IssueLot> ordered = new ArrayList<>(candidates);
        Set<Long> issueItemIds = new HashSet<>();
        for (IssueLot candidate : ordered) {
            validateIssueLot(candidate, issueItemIds);
        }
        ordered.sort(Comparator.comparing(IssueLot::getConfirmedAt)
                .thenComparing(IssueLot::getSourceStockLedgerId)
                .thenComparing(IssueLot::getIssueItemId));

        BigDecimal remaining = requestedQuantity;
        List<VirtualOutflowAllocation> result = new ArrayList<>();
        for (IssueLot candidate : ordered) {
            BigDecimal available = candidate.getIssuedQuantity().subtract(candidate.getAllocatedQuantity());
            if (available.signum() == 0) {
                continue;
            }
            BigDecimal allocated = remaining.min(available);
            BigDecimal sourceAmount = money(candidate.getIssuedQuantity().multiply(candidate.getUnitCost()));
            BigDecimal targetAllocatedQuantity = candidate.getAllocatedQuantity().add(allocated);
            BigDecimal targetAllocatedAmount = targetAllocatedQuantity.compareTo(candidate.getIssuedQuantity()) == 0
                    ? sourceAmount : money(targetAllocatedQuantity.multiply(candidate.getUnitCost()));
            BigDecimal amount = targetAllocatedAmount.subtract(candidate.getAllocatedAmount());
            if (!isNonNegativeMoney(amount)) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            result.add(new VirtualOutflowAllocation(candidate.getIssueItemId(),
                    candidate.getSourceStockLedgerId(), allocated, candidate.getUnitCost(), amount));
            remaining = remaining.subtract(allocated);
            if (remaining.signum() == 0) {
                return result;
            }
        }
        throw exception(OUTSOURCING_QUANTITY_EXCEEDED);
    }

    @Override
    public ServiceAmounts calculateServiceAmounts(ServiceLineFacts released, CumulativeServiceFacts cumulative,
                                                   BigDecimal receiptQuantity) {
        validateServiceFacts(released, cumulative, receiptQuantity);
        BigDecimal targetQuantity = cumulative.getReceiptQuantity().add(receiptQuantity);
        if (targetQuantity.compareTo(released.getReleasedQuantity()) > 0) {
            throw exception(OUTSOURCING_QUANTITY_EXCEEDED);
        }

        BigDecimal releasedNet = money(released.getGrossAmount().divide(
                BigDecimal.ONE.add(released.getTaxRate().divide(ONE_HUNDRED)), 10, RoundingMode.HALF_UP));
        BigDecimal targetGross = cumulativeAmount(released.getGrossAmount(), targetQuantity,
                released.getReleasedQuantity());
        BigDecimal targetNet = cumulativeAmount(releasedNet, targetQuantity, released.getReleasedQuantity());
        BigDecimal targetTax = targetGross.subtract(targetNet);
        validateCumulativeAmounts(released, cumulative, releasedNet);
        if (!isNonNegativeMoney(targetGross) || !isNonNegativeMoney(targetNet)
                || !isNonNegativeMoney(targetTax)) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        ServiceAmounts result = new ServiceAmounts(targetGross.subtract(cumulative.getGrossAmount()),
                targetNet.subtract(cumulative.getNetAmount()), targetTax.subtract(cumulative.getTaxAmount()));
        validateServiceAmounts(result);
        return result;
    }

    @Override
    public List<OutputCostAllocation> allocateOutputCosts(List<ConsumptionAllocation> consumptions,
                                                          List<OutputDeclaration> outputs,
                                                          Map<Long, ServiceAmounts> serviceAmountsByOutput) {
        if (consumptions == null || consumptions.isEmpty() || outputs == null || outputs.isEmpty()
                || serviceAmountsByOutput == null) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        Map<Long, ConsumptionAllocation> consumptionById = indexConsumptions(consumptions);
        Set<Long> assignedConsumptionIds = new HashSet<>();
        Set<Long> outputIds = new HashSet<>();
        List<OutputCostAllocation> result = new ArrayList<>();
        for (OutputDeclaration output : outputs) {
            validateOutput(output, outputIds);
            ServiceAmounts serviceAmounts = serviceAmountsByOutput.get(output.getOutputReceiptItemId());
            validateServiceAmounts(serviceAmounts);

            BigDecimal inputQuantity = BigDecimal.ZERO;
            BigDecimal inputCost = BigDecimal.ZERO;
            List<ConsumptionAllocation> outputConsumptions = new ArrayList<>();
            for (Long consumptionId : output.getConsumptionAllocationIds()) {
                ConsumptionAllocation consumption = consumptionById.get(consumptionId);
                if (consumption == null || !assignedConsumptionIds.add(consumptionId)) {
                    throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
                }
                inputQuantity = inputQuantity.add(consumption.getQuantity());
                inputCost = inputCost.add(consumption.getAmount());
                outputConsumptions.add(consumption);
            }
            BigDecimal totalCost = inputCost.add(serviceAmounts.getNetAmount());
            if (!isPositiveQuantity(inputQuantity) || !isNonNegativeMoney(inputCost)
                    || !isNonNegativeMoney(totalCost)) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            BigDecimal unitCost = money(totalCost
                    .divide(output.getOutputQuantity(), 10, RoundingMode.HALF_UP));
            if (!isNonNegativeMoney(unitCost)) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            result.add(new OutputCostAllocation(output.getOutputReceiptItemId(),
                    outputConsumptions, inputQuantity, money(inputCost), output.getOutputQuantity(),
                    serviceAmounts.getGrossAmount(), serviceAmounts.getNetAmount(), serviceAmounts.getTaxAmount(),
                    unitCost));
        }
        if (assignedConsumptionIds.size() != consumptionById.size()
                || serviceAmountsByOutput.size() != outputIds.size()
                || !serviceAmountsByOutput.keySet().equals(outputIds)) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        result.sort(Comparator.comparing(OutputCostAllocation::getOutputReceiptItemId));
        return result;
    }

    @Override
    public List<OutputCostPersistenceRow> buildOutputCostPersistenceRows(List<OutputCostAllocation> allocations,
                                                                         Map<Long, BigDecimal> roundingByOutput) {
        if (allocations == null || allocations.isEmpty() || roundingByOutput == null) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        Set<Long> outputIds = new HashSet<>();
        for (OutputCostAllocation allocation : allocations) {
            validateOutputCostAllocation(allocation, outputIds);
        }
        List<OutputCostAllocation> orderedAllocations = new ArrayList<>(allocations);
        orderedAllocations.sort(Comparator.comparing(OutputCostAllocation::getOutputReceiptItemId));
        Set<Long> segmentIds = new HashSet<>();
        Set<String> persistenceKeys = new HashSet<>();
        BigDecimal targetAmount = BigDecimal.ZERO;
        BigDecimal roundedAmount = BigDecimal.ZERO;
        BigDecimal roundingAmount = BigDecimal.ZERO;
        List<RoundedOutputAmount> roundedOutputs = new ArrayList<>();
        List<OutputCostPersistenceRow> rows = new ArrayList<>();
        for (OutputCostAllocation allocation : orderedAllocations) {
            BigDecimal roundingRemainder = roundingByOutput.get(allocation.getOutputReceiptItemId());
            if (!isMoney(roundingRemainder)) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            List<ConsumptionAllocation> orderedConsumptions = new ArrayList<>(allocation.getConsumptions());
            for (ConsumptionAllocation consumption : orderedConsumptions) {
                validatePersistenceConsumption(
                        allocation.getOutputReceiptItemId(), consumption, segmentIds, persistenceKeys);
            }
            orderedConsumptions.sort(Comparator
                    .comparing(ConsumptionAllocation::getConsumptionAllocationId)
                    .thenComparing(ConsumptionAllocation::getId));
            BigDecimal inputQuantity = BigDecimal.ZERO;
            BigDecimal inputCost = BigDecimal.ZERO;
            ConsumptionAllocation carrier = orderedConsumptions.get(orderedConsumptions.size() - 1);
            for (ConsumptionAllocation consumption : orderedConsumptions) {
                inputQuantity = inputQuantity.add(consumption.getQuantity());
                inputCost = inputCost.add(consumption.getAmount());
                boolean moneyCarrier = carrier == consumption;
                rows.add(new OutputCostPersistenceRow(allocation.getOutputReceiptItemId(),
                        consumption.getConsumptionAllocationId(),
                        consumption.getQuantity(), consumption.getAmount(), allocation.getOutputQuantity(),
                        moneyCarrier ? allocation.getServiceGrossAmount() : zeroMoney(),
                        moneyCarrier ? allocation.getServiceNetAmount() : zeroMoney(),
                        moneyCarrier ? allocation.getServiceTaxAmount() : zeroMoney(), allocation.getOutputUnitCost(),
                        moneyCarrier ? roundingRemainder : zeroMoney()));
            }
            if (inputQuantity.compareTo(allocation.getAllocatedInputQuantity()) != 0
                    || money(inputCost).compareTo(allocation.getAllocatedInputCost()) != 0) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            targetAmount = targetAmount.add(allocation.getAllocatedInputCost())
                    .add(allocation.getServiceNetAmount());
            BigDecimal outputAmount = money(allocation.getOutputQuantity().multiply(allocation.getOutputUnitCost()));
            roundedAmount = roundedAmount.add(outputAmount);
            roundedOutputs.add(new RoundedOutputAmount(allocation.getOutputReceiptItemId(), outputAmount));
            roundingAmount = roundingAmount.add(roundingRemainder);
        }
        Map<Long, BigDecimal> expectedRounding = allocateRoundingAdjustment(money(targetAmount), roundedOutputs);
        if (!sameMoneyByKey(expectedRounding, roundingByOutput)
                || money(roundedAmount.add(roundingAmount)).compareTo(money(targetAmount)) != 0) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        return rows;
    }

    @Override
    public Map<Long, BigDecimal> allocateRoundingAdjustment(BigDecimal targetAmount,
                                                            List<RoundedOutputAmount> roundedAmounts) {
        if (!isNonNegativeMoney(targetAmount) || roundedAmounts == null || roundedAmounts.isEmpty()) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        Set<Long> outputIds = new HashSet<>();
        BigDecimal roundedTotal = BigDecimal.ZERO;
        for (RoundedOutputAmount roundedAmount : roundedAmounts) {
            if (roundedAmount == null || roundedAmount.getOutputReceiptItemId() == null
                    || !isNonNegativeMoney(roundedAmount.getRoundedAmount())
                    || !outputIds.add(roundedAmount.getOutputReceiptItemId())) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            roundedTotal = roundedTotal.add(roundedAmount.getRoundedAmount());
        }
        List<RoundedOutputAmount> ordered = new ArrayList<>(roundedAmounts);
        ordered.sort(Comparator.comparing(RoundedOutputAmount::getOutputReceiptItemId));
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (RoundedOutputAmount roundedAmount : ordered) {
            result.put(roundedAmount.getOutputReceiptItemId(), BigDecimal.ZERO.setScale(MONEY_SCALE));
        }
        BigDecimal adjustment = money(targetAmount.subtract(roundedTotal));
        if (!isMoney(adjustment)) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        if (adjustment.signum() >= 0) {
            Long tailOutputId = ordered.get(ordered.size() - 1).getOutputReceiptItemId();
            result.put(tailOutputId, adjustment);
            return result;
        }
        BigDecimal remainingReduction = adjustment.negate();
        for (int i = ordered.size() - 1; i >= 0 && remainingReduction.signum() > 0; i--) {
            RoundedOutputAmount output = ordered.get(i);
            BigDecimal reduction = output.getRoundedAmount().min(remainingReduction);
            result.put(output.getOutputReceiptItemId(), reduction.negate());
            remainingReduction = remainingReduction.subtract(reduction);
        }
        if (remainingReduction.signum() != 0) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        return result;
    }

    private static boolean sameMoneyByKey(Map<Long, BigDecimal> expected, Map<Long, BigDecimal> actual) {
        if (!expected.keySet().equals(actual.keySet())) {
            return false;
        }
        for (Map.Entry<Long, BigDecimal> entry : expected.entrySet()) {
            BigDecimal actualValue = actual.get(entry.getKey());
            if (!isMoney(actualValue) || entry.getValue().compareTo(actualValue) != 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<ReversalAllocation> buildReversalAllocations(List<FrozenOutflowAllocation> frozenAllocations) {
        if (frozenAllocations == null) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        List<FrozenOutflowAllocation> ordered = new ArrayList<>(frozenAllocations);
        List<ReversalAllocation> result = new ArrayList<>(frozenAllocations.size());
        Set<Long> allocationIds = new HashSet<>();
        for (FrozenOutflowAllocation frozen : ordered) {
            validateFrozenAllocation(frozen, allocationIds);
        }
        ordered.sort(Comparator.comparing(FrozenOutflowAllocation::getId).reversed());
        for (FrozenOutflowAllocation frozen : ordered) {
            result.add(new ReversalAllocation(frozen.getId(), frozen.getSourceIssueItemId(),
                    frozen.getSourceStockLedgerId(), frozen.getQuantity(), frozen.getUnitCost(), frozen.getAmount()));
        }
        return result;
    }

    private static Map<Long, ConsumptionAllocation> indexConsumptions(List<ConsumptionAllocation> consumptions) {
        Map<Long, ConsumptionAllocation> result = new HashMap<>();
        Map<Long, ConsumptionSourceTotals> totalsBySource = new HashMap<>();
        for (ConsumptionAllocation consumption : consumptions) {
            if (consumption == null || consumption.getId() == null
                    || consumption.getConsumptionAllocationId() == null
                    || !isPositiveQuantity(consumption.getQuantity()) || !isNonNegativeMoney(consumption.getUnitCost())
                    || !isNonNegativeMoney(consumption.getAmount())
                    || !isPositiveQuantity(consumption.getSourceQuantity())
                    || !isNonNegativeMoney(consumption.getSourceAmount())
                    || !isWithinCumulativeRoundingDelta(consumption.getSourceQuantity(),
                    consumption.getUnitCost(), consumption.getSourceAmount())
                    || result.put(consumption.getId(), consumption) != null) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            ConsumptionSourceTotals totals = totalsBySource.computeIfAbsent(
                    consumption.getConsumptionAllocationId(), ignored -> new ConsumptionSourceTotals(
                            consumption.getUnitCost(), consumption.getSourceQuantity(),
                            consumption.getSourceAmount()));
            if (totals.unitCost.compareTo(consumption.getUnitCost()) != 0
                    || totals.sourceQuantity.compareTo(consumption.getSourceQuantity()) != 0
                    || totals.sourceAmount.compareTo(consumption.getSourceAmount()) != 0) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            totals.segmentQuantity = totals.segmentQuantity.add(consumption.getQuantity());
            totals.segmentAmount = totals.segmentAmount.add(consumption.getAmount());
        }
        for (ConsumptionSourceTotals totals : totalsBySource.values()) {
            if (totals.segmentQuantity.compareTo(totals.sourceQuantity) != 0
                    || money(totals.segmentAmount).compareTo(totals.sourceAmount) != 0) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        return result;
    }

    private static void validateIssueLot(IssueLot candidate, Set<Long> issueItemIds) {
        if (candidate == null || candidate.getIssueItemId() == null || candidate.getSourceStockLedgerId() == null
                || candidate.getConfirmedAt() == null || !isPositiveQuantity(candidate.getIssuedQuantity())
                || !isNonNegativeQuantity(candidate.getAllocatedQuantity())
                || candidate.getAllocatedQuantity().compareTo(candidate.getIssuedQuantity()) > 0
                || !isNonNegativeMoney(candidate.getAllocatedAmount())
                || !isNonNegativeMoney(candidate.getUnitCost())
                || money(candidate.getAllocatedQuantity().multiply(candidate.getUnitCost()))
                .compareTo(candidate.getAllocatedAmount()) != 0
                || candidate.getAllocatedAmount().compareTo(
                        money(candidate.getIssuedQuantity().multiply(candidate.getUnitCost()))) > 0
                || !issueItemIds.add(candidate.getIssueItemId())) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
    }

    private static void validateServiceFacts(ServiceLineFacts released, CumulativeServiceFacts cumulative,
                                             BigDecimal receiptQuantity) {
        if (released == null || !isPositiveQuantity(released.getReleasedQuantity())
                || !isNonNegativeMoney(released.getGrossAmount()) || released.getTaxRate() == null
                || released.getTaxRate().signum() < 0 || released.getTaxRate().compareTo(ONE_HUNDRED) > 0
                || cumulative == null || !isNonNegativeQuantity(cumulative.getReceiptQuantity())
                || !isNonNegativeMoney(cumulative.getGrossAmount())
                || !isNonNegativeMoney(cumulative.getNetAmount())
                || !isNonNegativeMoney(cumulative.getTaxAmount())) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        requirePositive(receiptQuantity);
    }

    private static void validateCumulativeAmounts(ServiceLineFacts released, CumulativeServiceFacts cumulative,
                                                  BigDecimal releasedNet) {
        BigDecimal expectedGross = cumulativeAmount(released.getGrossAmount(), cumulative.getReceiptQuantity(),
                released.getReleasedQuantity());
        BigDecimal expectedNet = cumulativeAmount(releasedNet, cumulative.getReceiptQuantity(),
                released.getReleasedQuantity());
        BigDecimal expectedTax = expectedGross.subtract(expectedNet);
        if (cumulative.getReceiptQuantity().compareTo(released.getReleasedQuantity()) > 0
                || cumulative.getGrossAmount().compareTo(expectedGross) != 0
                || cumulative.getNetAmount().compareTo(expectedNet) != 0
                || cumulative.getTaxAmount().compareTo(expectedTax) != 0) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
    }

    private static void validateOutput(OutputDeclaration output, Set<Long> outputIds) {
        if (output == null || output.getOutputReceiptItemId() == null
                || !isPositiveQuantity(output.getOutputQuantity()) || output.getConsumptionAllocationIds() == null
                || output.getConsumptionAllocationIds().isEmpty()
                || !outputIds.add(output.getOutputReceiptItemId())) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
    }

    private static void validateServiceAmounts(ServiceAmounts amounts) {
        if (amounts == null || !isNonNegativeMoney(amounts.getGrossAmount())
                || !isNonNegativeMoney(amounts.getNetAmount())
                || !isMoney(amounts.getTaxAmount())
                || amounts.getGrossAmount().compareTo(amounts.getNetAmount().add(amounts.getTaxAmount())) != 0) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
    }

    private static void validateOutputCostAllocation(OutputCostAllocation allocation, Set<Long> outputIds) {
        if (allocation == null || allocation.getOutputReceiptItemId() == null
                || !outputIds.add(allocation.getOutputReceiptItemId())
                || allocation.getConsumptions() == null || allocation.getConsumptions().isEmpty()
                || !isPositiveQuantity(allocation.getAllocatedInputQuantity())
                || !isNonNegativeMoney(allocation.getAllocatedInputCost())
                || !isPositiveQuantity(allocation.getOutputQuantity())
                || !isNonNegativeMoney(allocation.getOutputUnitCost())) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        validateServiceAmounts(new ServiceAmounts(allocation.getServiceGrossAmount(),
                allocation.getServiceNetAmount(), allocation.getServiceTaxAmount()));
    }

    private static void validatePersistenceConsumption(Long outputReceiptItemId,
                                                       ConsumptionAllocation consumption,
                                                       Set<Long> segmentIds,
                                                       Set<String> persistenceKeys) {
        if (consumption == null || consumption.getId() == null
                || consumption.getConsumptionAllocationId() == null
                || !segmentIds.add(consumption.getId())
                || !persistenceKeys.add(outputReceiptItemId + ":" + consumption.getConsumptionAllocationId())
                || !isPositiveQuantity(consumption.getQuantity())
                || !isNonNegativeMoney(consumption.getAmount())
                || !isNonNegativeMoney(consumption.getUnitCost())) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
    }

    private static final class ConsumptionSourceTotals {

        private final BigDecimal unitCost;
        private final BigDecimal sourceQuantity;
        private final BigDecimal sourceAmount;
        private BigDecimal segmentQuantity = BigDecimal.ZERO;
        private BigDecimal segmentAmount = BigDecimal.ZERO;

        private ConsumptionSourceTotals(BigDecimal unitCost, BigDecimal sourceQuantity,
                                        BigDecimal sourceAmount) {
            this.unitCost = unitCost;
            this.sourceQuantity = sourceQuantity;
            this.sourceAmount = sourceAmount;
        }

    }

    private static void validateFrozenAllocation(FrozenOutflowAllocation frozen, Set<Long> allocationIds) {
        if (frozen == null || frozen.getId() == null || frozen.getSourceIssueItemId() == null
                || frozen.getSourceStockLedgerId() == null || !isPositiveQuantity(frozen.getQuantity())
                || !isNonNegativeMoney(frozen.getUnitCost()) || !isNonNegativeMoney(frozen.getAmount())
                || !isWithinCumulativeRoundingDelta(frozen.getQuantity(), frozen.getUnitCost(), frozen.getAmount())
                || !allocationIds.add(frozen.getId())) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
    }

    private static BigDecimal cumulativeAmount(BigDecimal totalAmount, BigDecimal cumulativeQuantity,
                                               BigDecimal releasedQuantity) {
        if (cumulativeQuantity.compareTo(releasedQuantity) == 0) {
            return money(totalAmount);
        }
        return money(totalAmount.multiply(cumulativeQuantity)
                .divide(releasedQuantity, 10, RoundingMode.HALF_UP));
    }

    private static boolean isWithinCumulativeRoundingDelta(BigDecimal quantity, BigDecimal unitCost,
                                                           BigDecimal amount) {
        return money(quantity.multiply(unitCost)).subtract(amount).abs()
                .compareTo(MAX_CUMULATIVE_ROUNDING_DELTA) <= 0;
    }

    private static void requirePositive(BigDecimal value) {
        if (!isPositiveQuantity(value)) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
    }

    private static boolean isPositiveQuantity(BigDecimal value) {
        return isDecimal(value, QUANTITY_SCALE) && value.signum() > 0;
    }

    private static boolean isNonNegativeQuantity(BigDecimal value) {
        return isDecimal(value, QUANTITY_SCALE) && value.signum() >= 0;
    }

    private static boolean isMoney(BigDecimal value) {
        return isDecimal(value, MONEY_SCALE);
    }

    private static boolean isNonNegativeMoney(BigDecimal value) {
        return isMoney(value) && value.signum() >= 0;
    }

    private static boolean isDecimal(BigDecimal value, int scale) {
        if (value == null) {
            return false;
        }
        try {
            return value.setScale(scale, RoundingMode.UNNECESSARY).precision() <= DECIMAL_PRECISION;
        } catch (ArithmeticException ex) {
            return false;
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zeroMoney() {
        return BigDecimal.ZERO.setScale(MONEY_SCALE);
    }

}
