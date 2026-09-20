package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentDispatchHistoryAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_dispatch_history";

    @Resource
    private ProjectDispatchHistoryMapper projectDispatchHistoryMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectDispatchHistoryDO dispatchHistory = projectDispatchHistoryMapper.selectById(bizId);
        return dispatchHistory != null ? dispatchHistory.getProjectId() : null;
    }

}
