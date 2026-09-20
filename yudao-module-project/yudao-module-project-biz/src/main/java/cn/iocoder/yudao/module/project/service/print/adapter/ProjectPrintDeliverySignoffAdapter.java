package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for delivery signoff documents.
 */
@Component
public class ProjectPrintDeliverySignoffAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_delivery_signoff";
    private static final String FIELD_SIGNOFF_NO = "signoffNo";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_OUTBOUND_ID = "outboundId";
    private static final String FIELD_CUSTOMER_NAME = "customerName";
    private static final String FIELD_SIGNOFF_USER = "signoffUser";
    private static final String FIELD_SIGNOFF_DATE = "signoffDate";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_WARRANTY_START_DATE = "warrantyStartDate";
    private static final String FIELD_WARRANTY_END_DATE = "warrantyEndDate";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(
            Arrays.asList(FIELD_SIGNOFF_NO, FIELD_PROJECT_ID, FIELD_OUTBOUND_ID, FIELD_CUSTOMER_NAME,
                    FIELD_SIGNOFF_USER, FIELD_SIGNOFF_DATE, FIELD_STATUS, FIELD_WARRANTY_START_DATE,
                    FIELD_WARRANTY_END_DATE)));

    @Resource
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;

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
        ProjectDeliverySignoffDO signoff = projectDeliverySignoffMapper.selectById(bizId);
        if (signoff == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_SIGNOFF_NO, signoff.getSignoffNo());
        fixedFields.put(FIELD_PROJECT_ID, signoff.getProjectId());
        fixedFields.put(FIELD_OUTBOUND_ID, signoff.getOutboundId());
        fixedFields.put(FIELD_CUSTOMER_NAME, signoff.getCustomerName());
        fixedFields.put(FIELD_SIGNOFF_USER, signoff.getSignoffUser());
        fixedFields.put(FIELD_SIGNOFF_DATE, signoff.getSignoffDate());
        fixedFields.put(FIELD_STATUS, signoff.getStatus());
        fixedFields.put(FIELD_WARRANTY_START_DATE, signoff.getWarrantyStartDate());
        fixedFields.put(FIELD_WARRANTY_END_DATE, signoff.getWarrantyEndDate());
        return new ProjectPrintFieldData(fixedFields, signoff.getCustomData());
    }

}
