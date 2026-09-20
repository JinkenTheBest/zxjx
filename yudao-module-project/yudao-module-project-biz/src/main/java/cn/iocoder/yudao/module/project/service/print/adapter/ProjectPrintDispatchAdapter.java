package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for project dispatch history.
 */
@Component
public class ProjectPrintDispatchAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_dispatch_history";
    private static final String FIELD_ID = "id";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_PROCESS_TASK_ID = "processTaskId";
    private static final String FIELD_ACTION_TYPE = "actionType";
    private static final String FIELD_FROM_OWNER_DEPT_ID = "fromOwnerDeptId";
    private static final String FIELD_FROM_OWNER_USER_ID = "fromOwnerUserId";
    private static final String FIELD_TO_OWNER_DEPT_ID = "toOwnerDeptId";
    private static final String FIELD_TO_OWNER_USER_ID = "toOwnerUserId";
    private static final String FIELD_REASON = "reason";
    private static final String FIELD_OPERATOR_USER_ID = "operatorUserId";
    private static final String FIELD_OPERATE_TIME = "operateTime";
    private static final String FIELD_REMARK = "remark";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            FIELD_ID, FIELD_PROJECT_ID, FIELD_PROCESS_TASK_ID, FIELD_ACTION_TYPE, FIELD_FROM_OWNER_DEPT_ID,
            FIELD_FROM_OWNER_USER_ID, FIELD_TO_OWNER_DEPT_ID, FIELD_TO_OWNER_USER_ID, FIELD_REASON,
            FIELD_OPERATOR_USER_ID, FIELD_OPERATE_TIME, FIELD_REMARK)));

    @Resource
    private ProjectDispatchHistoryMapper projectDispatchHistoryMapper;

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
        ProjectDispatchHistoryDO record = projectDispatchHistoryMapper.selectById(bizId);
        if (record == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_ID, record.getId());
        fixedFields.put(FIELD_PROJECT_ID, record.getProjectId());
        fixedFields.put(FIELD_PROCESS_TASK_ID, record.getProcessTaskId());
        fixedFields.put(FIELD_ACTION_TYPE, record.getActionType());
        fixedFields.put(FIELD_FROM_OWNER_DEPT_ID, record.getFromOwnerDeptId());
        fixedFields.put(FIELD_FROM_OWNER_USER_ID, record.getFromOwnerUserId());
        fixedFields.put(FIELD_TO_OWNER_DEPT_ID, record.getToOwnerDeptId());
        fixedFields.put(FIELD_TO_OWNER_USER_ID, record.getToOwnerUserId());
        fixedFields.put(FIELD_REASON, record.getReason());
        fixedFields.put(FIELD_OPERATOR_USER_ID, record.getOperatorUserId());
        fixedFields.put(FIELD_OPERATE_TIME, record.getOperateTime());
        fixedFields.put(FIELD_REMARK, record.getRemark());
        return new ProjectPrintFieldData(fixedFields, record.getCustomData());
    }

}
