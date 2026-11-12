package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationProcessReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;

public interface ProjectAcceptanceApplicationService {

    Long createApplication(Long applicantUserId, ProjectAcceptanceApplicationCreateReqVO reqVO);

    /** 内部加工入口，仅供末道完成事务调用；不作为手工HTTP接口。 */
    Long createProcessingInitial(Long operatorUserId, Long processTaskId);

    /** 末道完成重试只定位已有初验；缺失时拒绝，不补建历史数据。 */
    Long findProcessingInitial(Long operatorUserId, Long processTaskId);

    void submitApplication(Long applicantUserId, Long id);

    void processApplication(Long inspectorUserId, ProjectAcceptanceApplicationProcessReqVO reqVO);

    ProjectAcceptanceApplicationDO validateApplication(Long id);

    PageResult<ProjectAcceptanceApplicationDO> getApplicationPage(ProjectAcceptanceApplicationPageReqVO pageReqVO);

    PageResult<ProjectAcceptanceApplicationDO> getMyApplicationPage(ProjectAcceptanceApplicationPageReqVO pageReqVO);

}
