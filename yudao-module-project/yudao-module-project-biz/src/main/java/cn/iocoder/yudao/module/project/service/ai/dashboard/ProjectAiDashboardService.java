package cn.iocoder.yudao.module.project.service.ai.dashboard;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRunRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourcePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourceRespVO;

public interface ProjectAiDashboardService {

    ProjectAiDashboardRespVO getLatest();

    ProjectAiDashboardRunRespVO refresh();

    ProjectAiDashboardRunRespVO getRun(Long id);

    PageResult<ProjectAiDashboardSourceRespVO> getSourcePage(ProjectAiDashboardSourcePageReqVO pageReqVO);

}
