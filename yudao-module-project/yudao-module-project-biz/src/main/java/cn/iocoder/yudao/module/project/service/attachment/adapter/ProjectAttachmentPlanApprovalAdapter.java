package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentPlanApprovalAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_plan_approval";

    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectPlanApprovalDO planApproval = projectPlanApprovalMapper.selectById(bizId);
        return planApproval != null ? planApproval.getProjectId() : null;
    }

}
