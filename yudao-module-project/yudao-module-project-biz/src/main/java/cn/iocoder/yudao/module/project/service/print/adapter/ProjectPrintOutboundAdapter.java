package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for product outbound documents.
 */
@Component
public class ProjectPrintOutboundAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_product_outbound";
    private static final String FIELD_OUTBOUND_NO = "outboundNo";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_CUSTOMER_NAME = "customerName";
    private static final String FIELD_OUTBOUND_DATE = "outboundDate";
    private static final String FIELD_VEHICLE_NO = "vehicleNo";
    private static final String FIELD_WAREHOUSE_CODE = "warehouseCode";
    private static final String FIELD_TOTAL_QTY = "totalQty";
    private static final String FIELD_SIGNOFF_STATUS = "signoffStatus";
    private static final String FIELD_STATUS = "status";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(
            Arrays.asList(FIELD_OUTBOUND_NO, FIELD_PROJECT_ID, FIELD_CUSTOMER_NAME, FIELD_OUTBOUND_DATE,
                    FIELD_VEHICLE_NO, FIELD_WAREHOUSE_CODE, FIELD_TOTAL_QTY, FIELD_SIGNOFF_STATUS, FIELD_STATUS)));

    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;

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
        ProjectProductOutboundDO outbound = projectProductOutboundMapper.selectById(bizId);
        if (outbound == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_OUTBOUND_NO, outbound.getOutboundNo());
        fixedFields.put(FIELD_PROJECT_ID, outbound.getProjectId());
        fixedFields.put(FIELD_CUSTOMER_NAME, outbound.getCustomerName());
        fixedFields.put(FIELD_OUTBOUND_DATE, outbound.getOutboundDate());
        fixedFields.put(FIELD_VEHICLE_NO, outbound.getVehicleNo());
        fixedFields.put(FIELD_WAREHOUSE_CODE, outbound.getWarehouseCode());
        fixedFields.put(FIELD_TOTAL_QTY, outbound.getTotalQty());
        fixedFields.put(FIELD_SIGNOFF_STATUS, outbound.getSignoffStatus());
        fixedFields.put(FIELD_STATUS, outbound.getStatus());
        return new ProjectPrintFieldData(fixedFields, outbound.getCustomData());
    }

}
