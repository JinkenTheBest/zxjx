package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptPostingPlanner.OutputCostSegment;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_NOT_BALANCED;

/**
 * Deterministic mapping segmentation and output-cost calculation for outsourcing receipts.
 */
@Component
public class ProjectOutsourcingReceiptCostPolicy {

    private final ProjectOutsourcingAllocationService allocationService;

    public ProjectOutsourcingReceiptCostPolicy(ProjectOutsourcingAllocationService allocationService) {
        this.allocationService = allocationService;
    }

    public List<OutputCostSegment> bindExplicitMappings(Long receiptId,
            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings,
            Map<Long, ProjectOutsourcingReceiptItemDO> receiptItemById,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations) {
        Map<Long, BigDecimal> mappedQuantityBySource = new LinkedHashMap<>();
        Map<Long, List<ProjectOutsourcingReceiptConsumptionMappingDO>> mappingsBySource = new LinkedHashMap<>();
        Set<String> mappingKeys = new LinkedHashSet<>();
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : mappings) {
            ProjectOutsourcingReceiptItemDO output = mapping == null ? null
                    : receiptItemById.get(mapping.getOutputReceiptItemId());
            if (mapping == null || !Objects.equals(receiptId, mapping.getReceiptId())
                    || output == null || !"PROCESSED_OUTPUT".equals(output.getItemType())
                    || mapping.getSourceIssueItemId() == null || mapping.getSortNo() == null
                    || mapping.getQuantity() == null || mapping.getQuantity().signum() <= 0
                    || !mappingKeys.add(mapping.getOutputReceiptItemId() + ":" + mapping.getSourceIssueItemId())) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            mappedQuantityBySource.merge(mapping.getSourceIssueItemId(), mapping.getQuantity(), BigDecimal::add);
            mappingsBySource.computeIfAbsent(mapping.getSourceIssueItemId(), ignored -> new ArrayList<>())
                    .add(mapping);
        }
        Map<Long, BigDecimal> allocatedInputBySource = new LinkedHashMap<>();
        Map<Long, List<Integer>> allocationIndexesBySource = new LinkedHashMap<>();
        for (int i = 0; i < allocations.size(); i++) {
            ProjectOutsourcingVirtualOutflowAllocationDO allocation = allocations.get(i);
            ProjectOutsourcingReceiptItemDO item = allocation == null ? null
                    : receiptItemById.get(allocation.getOutflowItemId());
            if (item == null) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            if ("INPUT_CONSUMPTION".equals(item.getItemType())) {
                allocatedInputBySource.merge(allocation.getSourceIssueItemId(),
                        allocation.getQuantity(), BigDecimal::add);
                allocationIndexesBySource.computeIfAbsent(
                        allocation.getSourceIssueItemId(), ignored -> new ArrayList<>()).add(i);
            }
        }
        if (!allocatedInputBySource.keySet().equals(mappedQuantityBySource.keySet())) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        for (Map.Entry<Long, BigDecimal> allocated : allocatedInputBySource.entrySet()) {
            if (allocated.getValue().compareTo(mappedQuantityBySource.get(allocated.getKey())) != 0) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        List<OutputCostSegment> result = new ArrayList<>();
        for (Map.Entry<Long, List<ProjectOutsourcingReceiptConsumptionMappingDO>> entry
                : mappingsBySource.entrySet()) {
            List<ProjectOutsourcingReceiptConsumptionMappingDO> sourceMappings = entry.getValue();
            sourceMappings.sort(Comparator
                    .comparing(ProjectOutsourcingReceiptConsumptionMappingDO::getOutputReceiptItemId)
                    .thenComparing(ProjectOutsourcingReceiptConsumptionMappingDO::getSortNo));
            List<Integer> sourceAllocationIndexes = allocationIndexesBySource.get(entry.getKey());
            int allocationPosition = 0;
            BigDecimal allocationRemaining = null;
            BigDecimal allocationAssignedQuantity = zeroQuantity();
            BigDecimal allocationAssignedAmount = zeroMoney();
            for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : sourceMappings) {
                BigDecimal mappingRemaining = mapping.getQuantity();
                while (mappingRemaining.signum() > 0) {
                    if (sourceAllocationIndexes == null || allocationPosition >= sourceAllocationIndexes.size()) {
                        throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
                    }
                    int allocationIndex = sourceAllocationIndexes.get(allocationPosition);
                    ProjectOutsourcingVirtualOutflowAllocationDO allocation = allocations.get(allocationIndex);
                    if (allocationRemaining == null) {
                        allocationRemaining = allocation.getQuantity();
                        allocationAssignedQuantity = zeroQuantity();
                        allocationAssignedAmount = zeroMoney();
                    }
                    BigDecimal segmentQuantity = mappingRemaining.min(allocationRemaining);
                    boolean closesAllocation = segmentQuantity.compareTo(allocationRemaining) == 0;
                    BigDecimal targetAssignedQuantity = allocationAssignedQuantity.add(segmentQuantity);
                    BigDecimal targetAssignedAmount = closesAllocation ? allocation.getAmount()
                            : allocation.getAmount().multiply(targetAssignedQuantity)
                                    .divide(allocation.getQuantity(), 10, RoundingMode.HALF_UP)
                                    .setScale(2, RoundingMode.HALF_UP);
                    BigDecimal segmentAmount = targetAssignedAmount.subtract(allocationAssignedAmount);
                    if (segmentAmount.signum() < 0) {
                        throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
                    }
                    result.add(new OutputCostSegment(allocationIndex,
                            mapping.getOutputReceiptItemId(), segmentQuantity, segmentAmount));
                    mappingRemaining = mappingRemaining.subtract(segmentQuantity);
                    allocationRemaining = allocationRemaining.subtract(segmentQuantity);
                    allocationAssignedQuantity = targetAssignedQuantity;
                    allocationAssignedAmount = allocationAssignedAmount.add(segmentAmount);
                    if (closesAllocation) {
                        if (allocationAssignedAmount.compareTo(allocation.getAmount()) != 0) {
                            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
                        }
                        allocationPosition++;
                        allocationRemaining = null;
                    }
                }
            }
            if (allocationRemaining != null || allocationPosition != sourceAllocationIndexes.size()) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        return result;
    }

    public CostPlan calculateCosts(List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations,
            List<OutputCostSegment> outputCostSegments, Map<Long, BigDecimal> outputQuantityById,
            Map<Long, ProjectOutsourcingAllocationService.ServiceAmounts> serviceAmounts,
            boolean persistedIds) {
        if (outputQuantityById.isEmpty()) {
            return new CostPlan(Collections.emptyList(), Collections.emptyMap(), Collections.emptyList());
        }
        Map<Long, List<ProjectOutsourcingAllocationService.ConsumptionAllocation>> byOutput =
                new LinkedHashMap<>();
        for (int i = 0; i < outputCostSegments.size(); i++) {
            OutputCostSegment segment = outputCostSegments.get(i);
            if (segment == null || segment.getAllocationIndex() < 0
                    || segment.getAllocationIndex() >= allocations.size()) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            ProjectOutsourcingVirtualOutflowAllocationDO value = allocations.get(segment.getAllocationIndex());
            Long sourceId = persistedIds ? value.getId() : Long.valueOf(segment.getAllocationIndex() + 1L);
            if (sourceId == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            Long segmentId = Long.valueOf(i + 1L);
            byOutput.computeIfAbsent(segment.getOutputReceiptItemId(), ignored -> new ArrayList<>())
                    .add(new ProjectOutsourcingAllocationService.ConsumptionAllocation(
                            segmentId, sourceId, segment.getQuantity(), value.getUnitCost(), segment.getAmount(),
                            value.getQuantity(), value.getAmount()));
        }
        List<ProjectOutsourcingAllocationService.ConsumptionAllocation> allConsumptions = new ArrayList<>();
        List<ProjectOutsourcingAllocationService.OutputDeclaration> outputs = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> output : outputQuantityById.entrySet()) {
            List<ProjectOutsourcingAllocationService.ConsumptionAllocation> values = byOutput.get(output.getKey());
            if (values == null || values.isEmpty()) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            allConsumptions.addAll(values);
            List<Long> ids = new ArrayList<>();
            for (ProjectOutsourcingAllocationService.ConsumptionAllocation value : values) {
                ids.add(value.getId());
            }
            outputs.add(new ProjectOutsourcingAllocationService.OutputDeclaration(
                    output.getKey(), output.getValue(), ids));
        }
        List<ProjectOutsourcingAllocationService.OutputCostAllocation> outputCosts =
                allocationService.allocateOutputCosts(allConsumptions, outputs, serviceAmounts);
        BigDecimal targetAmount = BigDecimal.ZERO;
        List<ProjectOutsourcingAllocationService.RoundedOutputAmount> roundedOutputs = new ArrayList<>();
        for (ProjectOutsourcingAllocationService.OutputCostAllocation cost : outputCosts) {
            targetAmount = targetAmount.add(cost.getAllocatedInputCost()).add(cost.getServiceNetAmount());
            roundedOutputs.add(new ProjectOutsourcingAllocationService.RoundedOutputAmount(
                    cost.getOutputReceiptItemId(), cost.getOutputQuantity().multiply(cost.getOutputUnitCost())
                    .setScale(2, RoundingMode.HALF_UP)));
        }
        Map<Long, BigDecimal> rounding = allocationService.allocateRoundingAdjustment(
                targetAmount.setScale(2, RoundingMode.HALF_UP), roundedOutputs);
        List<ProjectOutsourcingAllocationService.OutputCostPersistenceRow> rows = persistedIds
                ? allocationService.buildOutputCostPersistenceRows(outputCosts, rounding)
                : Collections.emptyList();
        return new CostPlan(outputCosts, rounding, rows);
    }

    private static BigDecimal zeroQuantity() {
        return BigDecimal.ZERO.setScale(4);
    }

    private static BigDecimal zeroMoney() {
        return BigDecimal.ZERO.setScale(2);
    }

    public static final class CostPlan {

        private final List<ProjectOutsourcingAllocationService.OutputCostAllocation> outputCosts;
        private final Map<Long, BigDecimal> rounding;
        private final List<ProjectOutsourcingAllocationService.OutputCostPersistenceRow> persistenceRows;

        private CostPlan(List<ProjectOutsourcingAllocationService.OutputCostAllocation> outputCosts,
                Map<Long, BigDecimal> rounding,
                List<ProjectOutsourcingAllocationService.OutputCostPersistenceRow> persistenceRows) {
            this.outputCosts = outputCosts;
            this.rounding = rounding;
            this.persistenceRows = persistenceRows;
        }

        public List<ProjectOutsourcingAllocationService.OutputCostAllocation> getOutputCosts() {
            return outputCosts;
        }

        public Map<Long, BigDecimal> getRounding() {
            return rounding;
        }

        public List<ProjectOutsourcingAllocationService.OutputCostPersistenceRow> getPersistenceRows() {
            return persistenceRows;
        }

    }

}
