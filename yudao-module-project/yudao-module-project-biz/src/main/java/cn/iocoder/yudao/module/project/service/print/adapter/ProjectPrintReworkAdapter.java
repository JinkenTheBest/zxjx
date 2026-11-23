package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for project rework records.
 */
@Component
public class ProjectPrintReworkAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_rework_record";
    private static final String FIELD_ID = "id";
    private static final String FIELD_REWORK_NO = "reworkNo";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_ACCEPTANCE_ID = "acceptanceId";
    private static final String FIELD_ROUND_NO = "roundNo";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_REASON = "reason";
    private static final String FIELD_REQUIREMENT = "requirement";
    private static final String FIELD_START_TIME = "startTime";
    private static final String FIELD_FINISH_TIME = "finishTime";
    private static final String FIELD_VERIFY_ACCEPTANCE_ID = "verifyAcceptanceId";
    private static final String FIELD_COST_AMOUNT = "costAmount";
    private static final String FIELD_ATTACHMENT_URLS = "attachmentUrls";
    private static final String FIELD_REMARK = "remark";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            FIELD_ID, FIELD_REWORK_NO, FIELD_PROJECT_ID, FIELD_ACCEPTANCE_ID, FIELD_ROUND_NO, FIELD_STATUS,
            FIELD_REASON, FIELD_REQUIREMENT, FIELD_START_TIME, FIELD_FINISH_TIME, FIELD_VERIFY_ACCEPTANCE_ID,
            FIELD_COST_AMOUNT, FIELD_ATTACHMENT_URLS, FIELD_REMARK)));

    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;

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
        ProjectReworkRecordDO record = projectReworkRecordMapper.selectById(bizId);
        if (record == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_ID, record.getId());
        fixedFields.put(FIELD_REWORK_NO, record.getReworkNo());
        fixedFields.put(FIELD_PROJECT_ID, record.getProjectId());
        fixedFields.put(FIELD_ACCEPTANCE_ID, record.getAcceptanceId());
        fixedFields.put(FIELD_ROUND_NO, record.getRoundNo());
        fixedFields.put(FIELD_STATUS, record.getStatus());
        fixedFields.put(FIELD_REASON, record.getReason());
        fixedFields.put(FIELD_REQUIREMENT, record.getRequirement());
        fixedFields.put(FIELD_START_TIME, record.getStartTime());
        fixedFields.put(FIELD_FINISH_TIME, record.getFinishTime());
        fixedFields.put(FIELD_VERIFY_ACCEPTANCE_ID, record.getVerifyAcceptanceId());
        fixedFields.put(FIELD_COST_AMOUNT, record.getEffectiveCostAmount());
        fixedFields.put(FIELD_ATTACHMENT_URLS, record.getAttachmentUrls());
        fixedFields.put(FIELD_REMARK, record.getRemark());
        return new ProjectPrintFieldData(fixedFields, record.getCustomData());
    }

}
