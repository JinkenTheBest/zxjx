package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ProjectOutsourcingIssueSnapshotAssembler {

    public Map<String, Object> snapshot(ProjectOutsourcingIssueDO issue,
                                        List<ProjectOutsourcingIssueItemDO> items) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("id", issue.getId());
        value.put("issueNo", issue.getIssueNo());
        value.put("orderId", issue.getOrderId());
        value.put("projectId", issue.getProjectId());
        value.put("status", issue.getStatus());
        value.put("requestId", issue.getRequestId());
        value.put("confirmedBy", issue.getConfirmedBy());
        value.put("confirmedAt", issue.getConfirmedAt());
        value.put("reverseRequestId", issue.getReverseRequestId());
        value.put("reversedBy", issue.getReversedBy());
        value.put("reversedAt", issue.getReversedAt());
        value.put("reverseReason", issue.getReverseReason());
        value.put("remark", issue.getRemark());
        List<Map<String, Object>> itemValues = new ArrayList<>();
        for (ProjectOutsourcingIssueItemDO item : items) {
            Map<String, Object> itemValue = new LinkedHashMap<>();
            itemValue.put("id", item.getId());
            itemValue.put("orderItemId", item.getOrderItemId());
            itemValue.put("materialId", item.getMaterialId());
            itemValue.put("materialCodeSnapshot", item.getMaterialCodeSnapshot());
            itemValue.put("materialNameSnapshot", item.getMaterialNameSnapshot());
            itemValue.put("specModelSnapshot", item.getSpecModelSnapshot());
            itemValue.put("unitSnapshot", item.getUnitSnapshot());
            itemValue.put("quantity", item.getQuantity());
            itemValue.put("inventoryUnitCost", item.getInventoryUnitCost());
            itemValue.put("sourceWarehouseCode", item.getSourceWarehouseCode());
            itemValue.put("sourceWarehouseName", item.getSourceWarehouseName());
            itemValue.put("targetWarehouseCode", item.getTargetWarehouseCode());
            itemValue.put("targetWarehouseName", item.getTargetWarehouseName());
            itemValue.put("sourceStockLedgerId", item.getSourceStockLedgerId());
            itemValue.put("targetStockLedgerId", item.getTargetStockLedgerId());
            itemValues.add(itemValue);
        }
        value.put("items", itemValues);
        return value;
    }

}
