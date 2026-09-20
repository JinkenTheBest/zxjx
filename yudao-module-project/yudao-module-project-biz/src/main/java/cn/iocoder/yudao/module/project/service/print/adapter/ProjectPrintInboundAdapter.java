package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for product inbound documents.
 */
@Component
public class ProjectPrintInboundAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_product_inbound";
    private static final String FIELD_INBOUND_NO = "inboundNo";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_DELIVERY_UNIT = "deliveryUnit";
    private static final String FIELD_INBOUND_DATE = "inboundDate";
    private static final String FIELD_WAREHOUSE_CODE = "warehouseCode";
    private static final String FIELD_TOTAL_QTY = "totalQty";
    private static final String FIELD_STATUS = "status";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(
            Arrays.asList(FIELD_INBOUND_NO, FIELD_PROJECT_ID, FIELD_DELIVERY_UNIT, FIELD_INBOUND_DATE,
                    FIELD_WAREHOUSE_CODE, FIELD_TOTAL_QTY, FIELD_STATUS)));

    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;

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
        ProjectProductInboundDO inbound = projectProductInboundMapper.selectById(bizId);
        if (inbound == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_INBOUND_NO, inbound.getInboundNo());
        fixedFields.put(FIELD_PROJECT_ID, inbound.getProjectId());
        fixedFields.put(FIELD_DELIVERY_UNIT, inbound.getDeliveryUnit());
        fixedFields.put(FIELD_INBOUND_DATE, inbound.getInboundDate());
        fixedFields.put(FIELD_WAREHOUSE_CODE, inbound.getWarehouseCode());
        fixedFields.put(FIELD_TOTAL_QTY, inbound.getTotalQty());
        fixedFields.put(FIELD_STATUS, inbound.getStatus());
        return new ProjectPrintFieldData(fixedFields, inbound.getCustomData());
    }

}
