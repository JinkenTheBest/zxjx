package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationService;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for project outsourcing reconciliations.
 */
@Component
public class ProjectPrintOutsourcingReconciliationAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_outsourcing_reconciliation";
    private static final String FIELD_ID = "id";
    private static final String FIELD_RECONCILIATION_NO = "reconciliationNo";
    private static final String FIELD_ORDER_ID = "orderId";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_SERVICE_GROSS_AMOUNT = "serviceGrossAmount";
    private static final String FIELD_SERVICE_NET_AMOUNT = "serviceNetAmount";
    private static final String FIELD_SERVICE_TAX_AMOUNT = "serviceTaxAmount";
    private static final String FIELD_COMPANY_LOSS_COST = "companyLossCost";
    private static final String FIELD_VENDOR_LOSS_DEDUCTION = "vendorLossDeduction";
    private static final String FIELD_ADJUSTMENT_AMOUNT = "adjustmentAmount";
    private static final String FIELD_PAYABLE_AMOUNT = "payableAmount";
    private static final String FIELD_CONFIRMED_BY = "confirmedBy";
    private static final String FIELD_CONFIRMED_AT = "confirmedAt";
    private static final String FIELD_REVERSED_BY = "reversedBy";
    private static final String FIELD_REVERSED_AT = "reversedAt";
    private static final String FIELD_REVERSE_REASON = "reverseReason";
    private static final String FIELD_REMARK = "remark";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            FIELD_ID, FIELD_RECONCILIATION_NO, FIELD_ORDER_ID, FIELD_PROJECT_ID, FIELD_STATUS,
            FIELD_SERVICE_GROSS_AMOUNT, FIELD_SERVICE_NET_AMOUNT, FIELD_SERVICE_TAX_AMOUNT, FIELD_COMPANY_LOSS_COST,
            FIELD_VENDOR_LOSS_DEDUCTION, FIELD_ADJUSTMENT_AMOUNT, FIELD_PAYABLE_AMOUNT, FIELD_CONFIRMED_BY,
            FIELD_CONFIRMED_AT, FIELD_REVERSED_BY, FIELD_REVERSED_AT, FIELD_REVERSE_REASON, FIELD_REMARK)));

    @Resource
    private ProjectOutsourcingReconciliationService outsourcingReconciliationService;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Set<String> getFixedFieldCodes() {
        return FIXED_FIELD_CODES;
    }

    @Override
    public ProjectPrintFieldData loadFieldData(Long bizId) {
        ProjectOutsourcingReconciliationDO reconciliation =
                outsourcingReconciliationService.getReconciliation(bizId);
        if (reconciliation == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_ID, reconciliation.getId());
        fixedFields.put(FIELD_RECONCILIATION_NO, reconciliation.getReconciliationNo());
        fixedFields.put(FIELD_ORDER_ID, reconciliation.getOrderId());
        fixedFields.put(FIELD_PROJECT_ID, reconciliation.getProjectId());
        fixedFields.put(FIELD_STATUS, reconciliation.getStatus());
        fixedFields.put(FIELD_SERVICE_GROSS_AMOUNT, reconciliation.getServiceGrossAmount());
        fixedFields.put(FIELD_SERVICE_NET_AMOUNT, reconciliation.getServiceNetAmount());
        fixedFields.put(FIELD_SERVICE_TAX_AMOUNT, reconciliation.getServiceTaxAmount());
        fixedFields.put(FIELD_COMPANY_LOSS_COST, reconciliation.getCompanyLossCost());
        fixedFields.put(FIELD_VENDOR_LOSS_DEDUCTION, reconciliation.getVendorLossDeduction());
        fixedFields.put(FIELD_ADJUSTMENT_AMOUNT, reconciliation.getAdjustmentAmount());
        fixedFields.put(FIELD_PAYABLE_AMOUNT, reconciliation.getEffectivePayableAmount());
        fixedFields.put(FIELD_CONFIRMED_BY, reconciliation.getConfirmedBy());
        fixedFields.put(FIELD_CONFIRMED_AT, reconciliation.getConfirmedAt());
        fixedFields.put(FIELD_REVERSED_BY, reconciliation.getReversedBy());
        fixedFields.put(FIELD_REVERSED_AT, reconciliation.getReversedAt());
        fixedFields.put(FIELD_REVERSE_REASON, reconciliation.getReverseReason());
        fixedFields.put(FIELD_REMARK, reconciliation.getRemark());
        return new ProjectPrintFieldData(fixedFields, null);
    }

}
