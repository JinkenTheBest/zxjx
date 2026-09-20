package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for plan approval documents.
 */
@Component
public class ProjectPrintPlanApprovalAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_plan_approval";
    private static final String FIELD_PLAN_NO = "planNo";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_PLAN_TYPE = "planType";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_APPLICANT_USER_ID = "applicantUserId";
    private static final String FIELD_APPLICANT_DEPT_ID = "applicantDeptId";
    private static final String FIELD_SUBMIT_TIME = "submitTime";
    private static final String FIELD_APPROVE_TIME = "approveTime";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(
            Arrays.asList(FIELD_PLAN_NO, FIELD_PROJECT_ID, FIELD_PLAN_TYPE, FIELD_STATUS, FIELD_APPLICANT_USER_ID,
                    FIELD_APPLICANT_DEPT_ID, FIELD_SUBMIT_TIME, FIELD_APPROVE_TIME)));

    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;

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
        ProjectPlanApprovalDO planApproval = projectPlanApprovalMapper.selectById(bizId);
        if (planApproval == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_PLAN_NO, planApproval.getPlanNo());
        fixedFields.put(FIELD_PROJECT_ID, planApproval.getProjectId());
        fixedFields.put(FIELD_PLAN_TYPE, planApproval.getPlanType());
        fixedFields.put(FIELD_STATUS, planApproval.getStatus());
        fixedFields.put(FIELD_APPLICANT_USER_ID, planApproval.getApplicantUserId());
        fixedFields.put(FIELD_APPLICANT_DEPT_ID, planApproval.getApplicantDeptId());
        fixedFields.put(FIELD_SUBMIT_TIME, planApproval.getSubmitTime());
        fixedFields.put(FIELD_APPROVE_TIME, planApproval.getApproveTime());
        return new ProjectPrintFieldData(fixedFields, planApproval.getCustomData());
    }

}
