package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;

public interface ProjectAiAnalysisService {

    Long createTask(ProjectAiTaskCreateReqVO reqVO);

    ProjectAiTaskRespVO getTask(Long id);

    PageResult<ProjectAiAnalysisTaskDO> getTaskPage(ProjectAiTaskPageReqVO pageReqVO);

    Long completeTask(Long taskId, ProjectAiAnalysisCompleteReqVO reqVO);

    void markTaskFailed(Long taskId, String errorMessage);

    ProjectAiResultRespVO getLatestResult(String bizType, Long bizId);

    PageResult<ProjectAiAnalysisResultDO> getResultPage(ProjectAiResultPageReqVO pageReqVO);

    ProjectAiResultRespVO analyzeProject(Long projectId, String triggerReason);

    ProjectAiResultRespVO analyzeCostApply(Long costApplyId);

    ProjectAiResultRespVO analyzeMaterialRequisition(Long requisitionId);

    ProjectAiResultRespVO analyzeInventory(Long materialId);

    ProjectAiResultRespVO analyzeReport(String reportCode, String triggerReason);

}
