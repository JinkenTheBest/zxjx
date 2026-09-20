package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationProcessReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;

public interface ProjectAcceptanceApplicationService {

    Long createApplication(Long applicantUserId, ProjectAcceptanceApplicationCreateReqVO reqVO);

    void submitApplication(Long applicantUserId, Long id);

    void processApplication(Long inspectorUserId, ProjectAcceptanceApplicationProcessReqVO reqVO);

    ProjectAcceptanceApplicationDO validateApplication(Long id);

    PageResult<ProjectAcceptanceApplicationDO> getApplicationPage(ProjectAcceptanceApplicationPageReqVO pageReqVO);

    PageResult<ProjectAcceptanceApplicationDO> getMyApplicationPage(ProjectAcceptanceApplicationPageReqVO pageReqVO);

}
