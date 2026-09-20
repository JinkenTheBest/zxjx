package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentProcessTaskAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_process_task";

    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectProcessTaskDO processTask = projectProcessTaskMapper.selectById(bizId);
        return processTask != null ? processTask.getProjectId() : null;
    }

}
