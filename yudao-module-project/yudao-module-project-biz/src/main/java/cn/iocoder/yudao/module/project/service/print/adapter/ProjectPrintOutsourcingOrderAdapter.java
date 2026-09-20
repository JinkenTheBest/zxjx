package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for project outsourcing orders.
 */
@Component
public class ProjectPrintOutsourcingOrderAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_outsourcing_order";
    private static final String FIELD_ID = "id";
    private static final String FIELD_ORDER_NO = "orderNo";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_PLAN_APPROVAL_ID = "planApprovalId";
    private static final String FIELD_VENDOR_ID = "vendorId";
    private static final String FIELD_VENDOR_CODE_SNAPSHOT = "vendorCodeSnapshot";
    private static final String FIELD_VENDOR_NAME_SNAPSHOT = "vendorNameSnapshot";
    private static final String FIELD_ORDER_TYPE = "orderType";
    private static final String FIELD_CURRENCY = "currency";
    private static final String FIELD_PLANNED_START_DATE = "plannedStartDate";
    private static final String FIELD_PLANNED_END_DATE = "plannedEndDate";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_RELEASED_BY = "releasedBy";
    private static final String FIELD_RELEASED_AT = "releasedAt";
    private static final String FIELD_RECONCILIATION_TIME = "reconciliationTime";
    private static final String FIELD_CANCEL_REASON = "cancelReason";
    private static final String FIELD_REMARK = "remark";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            FIELD_ID, FIELD_ORDER_NO, FIELD_PROJECT_ID, FIELD_PLAN_APPROVAL_ID, FIELD_VENDOR_ID,
            FIELD_VENDOR_CODE_SNAPSHOT, FIELD_VENDOR_NAME_SNAPSHOT, FIELD_ORDER_TYPE, FIELD_CURRENCY,
            FIELD_PLANNED_START_DATE, FIELD_PLANNED_END_DATE, FIELD_STATUS, FIELD_RELEASED_BY, FIELD_RELEASED_AT,
            FIELD_RECONCILIATION_TIME, FIELD_CANCEL_REASON, FIELD_REMARK)));

    @Resource
    private ProjectOutsourcingOrderService outsourcingOrderService;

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
        ProjectOutsourcingOrderDO order = outsourcingOrderService.getOrder(bizId);
        if (order == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_ID, order.getId());
        fixedFields.put(FIELD_ORDER_NO, order.getOrderNo());
        fixedFields.put(FIELD_PROJECT_ID, order.getProjectId());
        fixedFields.put(FIELD_PLAN_APPROVAL_ID, order.getPlanApprovalId());
        fixedFields.put(FIELD_VENDOR_ID, order.getVendorId());
        fixedFields.put(FIELD_VENDOR_CODE_SNAPSHOT, order.getVendorCodeSnapshot());
        fixedFields.put(FIELD_VENDOR_NAME_SNAPSHOT, order.getVendorNameSnapshot());
        fixedFields.put(FIELD_ORDER_TYPE, order.getOrderType());
        fixedFields.put(FIELD_CURRENCY, order.getCurrency());
        fixedFields.put(FIELD_PLANNED_START_DATE, order.getPlannedStartDate());
        fixedFields.put(FIELD_PLANNED_END_DATE, order.getPlannedEndDate());
        fixedFields.put(FIELD_STATUS, order.getStatus());
        fixedFields.put(FIELD_RELEASED_BY, order.getReleasedBy());
        fixedFields.put(FIELD_RELEASED_AT, order.getReleasedAt());
        fixedFields.put(FIELD_RECONCILIATION_TIME, order.getReconciliationTime());
        fixedFields.put(FIELD_CANCEL_REASON, order.getCancelReason());
        fixedFields.put(FIELD_REMARK, order.getRemark());
        return new ProjectPrintFieldData(fixedFields, null);
    }

}
