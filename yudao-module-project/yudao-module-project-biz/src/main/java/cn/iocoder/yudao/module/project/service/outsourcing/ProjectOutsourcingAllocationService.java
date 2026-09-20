package cn.iocoder.yudao.module.project.service.outsourcing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 外协收货的确定性分配计算。
 */
public interface ProjectOutsourcingAllocationService {

    List<VirtualOutflowAllocation> allocateVirtualOutflow(BigDecimal requestedQuantity, List<IssueLot> candidates);

    ServiceAmounts calculateServiceAmounts(ServiceLineFacts released, CumulativeServiceFacts cumulative,
                                            BigDecimal receiptQuantity);

    List<OutputCostAllocation> allocateOutputCosts(List<ConsumptionAllocation> consumptions,
                                                   List<OutputDeclaration> outputs,
                                                   Map<Long, ServiceAmounts> serviceAmountsByOutput);

    List<OutputCostPersistenceRow> buildOutputCostPersistenceRows(List<OutputCostAllocation> allocations,
                                                                  Map<Long, BigDecimal> roundingByOutput);

    Map<Long, BigDecimal> allocateRoundingAdjustment(BigDecimal targetAmount,
                                                     List<RoundedOutputAmount> roundedAmounts);

    List<ReversalAllocation> buildReversalAllocations(List<FrozenOutflowAllocation> frozenAllocations);

    final class IssueLot {

        private final Long issueItemId;
        private final Long sourceStockLedgerId;
        private final LocalDateTime confirmedAt;
        private final BigDecimal issuedQuantity;
        private final BigDecimal allocatedQuantity;
        private final BigDecimal allocatedAmount;
        private final BigDecimal unitCost;

        public IssueLot(Long issueItemId, Long sourceStockLedgerId, LocalDateTime confirmedAt,
                        BigDecimal issuedQuantity, BigDecimal allocatedQuantity, BigDecimal unitCost) {
            this(issueItemId, sourceStockLedgerId, confirmedAt, issuedQuantity, allocatedQuantity,
                    allocatedQuantity.multiply(unitCost).setScale(2, RoundingMode.HALF_UP), unitCost);
        }

        public IssueLot(Long issueItemId, Long sourceStockLedgerId, LocalDateTime confirmedAt,
                        BigDecimal issuedQuantity, BigDecimal allocatedQuantity,
                        BigDecimal allocatedAmount, BigDecimal unitCost) {
            this.issueItemId = issueItemId;
            this.sourceStockLedgerId = sourceStockLedgerId;
            this.confirmedAt = confirmedAt;
            this.issuedQuantity = issuedQuantity;
            this.allocatedQuantity = allocatedQuantity;
            this.allocatedAmount = allocatedAmount;
            this.unitCost = unitCost;
        }

        public Long getIssueItemId() {
            return issueItemId;
        }

        public Long getSourceStockLedgerId() {
            return sourceStockLedgerId;
        }

        public LocalDateTime getConfirmedAt() {
            return confirmedAt;
        }

        public BigDecimal getIssuedQuantity() {
            return issuedQuantity;
        }

        public BigDecimal getAllocatedQuantity() {
            return allocatedQuantity;
        }

        public BigDecimal getAllocatedAmount() {
            return allocatedAmount;
        }

        public BigDecimal getUnitCost() {
            return unitCost;
        }

    }

    final class VirtualOutflowAllocation {

        private final Long sourceIssueItemId;
        private final Long sourceStockLedgerId;
        private final BigDecimal quantity;
        private final BigDecimal unitCost;
        private final BigDecimal amount;

        public VirtualOutflowAllocation(Long sourceIssueItemId, Long sourceStockLedgerId, BigDecimal quantity,
                                        BigDecimal unitCost, BigDecimal amount) {
            this.sourceIssueItemId = sourceIssueItemId;
            this.sourceStockLedgerId = sourceStockLedgerId;
            this.quantity = quantity;
            this.unitCost = unitCost;
            this.amount = amount;
        }

        public Long getSourceIssueItemId() {
            return sourceIssueItemId;
        }

        public Long getSourceStockLedgerId() {
            return sourceStockLedgerId;
        }

        public BigDecimal getQuantity() {
            return quantity;
        }

        public BigDecimal getUnitCost() {
            return unitCost;
        }

        public BigDecimal getAmount() {
            return amount;
        }

    }

    final class ServiceLineFacts {

        private final BigDecimal releasedQuantity;
        private final BigDecimal grossAmount;
        private final BigDecimal taxRate;

        public ServiceLineFacts(BigDecimal releasedQuantity, BigDecimal grossAmount, BigDecimal taxRate) {
            this.releasedQuantity = releasedQuantity;
            this.grossAmount = grossAmount;
            this.taxRate = taxRate;
        }

        public BigDecimal getReleasedQuantity() {
            return releasedQuantity;
        }

        public BigDecimal getGrossAmount() {
            return grossAmount;
        }

        public BigDecimal getTaxRate() {
            return taxRate;
        }

    }

    final class CumulativeServiceFacts {

        private final BigDecimal receiptQuantity;
        private final BigDecimal grossAmount;
        private final BigDecimal netAmount;
        private final BigDecimal taxAmount;

        public CumulativeServiceFacts(BigDecimal receiptQuantity, BigDecimal grossAmount, BigDecimal netAmount,
                                      BigDecimal taxAmount) {
            this.receiptQuantity = receiptQuantity;
            this.grossAmount = grossAmount;
            this.netAmount = netAmount;
            this.taxAmount = taxAmount;
        }

        public BigDecimal getReceiptQuantity() {
            return receiptQuantity;
        }

        public BigDecimal getGrossAmount() {
            return grossAmount;
        }

        public BigDecimal getNetAmount() {
            return netAmount;
        }

        public BigDecimal getTaxAmount() {
            return taxAmount;
        }

    }

    final class ServiceAmounts {

        private final BigDecimal grossAmount;
        private final BigDecimal netAmount;
        private final BigDecimal taxAmount;

        public ServiceAmounts(BigDecimal grossAmount, BigDecimal netAmount, BigDecimal taxAmount) {
            this.grossAmount = grossAmount;
            this.netAmount = netAmount;
            this.taxAmount = taxAmount;
        }

        public BigDecimal getGrossAmount() {
            return grossAmount;
        }

        public BigDecimal getNetAmount() {
            return netAmount;
        }

        public BigDecimal getTaxAmount() {
            return taxAmount;
        }

    }

    final class ConsumptionAllocation {

        private final Long id;
        private final Long consumptionAllocationId;
        private final BigDecimal quantity;
        private final BigDecimal unitCost;
        private final BigDecimal amount;
        private final BigDecimal sourceQuantity;
        private final BigDecimal sourceAmount;

        public ConsumptionAllocation(Long id, BigDecimal quantity, BigDecimal unitCost, BigDecimal amount) {
            this(id, id, quantity, unitCost, amount, quantity, amount);
        }

        public ConsumptionAllocation(Long id, Long consumptionAllocationId,
                                     BigDecimal quantity, BigDecimal unitCost, BigDecimal amount,
                                     BigDecimal sourceQuantity, BigDecimal sourceAmount) {
            this.id = id;
            this.consumptionAllocationId = consumptionAllocationId;
            this.quantity = quantity;
            this.unitCost = unitCost;
            this.amount = amount;
            this.sourceQuantity = sourceQuantity;
            this.sourceAmount = sourceAmount;
        }

        public Long getId() {
            return id;
        }

        public BigDecimal getQuantity() {
            return quantity;
        }

        public Long getConsumptionAllocationId() {
            return consumptionAllocationId;
        }

        public BigDecimal getUnitCost() {
            return unitCost;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public BigDecimal getSourceQuantity() {
            return sourceQuantity;
        }

        public BigDecimal getSourceAmount() {
            return sourceAmount;
        }

    }

    final class OutputDeclaration {

        private final Long outputReceiptItemId;
        private final BigDecimal outputQuantity;
        private final List<Long> consumptionAllocationIds;

        public OutputDeclaration(Long outputReceiptItemId, BigDecimal outputQuantity,
                                 List<Long> consumptionAllocationIds) {
            this.outputReceiptItemId = outputReceiptItemId;
            this.outputQuantity = outputQuantity;
            this.consumptionAllocationIds = consumptionAllocationIds == null ? null
                    : Collections.unmodifiableList(new ArrayList<>(consumptionAllocationIds));
        }

        public Long getOutputReceiptItemId() {
            return outputReceiptItemId;
        }

        public BigDecimal getOutputQuantity() {
            return outputQuantity;
        }

        public List<Long> getConsumptionAllocationIds() {
            return consumptionAllocationIds;
        }

    }

    final class OutputCostAllocation {

        private final Long outputReceiptItemId;
        private final List<Long> consumptionAllocationIds;
        private final List<ConsumptionAllocation> consumptions;
        private final BigDecimal allocatedInputQuantity;
        private final BigDecimal allocatedInputCost;
        private final BigDecimal outputQuantity;
        private final BigDecimal serviceGrossAmount;
        private final BigDecimal serviceNetAmount;
        private final BigDecimal serviceTaxAmount;
        private final BigDecimal outputUnitCost;

        public OutputCostAllocation(Long outputReceiptItemId, List<ConsumptionAllocation> consumptions,
                                    BigDecimal allocatedInputQuantity, BigDecimal allocatedInputCost,
                                    BigDecimal outputQuantity, BigDecimal serviceGrossAmount,
                                    BigDecimal serviceNetAmount, BigDecimal serviceTaxAmount,
                                    BigDecimal outputUnitCost) {
            this.outputReceiptItemId = outputReceiptItemId;
            this.consumptions = Collections.unmodifiableList(new ArrayList<>(consumptions));
            List<Long> consumptionIds = new ArrayList<>(consumptions.size());
            for (ConsumptionAllocation consumption : consumptions) {
                consumptionIds.add(consumption.getId());
            }
            this.consumptionAllocationIds = Collections.unmodifiableList(consumptionIds);
            this.allocatedInputQuantity = allocatedInputQuantity;
            this.allocatedInputCost = allocatedInputCost;
            this.outputQuantity = outputQuantity;
            this.serviceGrossAmount = serviceGrossAmount;
            this.serviceNetAmount = serviceNetAmount;
            this.serviceTaxAmount = serviceTaxAmount;
            this.outputUnitCost = outputUnitCost;
        }

        public Long getOutputReceiptItemId() {
            return outputReceiptItemId;
        }

        public List<Long> getConsumptionAllocationIds() {
            return consumptionAllocationIds;
        }

        public List<ConsumptionAllocation> getConsumptions() {
            return consumptions;
        }

        public BigDecimal getAllocatedInputQuantity() {
            return allocatedInputQuantity;
        }

        public BigDecimal getAllocatedInputCost() {
            return allocatedInputCost;
        }

        public BigDecimal getOutputQuantity() {
            return outputQuantity;
        }

        public BigDecimal getServiceGrossAmount() {
            return serviceGrossAmount;
        }

        public BigDecimal getServiceNetAmount() {
            return serviceNetAmount;
        }

        public BigDecimal getServiceTaxAmount() {
            return serviceTaxAmount;
        }

        public BigDecimal getOutputUnitCost() {
            return outputUnitCost;
        }

    }

    final class OutputCostPersistenceRow {

        private final Long outputReceiptItemId;
        private final Long consumptionAllocationId;
        private final BigDecimal allocatedInputQuantity;
        private final BigDecimal allocatedInputCost;
        private final BigDecimal outputQuantity;
        private final BigDecimal serviceGrossAmount;
        private final BigDecimal serviceNetAmount;
        private final BigDecimal serviceTaxAmount;
        private final BigDecimal outputUnitCost;
        private final BigDecimal roundingRemainder;

        public OutputCostPersistenceRow(Long outputReceiptItemId, Long consumptionAllocationId,
                                        BigDecimal allocatedInputQuantity, BigDecimal allocatedInputCost,
                                        BigDecimal outputQuantity, BigDecimal serviceGrossAmount,
                                        BigDecimal serviceNetAmount, BigDecimal serviceTaxAmount,
                                        BigDecimal outputUnitCost, BigDecimal roundingRemainder) {
            this.outputReceiptItemId = outputReceiptItemId;
            this.consumptionAllocationId = consumptionAllocationId;
            this.allocatedInputQuantity = allocatedInputQuantity;
            this.allocatedInputCost = allocatedInputCost;
            this.outputQuantity = outputQuantity;
            this.serviceGrossAmount = serviceGrossAmount;
            this.serviceNetAmount = serviceNetAmount;
            this.serviceTaxAmount = serviceTaxAmount;
            this.outputUnitCost = outputUnitCost;
            this.roundingRemainder = roundingRemainder;
        }

        public Long getOutputReceiptItemId() {
            return outputReceiptItemId;
        }

        public Long getConsumptionAllocationId() {
            return consumptionAllocationId;
        }

        public BigDecimal getAllocatedInputQuantity() {
            return allocatedInputQuantity;
        }

        public BigDecimal getAllocatedInputCost() {
            return allocatedInputCost;
        }

        public BigDecimal getOutputQuantity() {
            return outputQuantity;
        }

        public BigDecimal getServiceGrossAmount() {
            return serviceGrossAmount;
        }

        public BigDecimal getServiceNetAmount() {
            return serviceNetAmount;
        }

        public BigDecimal getServiceTaxAmount() {
            return serviceTaxAmount;
        }

        public BigDecimal getOutputUnitCost() {
            return outputUnitCost;
        }

        public BigDecimal getRoundingRemainder() {
            return roundingRemainder;
        }

    }

    final class RoundedOutputAmount {

        private final Long outputReceiptItemId;
        private final BigDecimal roundedAmount;

        public RoundedOutputAmount(Long outputReceiptItemId, BigDecimal roundedAmount) {
            this.outputReceiptItemId = outputReceiptItemId;
            this.roundedAmount = roundedAmount;
        }

        public Long getOutputReceiptItemId() {
            return outputReceiptItemId;
        }

        public BigDecimal getRoundedAmount() {
            return roundedAmount;
        }

    }

    final class FrozenOutflowAllocation {

        private final Long id;
        private final Long sourceIssueItemId;
        private final Long sourceStockLedgerId;
        private final BigDecimal quantity;
        private final BigDecimal unitCost;
        private final BigDecimal amount;

        public FrozenOutflowAllocation(Long id, Long sourceIssueItemId, Long sourceStockLedgerId,
                                       BigDecimal quantity, BigDecimal unitCost, BigDecimal amount) {
            this.id = id;
            this.sourceIssueItemId = sourceIssueItemId;
            this.sourceStockLedgerId = sourceStockLedgerId;
            this.quantity = quantity;
            this.unitCost = unitCost;
            this.amount = amount;
        }

        public Long getId() {
            return id;
        }

        public Long getSourceIssueItemId() {
            return sourceIssueItemId;
        }

        public Long getSourceStockLedgerId() {
            return sourceStockLedgerId;
        }

        public BigDecimal getQuantity() {
            return quantity;
        }

        public BigDecimal getUnitCost() {
            return unitCost;
        }

        public BigDecimal getAmount() {
            return amount;
        }

    }

    final class ReversalAllocation {

        private final Long sourceAllocationId;
        private final Long sourceIssueItemId;
        private final Long sourceStockLedgerId;
        private final BigDecimal quantity;
        private final BigDecimal unitCost;
        private final BigDecimal amount;

        public ReversalAllocation(Long sourceAllocationId, Long sourceIssueItemId, Long sourceStockLedgerId,
                                  BigDecimal quantity, BigDecimal unitCost, BigDecimal amount) {
            this.sourceAllocationId = sourceAllocationId;
            this.sourceIssueItemId = sourceIssueItemId;
            this.sourceStockLedgerId = sourceStockLedgerId;
            this.quantity = quantity;
            this.unitCost = unitCost;
            this.amount = amount;
        }

        public Long getSourceAllocationId() {
            return sourceAllocationId;
        }

        public Long getSourceIssueItemId() {
            return sourceIssueItemId;
        }

        public Long getSourceStockLedgerId() {
            return sourceStockLedgerId;
        }

        public BigDecimal getQuantity() {
            return quantity;
        }

        public BigDecimal getUnitCost() {
            return unitCost;
        }

        public BigDecimal getAmount() {
            return amount;
        }

    }

}
