package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptService;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for project outsourcing receipts.
 */
@Component
public class ProjectPrintOutsourcingReceiptAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_outsourcing_receipt";
    private static final String FIELD_ID = "id";
    private static final String FIELD_RECEIPT_NO = "receiptNo";
    private static final String FIELD_ORDER_ID = "orderId";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_CONFIRMED_BY = "confirmedBy";
    private static final String FIELD_CONFIRMED_AT = "confirmedAt";
    private static final String FIELD_REVERSED_BY = "reversedBy";
    private static final String FIELD_REVERSED_AT = "reversedAt";
    private static final String FIELD_REVERSE_REASON = "reverseReason";
    private static final String FIELD_REMARK = "remark";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            FIELD_ID, FIELD_RECEIPT_NO, FIELD_ORDER_ID, FIELD_PROJECT_ID, FIELD_STATUS, FIELD_CONFIRMED_BY,
            FIELD_CONFIRMED_AT, FIELD_REVERSED_BY, FIELD_REVERSED_AT, FIELD_REVERSE_REASON, FIELD_REMARK)));

    @Resource
    private ProjectOutsourcingReceiptService outsourcingReceiptService;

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
        ProjectOutsourcingReceiptDO receipt = outsourcingReceiptService.getReceipt(bizId);
        if (receipt == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_ID, receipt.getId());
        fixedFields.put(FIELD_RECEIPT_NO, receipt.getReceiptNo());
        fixedFields.put(FIELD_ORDER_ID, receipt.getOrderId());
        fixedFields.put(FIELD_PROJECT_ID, receipt.getProjectId());
        fixedFields.put(FIELD_STATUS, receipt.getStatus());
        fixedFields.put(FIELD_CONFIRMED_BY, receipt.getConfirmedBy());
        fixedFields.put(FIELD_CONFIRMED_AT, receipt.getConfirmedAt());
        fixedFields.put(FIELD_REVERSED_BY, receipt.getReversedBy());
        fixedFields.put(FIELD_REVERSED_AT, receipt.getReversedAt());
        fixedFields.put(FIELD_REVERSE_REASON, receipt.getReverseReason());
        fixedFields.put(FIELD_REMARK, receipt.getRemark());
        return new ProjectPrintFieldData(fixedFields, null);
    }

}
