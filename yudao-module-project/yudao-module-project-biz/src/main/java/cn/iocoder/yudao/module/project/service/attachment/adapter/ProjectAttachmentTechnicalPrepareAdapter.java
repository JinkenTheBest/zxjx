package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.dal.mysql.technical.ProjectTechnicalPrepareMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentTechnicalPrepareAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_technical_prepare";

    @Resource
    private ProjectTechnicalPrepareMapper projectTechnicalPrepareMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectTechnicalPrepareDO technicalPrepare = projectTechnicalPrepareMapper.selectById(bizId);
        return technicalPrepare != null ? technicalPrepare.getProjectId() : null;
    }

}
