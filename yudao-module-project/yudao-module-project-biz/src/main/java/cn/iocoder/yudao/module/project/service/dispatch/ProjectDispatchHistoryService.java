package cn.iocoder.yudao.module.project.service.dispatch;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;

public interface ProjectDispatchHistoryService {

    Long recordDispatch(ProjectDispatchRecordReqDTO reqDTO);

    boolean hasEffectiveDispatchHistory(Long processTaskId, Long ownerDeptId, Long ownerUserId);

    ProjectDispatchHistoryDO getDispatchHistory(Long id);

    ProjectDispatchHistoryDO validateDispatchHistory(Long id);

    PageResult<ProjectDispatchHistoryDO> getDispatchHistoryPage(ProjectDispatchHistoryPageReqVO pageReqVO);

}
