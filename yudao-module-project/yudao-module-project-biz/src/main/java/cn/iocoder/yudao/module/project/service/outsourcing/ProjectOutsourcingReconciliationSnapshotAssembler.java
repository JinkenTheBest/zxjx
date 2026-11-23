package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ProjectOutsourcingReconciliationSnapshotAssembler {

    public Map<String, Object> snapshot(ProjectOutsourcingReconciliationDO value) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", value.getId());
        result.put("reconciliationNo", value.getReconciliationNo());
        result.put("orderId", value.getOrderId());
        result.put("projectId", value.getProjectId());
        result.put("status", value.getStatus());
        result.put("activeSlot", value.getActiveSlot());
        result.put("serviceGrossAmount", value.getServiceGrossAmount());
        result.put("serviceNetAmount", value.getServiceNetAmount());
        result.put("serviceTaxAmount", value.getServiceTaxAmount());
        result.put("companyLossCost", value.getCompanyLossCost());
        result.put("vendorLossDeduction", value.getVendorLossDeduction());
        result.put("adjustmentAmount", value.getAdjustmentAmount());
        result.put("payableAmount", value.getPayableAmount());
        if (value.getFinalPayableAmount() != null) {
            result.put("finalPayableAmount", value.getFinalPayableAmount());
            result.put("finalTaxRate", value.getFinalTaxRate());
            result.put("finalNetPayableAmount", value.getFinalNetPayableAmount());
            result.put("effectivePayableAmount", value.getEffectivePayableAmount());
        }
        result.put("requestId", value.getRequestId());
        result.put("confirmedBy", value.getConfirmedBy());
        result.put("confirmedAt", value.getConfirmedAt());
        result.put("reverseRequestId", value.getReverseRequestId());
        result.put("reversedBy", value.getReversedBy());
        result.put("reversedAt", value.getReversedAt());
        result.put("reverseReason", value.getReverseReason());
        result.put("remark", value.getRemark());
        return result;
    }

    public Map<String, Object> snapshot(ProjectOutsourcingReconciliationDO value,
            List<ProjectOutsourcingReconciliationLossDO> losses,
            List<ProjectOutsourcingReconciliationChargeDO> charges,
            List<ProjectOutsourcingReconciliationCancelSnapshotDO> cancellationSnapshots) {
        Map<String, Object> result = snapshot(value);
        result.put("losses", snapshotLosses(losses));
        result.put("charges", snapshotCharges(charges));
        result.put("cancellationSnapshots", snapshotCancellations(cancellationSnapshots));
        return result;
    }

    public Map<String, Object> snapshotWithSummary(ProjectOutsourcingReconciliationDO value,
            ProjectOutsourcingSettlementCalculator.Summary summary) {
        Map<String, Object> result = snapshot(value);
        result.put("serviceGrossAmount", summary.getServiceGrossAmount());
        result.put("serviceNetAmount", summary.getServiceNetAmount());
        result.put("serviceTaxAmount", summary.getServiceTaxAmount());
        result.put("companyLossCost", summary.getCompanyLossCost());
        result.put("vendorLossDeduction", summary.getVendorLossDeduction());
        result.put("payableAmount", summary.getPayableAmount());
        return result;
    }

    public Map<String, Object> snapshotWithSummary(ProjectOutsourcingReconciliationDO value,
            ProjectOutsourcingSettlementCalculator.Summary summary,
            List<ProjectOutsourcingReconciliationLossDO> losses,
            List<ProjectOutsourcingReconciliationChargeDO> charges,
            List<ProjectOutsourcingReconciliationCancelSnapshotDO> cancellationSnapshots) {
        Map<String, Object> result = snapshot(value, losses, charges, cancellationSnapshots);
        result.put("serviceGrossAmount", summary.getServiceGrossAmount());
        result.put("serviceNetAmount", summary.getServiceNetAmount());
        result.put("serviceTaxAmount", summary.getServiceTaxAmount());
        result.put("companyLossCost", summary.getCompanyLossCost());
        result.put("vendorLossDeduction", summary.getVendorLossDeduction());
        result.put("payableAmount", summary.getPayableAmount());
        return result;
    }

    private List<Map<String, Object>> snapshotLosses(
            List<ProjectOutsourcingReconciliationLossDO> losses) {
        List<ProjectOutsourcingReconciliationLossDO> ordered = new ArrayList<>(losses);
        ordered.sort(Comparator.comparing(ProjectOutsourcingReconciliationLossDO::getId,
                Comparator.nullsFirst(Long::compareTo)));
        List<Map<String, Object>> result = new ArrayList<>();
        for (ProjectOutsourcingReconciliationLossDO loss : ordered) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("id", loss.getId());
            value.put("reconciliationId", loss.getReconciliationId());
            value.put("orderItemId", loss.getOrderItemId());
            value.put("quantity", loss.getQuantity());
            value.put("responsibility", loss.getResponsibility());
            value.put("reason", loss.getReason());
            value.put("unitCost", loss.getUnitCost());
            value.put("amount", loss.getAmount());
            result.add(value);
        }
        return result;
    }

    private List<Map<String, Object>> snapshotCharges(
            List<ProjectOutsourcingReconciliationChargeDO> charges) {
        List<ProjectOutsourcingReconciliationChargeDO> ordered = new ArrayList<>(charges);
        ordered.sort(Comparator.comparing(ProjectOutsourcingReconciliationChargeDO::getId,
                Comparator.nullsFirst(Long::compareTo)));
        List<Map<String, Object>> result = new ArrayList<>();
        for (ProjectOutsourcingReconciliationChargeDO charge : ordered) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("id", charge.getId());
            value.put("reconciliationId", charge.getReconciliationId());
            value.put("chargeType", charge.getChargeType());
            value.put("orderItemId", charge.getOrderItemId());
            value.put("lossId", charge.getLossId());
            value.put("settlementBasis", charge.getSettlementBasis());
            value.put("quantity", charge.getQuantity());
            value.put("taxIncludedUnitPrice", charge.getTaxIncludedUnitPrice());
            value.put("taxRate", charge.getTaxRate());
            value.put("grossAmount", charge.getGrossAmount());
            value.put("netAmount", charge.getNetAmount());
            value.put("taxAmount", charge.getTaxAmount());
            value.put("remark", charge.getRemark());
            result.add(value);
        }
        return result;
    }

    private List<Map<String, Object>> snapshotCancellations(
            List<ProjectOutsourcingReconciliationCancelSnapshotDO> cancellationSnapshots) {
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> ordered =
                new ArrayList<>(cancellationSnapshots);
        ordered.sort(Comparator.comparing(ProjectOutsourcingReconciliationCancelSnapshotDO::getId,
                Comparator.nullsFirst(Long::compareTo)));
        List<Map<String, Object>> result = new ArrayList<>();
        for (ProjectOutsourcingReconciliationCancelSnapshotDO snapshot : ordered) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("id", snapshot.getId());
            value.put("reconciliationId", snapshot.getReconciliationId());
            value.put("orderItemId", snapshot.getOrderItemId());
            value.put("cancelledQuantityBefore", snapshot.getCancelledQuantityBefore());
            value.put("cancelledQuantityDelta", snapshot.getCancelledQuantityDelta());
            result.add(value);
        }
        return result;
    }

}
