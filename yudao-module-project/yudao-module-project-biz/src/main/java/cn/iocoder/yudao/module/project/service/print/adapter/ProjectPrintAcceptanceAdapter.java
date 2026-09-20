package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for project acceptance records.
 */
@Component
public class ProjectPrintAcceptanceAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_acceptance_record";
    private static final String FIELD_ID = "id";
    private static final String FIELD_ACCEPTANCE_NO = "acceptanceNo";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_PROCESS_TASK_ID = "processTaskId";
    private static final String FIELD_ACCEPTANCE_TYPE = "acceptanceType";
    private static final String FIELD_SOURCE_ACCEPTANCE_ID = "sourceAcceptanceId";
    private static final String FIELD_REWORK_ID = "reworkId";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_RESULT = "result";
    private static final String FIELD_ACCEPTANCE_DATE = "acceptanceDate";
    private static final String FIELD_INSPECTOR_USER_ID = "inspectorUserId";
    private static final String FIELD_BATCH_QTY = "batchQty";
    private static final String FIELD_QUALIFIED_QTY = "qualifiedQty";
    private static final String FIELD_UNQUALIFIED_QTY = "unqualifiedQty";
    private static final String FIELD_ATTACHMENT_URLS = "attachmentUrls";
    private static final String FIELD_REMARK = "remark";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            FIELD_ID, FIELD_ACCEPTANCE_NO, FIELD_PROJECT_ID, FIELD_PROCESS_TASK_ID, FIELD_ACCEPTANCE_TYPE,
            FIELD_SOURCE_ACCEPTANCE_ID, FIELD_REWORK_ID, FIELD_STATUS, FIELD_RESULT, FIELD_ACCEPTANCE_DATE,
            FIELD_INSPECTOR_USER_ID, FIELD_BATCH_QTY, FIELD_QUALIFIED_QTY, FIELD_UNQUALIFIED_QTY,
            FIELD_ATTACHMENT_URLS, FIELD_REMARK)));

    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;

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
        ProjectAcceptanceRecordDO record = projectAcceptanceRecordMapper.selectById(bizId);
        if (record == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_ID, record.getId());
        fixedFields.put(FIELD_ACCEPTANCE_NO, record.getAcceptanceNo());
        fixedFields.put(FIELD_PROJECT_ID, record.getProjectId());
        fixedFields.put(FIELD_PROCESS_TASK_ID, record.getProcessTaskId());
        fixedFields.put(FIELD_ACCEPTANCE_TYPE, record.getAcceptanceType());
        fixedFields.put(FIELD_SOURCE_ACCEPTANCE_ID, record.getSourceAcceptanceId());
        fixedFields.put(FIELD_REWORK_ID, record.getReworkId());
        fixedFields.put(FIELD_STATUS, record.getStatus());
        fixedFields.put(FIELD_RESULT, record.getResult());
        fixedFields.put(FIELD_ACCEPTANCE_DATE, record.getAcceptanceDate());
        fixedFields.put(FIELD_INSPECTOR_USER_ID, record.getInspectorUserId());
        fixedFields.put(FIELD_BATCH_QTY, record.getBatchQty());
        fixedFields.put(FIELD_QUALIFIED_QTY, record.getQualifiedQty());
        fixedFields.put(FIELD_UNQUALIFIED_QTY, record.getUnqualifiedQty());
        fixedFields.put(FIELD_ATTACHMENT_URLS, record.getAttachmentUrls());
        fixedFields.put(FIELD_REMARK, record.getRemark());
        return new ProjectPrintFieldData(fixedFields, record.getCustomData());
    }

}
