package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ProjectOutsourcingReceiptSnapshotAssembler {

    public Map<String, Object> snapshot(ProjectOutsourcingReceiptDO receipt,
            List<ProjectOutsourcingReceiptItemDO> items,
            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations,
            List<ProjectOutsourcingOutputCostAllocationDO> outputCosts) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("receiptId", receipt.getId());
        value.put("receiptNo", receipt.getReceiptNo());
        value.put("orderId", receipt.getOrderId());
        value.put("projectId", receipt.getProjectId());
        value.put("status", receipt.getStatus());
        value.put("requestId", receipt.getRequestId());
        value.put("confirmedBy", receipt.getConfirmedBy());
        value.put("confirmedAt", receipt.getConfirmedAt());
        value.put("reverseRequestId", receipt.getReverseRequestId());
        value.put("reversedBy", receipt.getReversedBy());
        value.put("reversedAt", receipt.getReversedAt());
        value.put("reverseReason", receipt.getReverseReason());
        value.put("remark", receipt.getRemark());
        value.put("items", snapshotItems(items));
        value.put("mappings", snapshotMappings(mappings));
        value.put("allocations", snapshotAllocations(allocations));
        value.put("outputCosts", snapshotOutputCosts(outputCosts));
        return value;
    }

    public Map<String, Object> snapshotWithStatus(ProjectOutsourcingReceiptDO receipt, String status,
            List<ProjectOutsourcingReceiptItemDO> items,
            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations,
            List<ProjectOutsourcingOutputCostAllocationDO> outputCosts) {
        Map<String, Object> value = snapshot(receipt, items, mappings, allocations, outputCosts);
        value.put("status", status);
        return value;
    }

    private List<Map<String, Object>> snapshotItems(List<ProjectOutsourcingReceiptItemDO> items) {
        List<Map<String, Object>> values = new ArrayList<>();
        List<ProjectOutsourcingReceiptItemDO> ordered = new ArrayList<>(items);
        ordered.sort(Comparator.comparing(ProjectOutsourcingReceiptItemDO::getId,
                Comparator.nullsLast(Long::compareTo)));
        for (ProjectOutsourcingReceiptItemDO item : ordered) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("id", item.getId());
            value.put("orderItemId", item.getOrderItemId());
            value.put("itemType", item.getItemType());
            value.put("materialId", item.getMaterialId());
            value.put("materialCodeSnapshot", item.getMaterialCodeSnapshot());
            value.put("materialNameSnapshot", item.getMaterialNameSnapshot());
            value.put("specModelSnapshot", item.getSpecModelSnapshot());
            value.put("unitSnapshot", item.getUnitSnapshot());
            value.put("quantity", item.getQuantity());
            value.put("sourceWarehouseCode", item.getSourceWarehouseCode());
            value.put("sourceWarehouseName", item.getSourceWarehouseName());
            value.put("targetWarehouseCode", item.getTargetWarehouseCode());
            value.put("targetWarehouseName", item.getTargetWarehouseName());
            value.put("sourceStockLedgerId", item.getSourceStockLedgerId());
            value.put("targetStockLedgerId", item.getTargetStockLedgerId());
            values.add(value);
        }
        return values;
    }

    private List<Map<String, Object>> snapshotMappings(
            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings) {
        List<Map<String, Object>> values = new ArrayList<>();
        List<ProjectOutsourcingReceiptConsumptionMappingDO> ordered = new ArrayList<>(mappings);
        ordered.sort(Comparator
                .comparing(ProjectOutsourcingReceiptConsumptionMappingDO::getOutputReceiptItemId,
                        Comparator.nullsLast(Long::compareTo))
                .thenComparing(ProjectOutsourcingReceiptConsumptionMappingDO::getSortNo,
                        Comparator.nullsLast(Integer::compareTo))
                .thenComparing(ProjectOutsourcingReceiptConsumptionMappingDO::getId,
                        Comparator.nullsLast(Long::compareTo)));
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : ordered) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("id", mapping.getId());
            value.put("outputReceiptItemId", mapping.getOutputReceiptItemId());
            value.put("sortNo", mapping.getSortNo());
            value.put("sourceIssueItemId", mapping.getSourceIssueItemId());
            value.put("sourceOrderItemId", mapping.getSourceOrderItemId());
            value.put("quantity", mapping.getQuantity());
            values.add(value);
        }
        return values;
    }

    private List<Map<String, Object>> snapshotAllocations(
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations) {
        List<Map<String, Object>> values = new ArrayList<>();
        List<ProjectOutsourcingVirtualOutflowAllocationDO> ordered = new ArrayList<>(allocations);
        ordered.sort(Comparator.comparing(ProjectOutsourcingVirtualOutflowAllocationDO::getId,
                Comparator.nullsLast(Long::compareTo)));
        for (ProjectOutsourcingVirtualOutflowAllocationDO allocation : ordered) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("id", allocation.getId());
            value.put("outflowItemId", allocation.getOutflowItemId());
            value.put("sourceIssueItemId", allocation.getSourceIssueItemId());
            value.put("sourceStockLedgerId", allocation.getSourceStockLedgerId());
            value.put("quantity", allocation.getQuantity());
            value.put("unitCost", allocation.getUnitCost());
            value.put("amount", allocation.getAmount());
            values.add(value);
        }
        return values;
    }

    private List<Map<String, Object>> snapshotOutputCosts(
            List<ProjectOutsourcingOutputCostAllocationDO> outputCosts) {
        List<Map<String, Object>> values = new ArrayList<>();
        List<ProjectOutsourcingOutputCostAllocationDO> ordered = new ArrayList<>(outputCosts);
        ordered.sort(Comparator
                .comparing(ProjectOutsourcingOutputCostAllocationDO::getOutputReceiptItemId,
                        Comparator.nullsLast(Long::compareTo))
                .thenComparing(ProjectOutsourcingOutputCostAllocationDO::getConsumptionAllocationId,
                        Comparator.nullsLast(Long::compareTo))
                .thenComparing(ProjectOutsourcingOutputCostAllocationDO::getId,
                        Comparator.nullsLast(Long::compareTo)));
        for (ProjectOutsourcingOutputCostAllocationDO cost : ordered) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("id", cost.getId());
            value.put("outputReceiptItemId", cost.getOutputReceiptItemId());
            value.put("consumptionAllocationId", cost.getConsumptionAllocationId());
            value.put("allocatedInputQuantity", cost.getAllocatedInputQuantity());
            value.put("allocatedInputCost", cost.getAllocatedInputCost());
            value.put("outputQuantity", cost.getOutputQuantity());
            value.put("serviceGrossAmount", cost.getServiceGrossAmount());
            value.put("serviceNetAmount", cost.getServiceNetAmount());
            value.put("serviceTaxAmount", cost.getServiceTaxAmount());
            value.put("outputUnitCost", cost.getOutputUnitCost());
            value.put("roundingRemainder", cost.getRoundingRemainder());
            values.add(value);
        }
        return values;
    }

}
