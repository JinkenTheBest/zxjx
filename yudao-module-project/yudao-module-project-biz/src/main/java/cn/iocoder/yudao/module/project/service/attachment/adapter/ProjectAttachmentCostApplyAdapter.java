package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentCostApplyAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_cost_apply";

    @Resource
    private ProjectCostApplyMapper projectCostApplyMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectCostApplyDO costApply = projectCostApplyMapper.selectById(bizId);
        return costApply != null ? costApply.getProjectId() : null;
    }

}
