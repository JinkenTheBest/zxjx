package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentProjectAdapter implements ProjectAttachmentObjectAdapter {

    public static final String OBJECT_CODE = "project_base";

    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectBaseDO project = projectBaseMapper.selectById(bizId);
        return project == null ? null : project.getId();
    }

}
