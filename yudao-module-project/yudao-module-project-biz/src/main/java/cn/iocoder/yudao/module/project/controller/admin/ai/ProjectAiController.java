package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalyzeCostApplyReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalyzeInventoryReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalyzeProjectReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalyzeReportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalyzeRequisitionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiFeedbackRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiFeedbackSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiKnowledgeRetrieveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiAnalysisService;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiFeedbackService;
import cn.iocoder.yudao.module.project.service.ai.vector.ProjectKnowledgeIngestionService;
import cn.iocoder.yudao.module.project.service.ai.vector.ProjectKnowledgeRetrievalService;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectKnowledgeRebuildResultDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project AI")
@RestController
@RequestMapping("/project/ai")
@Validated
public class ProjectAiController {

    @Resource
    private ProjectAiAnalysisService projectAiAnalysisService;
    @Resource
    private ProjectAiFeedbackService projectAiFeedbackService;
    @Resource
    private ProjectKnowledgeIngestionService projectKnowledgeIngestionService;
    @Resource
    private ProjectKnowledgeRetrievalService projectKnowledgeRetrievalService;

    @PostMapping("/task/create")
    @Operation(summary = "Create an AI analysis task")
    @PreAuthorize("@ss.hasPermission('project:ai:analyze')")
    public CommonResult<Long> createTask(@Valid @RequestBody ProjectAiTaskCreateReqVO reqVO) {
        return success(projectAiAnalysisService.createTask(reqVO));
    }

    @PostMapping("/knowledge/rebuild")
    @Operation(summary = "Rebuild project knowledge vectors")
    @Parameter(name = "projectId", description = "Project ID", required = true)
    @PreAuthorize("@ss.hasPermission('project:ai:analyze')")
    public CommonResult<ProjectKnowledgeRebuildResultDTO> rebuildKnowledge(
            @RequestParam("projectId") Long projectId) {
        return success(projectKnowledgeIngestionService.rebuildProject(projectId));
    }

    @PostMapping("/knowledge/retrieve")
    @Operation(summary = "Retrieve accessible project knowledge evidence")
    public CommonResult<List<ProjectAiVectorSearchRespDTO>> retrieveKnowledge(
            @Valid @RequestBody ProjectAiKnowledgeRetrieveReqVO reqVO) {
        return success(projectKnowledgeRetrievalService.retrieve(
                reqVO.getQuery(), reqVO.getProjectIds(), reqVO.getLimit()));
    }

    @GetMapping("/task/get")
    @Operation(summary = "Get an AI analysis task")
    @Parameter(name = "id", description = "Task ID", required = true)
    public CommonResult<ProjectAiTaskRespVO> getTask(@RequestParam("id") Long id) {
        return success(projectAiAnalysisService.getTask(id));
    }

    @GetMapping("/task/page")
    @Operation(summary = "Get AI analysis task page")
    public CommonResult<PageResult<ProjectAiTaskRespVO>> getTaskPage(@Valid ProjectAiTaskPageReqVO pageReqVO) {
        PageResult<ProjectAiAnalysisTaskDO> pageResult = projectAiAnalysisService.getTaskPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectAiTaskRespVO.class));
    }

    @GetMapping("/result/latest")
    @Operation(summary = "Get latest AI analysis result by business object")
    public CommonResult<ProjectAiResultRespVO> getLatestResult(@RequestParam("bizObject") String bizObject,
                                                               @RequestParam("bizId") Long bizId) {
        return success(projectAiAnalysisService.getLatestResult(bizObject, bizId));
    }

    @GetMapping("/result/page")
    @Operation(summary = "Get AI analysis result page")
    public CommonResult<PageResult<ProjectAiResultRespVO>> getResultPage(@Valid ProjectAiResultPageReqVO pageReqVO) {
        PageResult<ProjectAiAnalysisResultDO> pageResult = projectAiAnalysisService.getResultPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectAiResultRespVO.class));
    }

    @PostMapping("/analyze/project")
    @Operation(summary = "Analyze project operating risks")
    @PreAuthorize("@ss.hasPermission('project:ai:analyze')")
    public CommonResult<ProjectAiResultRespVO> analyzeProject(@Valid @RequestBody ProjectAiAnalyzeProjectReqVO reqVO) {
        return success(projectAiAnalysisService.analyzeProject(reqVO.getProjectId(), reqVO.getTriggerReason()));
    }

    @PostMapping("/analyze/cost-apply")
    @Operation(summary = "Analyze cost application risks")
    @PreAuthorize("@ss.hasPermission('project:ai:analyze')")
    public CommonResult<ProjectAiResultRespVO> analyzeCostApply(
            @Valid @RequestBody ProjectAiAnalyzeCostApplyReqVO reqVO) {
        return success(projectAiAnalysisService.analyzeCostApply(reqVO.getCostApplyId()));
    }

    @PostMapping("/analyze/requisition")
    @Operation(summary = "Analyze material requisition risks")
    @PreAuthorize("@ss.hasPermission('project:ai:analyze')")
    public CommonResult<ProjectAiResultRespVO> analyzeRequisition(
            @Valid @RequestBody ProjectAiAnalyzeRequisitionReqVO reqVO) {
        return success(projectAiAnalysisService.analyzeMaterialRequisition(reqVO.getRequisitionId()));
    }

    @PostMapping("/analyze/inventory")
    @Operation(summary = "Analyze material inventory risks")
    @PreAuthorize("@ss.hasPermission('project:ai:analyze')")
    public CommonResult<ProjectAiResultRespVO> analyzeInventory(
            @Valid @RequestBody ProjectAiAnalyzeInventoryReqVO reqVO) {
        return success(projectAiAnalysisService.analyzeInventory(reqVO.getMaterialId()));
    }

    @PostMapping("/analyze/report")
    @Operation(summary = "Analyze report summary")
    @PreAuthorize("@ss.hasPermission('project:ai:analyze')")
    public CommonResult<ProjectAiResultRespVO> analyzeReport(@Valid @RequestBody ProjectAiAnalyzeReportReqVO reqVO) {
        return success(projectAiAnalysisService.analyzeReport(reqVO.getReportCode(), reqVO.getTriggerReason()));
    }

    @PostMapping("/feedback")
    @Operation(summary = "Submit AI analysis feedback")
    @PreAuthorize("@ss.hasPermission('project:ai:feedback')")
    public CommonResult<Long> submitFeedback(@Valid @RequestBody ProjectAiFeedbackSubmitReqVO reqVO) {
        return success(projectAiFeedbackService.submitFeedback(getLoginUserId(), reqVO));
    }

    @GetMapping("/feedback/list")
    @Operation(summary = "List AI analysis feedback")
    @Parameter(name = "resultId", description = "AI result ID", required = true)
    public CommonResult<List<ProjectAiFeedbackRespVO>> getFeedbackList(@RequestParam("resultId") Long resultId) {
        return success(projectAiFeedbackService.getFeedbackList(resultId));
    }

}
