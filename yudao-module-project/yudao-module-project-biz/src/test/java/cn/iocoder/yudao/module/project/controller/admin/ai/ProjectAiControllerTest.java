package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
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
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiAnalysisService;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiFeedbackService;
import cn.iocoder.yudao.module.project.service.ai.vector.ProjectKnowledgeIngestionService;
import cn.iocoder.yudao.module.project.service.ai.vector.ProjectKnowledgeRetrievalService;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectKnowledgeRebuildResultDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;

import javax.validation.Validation;
import javax.validation.Validator;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiController projectAiController;

    @Mock
    private ProjectAiAnalysisService projectAiAnalysisService;
    @Mock
    private ProjectAiFeedbackService projectAiFeedbackService;
    @Mock
    private ProjectKnowledgeIngestionService projectKnowledgeIngestionService;
    @Mock
    private ProjectKnowledgeRetrievalService projectKnowledgeRetrievalService;

    @Test
    void testRetrieveKnowledge() {
        ProjectAiKnowledgeRetrieveReqVO reqVO = new ProjectAiKnowledgeRetrieveReqVO()
                .setQuery("quality issue")
                .setProjectIds(Arrays.asList(1001L, 1002L))
                .setLimit(5);
        ProjectAiVectorSearchRespDTO evidence = new ProjectAiVectorSearchRespDTO()
                .setId(31L)
                .setProjectId(1002L)
                .setContent("authorized evidence")
                .setSimilarity(0.91D);
        when(projectKnowledgeRetrievalService.retrieve(
                eq("quality issue"), eq(Arrays.asList(1001L, 1002L)), eq(5)))
                .thenReturn(Collections.singletonList(evidence));

        CommonResult<List<ProjectAiVectorSearchRespDTO>> result = projectAiController.retrieveKnowledge(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Collections.singletonList(evidence), result.getData());
        verify(projectKnowledgeRetrievalService).retrieve(
                eq("quality issue"), eq(Arrays.asList(1001L, 1002L)), eq(5));
    }

    @Test
    void testRetrieveKnowledgeRequestValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        ProjectAiKnowledgeRetrieveReqVO valid = new ProjectAiKnowledgeRetrieveReqVO()
                .setQuery("quality issue")
                .setProjectIds(Collections.singletonList(1001L));

        assertTrue(validator.validate(valid).isEmpty());
        assertTrue(validator.validate(valid.setQuery(" ")).stream()
                .anyMatch(violation -> "query".equals(violation.getPropertyPath().toString())));
        assertTrue(validator.validate(valid.setQuery(String.join("", Collections.nCopies(2001, "q")))).stream()
                .anyMatch(violation -> "query".equals(violation.getPropertyPath().toString())));
        valid.setQuery("quality issue");
        assertTrue(validator.validate(valid.setProjectIds(Collections.emptyList())).stream()
                .anyMatch(violation -> "projectIds".equals(violation.getPropertyPath().toString())));
        assertTrue(validator.validate(valid.setProjectIds(Collections.nCopies(101, 1001L))).stream()
                .anyMatch(violation -> "projectIds".equals(violation.getPropertyPath().toString())));
        assertTrue(validator.validate(valid.setProjectIds(Arrays.asList(1001L, null))).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().startsWith("projectIds")));
        assertTrue(validator.validate(valid.setProjectIds(Arrays.asList(1001L, 0L))).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().startsWith("projectIds")));
        assertTrue(validator.validate(valid.setProjectIds(Arrays.asList(1001L, -1L))).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().startsWith("projectIds")));
        valid.setProjectIds(Collections.singletonList(1001L));
        assertTrue(validator.validate(valid.setLimit(0)).stream()
                .anyMatch(violation -> "limit".equals(violation.getPropertyPath().toString())));
        assertTrue(validator.validate(valid.setLimit(51)).stream()
                .anyMatch(violation -> "limit".equals(violation.getPropertyPath().toString())));
        assertTrue(validator.validate(valid.setLimit(50)).isEmpty());
    }

    @Test
    void testRetrieveKnowledgeEndpointContract() throws Exception {
        Method method = ProjectAiController.class.getMethod(
                "retrieveKnowledge", ProjectAiKnowledgeRetrieveReqVO.class);
        PostMapping postMapping = method.getAnnotation(PostMapping.class);
        assertEquals("/knowledge/retrieve", postMapping.value()[0]);
        assertNull(method.getAnnotation(PreAuthorize.class));
    }

    @Test
    void testRebuildKnowledge() {
        ProjectKnowledgeRebuildResultDTO rebuildResult = new ProjectKnowledgeRebuildResultDTO()
                .setTotal(3).setSucceeded(2).setSkipped(1);
        when(projectKnowledgeIngestionService.rebuildProject(1001L)).thenReturn(rebuildResult);

        CommonResult<ProjectKnowledgeRebuildResultDTO> result = projectAiController.rebuildKnowledge(1001L);

        assertTrue(result.isSuccess());
        assertEquals(rebuildResult, result.getData());
        verify(projectKnowledgeIngestionService).rebuildProject(1001L);
    }

    @Test
    void testCreateTask() {
        ProjectAiTaskCreateReqVO reqVO = new ProjectAiTaskCreateReqVO()
                .setBizType("project")
                .setBizId(1001L)
                .setTriggerType("manual");
        when(projectAiAnalysisService.createTask(eq(reqVO))).thenReturn(10L);

        CommonResult<Long> result = projectAiController.createTask(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(10L, result.getData());
        verify(projectAiAnalysisService).createTask(eq(reqVO));
    }

    @Test
    void testGetTask() {
        ProjectAiTaskRespVO task = new ProjectAiTaskRespVO()
                .setId(10L)
                .setTaskNo("AI-project-1001-manual");
        when(projectAiAnalysisService.getTask(eq(10L))).thenReturn(task);

        CommonResult<ProjectAiTaskRespVO> result = projectAiController.getTask(10L);

        assertTrue(result.isSuccess());
        assertEquals("AI-project-1001-manual", result.getData().getTaskNo());
        verify(projectAiAnalysisService).getTask(eq(10L));
    }

    @Test
    void testGetLatestResult() {
        ProjectAiResultRespVO aiResult = new ProjectAiResultRespVO()
                .setId(20L)
                .setBizType("project")
                .setBizId(1001L)
                .setSummary("Latest project insight");
        when(projectAiAnalysisService.getLatestResult(eq("project"), eq(1001L))).thenReturn(aiResult);

        CommonResult<ProjectAiResultRespVO> result = projectAiController.getLatestResult("project", 1001L);

        assertTrue(result.isSuccess());
        assertEquals(20L, result.getData().getId());
        assertEquals("Latest project insight", result.getData().getSummary());
        verify(projectAiAnalysisService).getLatestResult(eq("project"), eq(1001L));
    }

    @Test
    void testGetTaskPage() {
        ProjectAiTaskPageReqVO pageReqVO = new ProjectAiTaskPageReqVO();
        pageReqVO.setBizType("cost_apply");
        pageReqVO.setBizId(2001L);
        pageReqVO.setTriggerType("cost_apply_review");
        pageReqVO.setStatus("success");
        pageReqVO.setCreateTime(new LocalDateTime[] {
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 7, 31, 23, 59)
        });
        ProjectAiAnalysisTaskDO task = ProjectAiAnalysisTaskDO.builder()
                .id(10L)
                .taskNo("AI-cost_apply-2001-cost_apply_review")
                .bizType("cost_apply")
                .bizId(2001L)
                .triggerType("cost_apply_review")
                .status("success")
                .errorMessage(null)
                .build();
        task.setCreateTime(LocalDateTime.of(2026, 7, 3, 9, 30));
        when(projectAiAnalysisService.getTaskPage(eq(pageReqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(task), 1L));

        CommonResult<PageResult<ProjectAiTaskRespVO>> result = projectAiController.getTaskPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        ProjectAiTaskRespVO respVO = result.getData().getList().get(0);
        assertEquals(10L, respVO.getId());
        assertEquals("AI-cost_apply-2001-cost_apply_review", respVO.getTaskNo());
        assertEquals("cost_apply", respVO.getBizType());
        assertEquals(2001L, respVO.getBizId());
        assertEquals("cost_apply_review", respVO.getTriggerType());
        assertEquals("success", respVO.getStatus());
        assertEquals(LocalDateTime.of(2026, 7, 3, 9, 30), respVO.getCreateTime());
        verify(projectAiAnalysisService).getTaskPage(eq(pageReqVO));
    }

    @Test
    void testGetResultPage() {
        ProjectAiResultPageReqVO pageReqVO = new ProjectAiResultPageReqVO();
        pageReqVO.setTaskId(10L);
        pageReqVO.setBizType("project");
        pageReqVO.setBizId(1001L);
        pageReqVO.setRiskLevel("high");
        pageReqVO.setCreateTime(new LocalDateTime[] {
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 7, 31, 23, 59)
        });
        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("riskScore", "0.9000");
        Map<String, Object> evidenceJson = new LinkedHashMap<>();
        evidenceJson.put("source", "project_base");
        ProjectAiAnalysisResultDO aiResult = ProjectAiAnalysisResultDO.builder()
                .id(20L)
                .taskId(10L)
                .bizType("project")
                .bizId(1001L)
                .riskLevel("high")
                .summary("Project has high operating risk")
                .resultJson(resultJson)
                .evidenceJson(evidenceJson)
                .modelName("rule-engine-v1")
                .build();
        aiResult.setCreateTime(LocalDateTime.of(2026, 7, 3, 10, 15));
        when(projectAiAnalysisService.getResultPage(eq(pageReqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(aiResult), 1L));

        CommonResult<PageResult<ProjectAiResultRespVO>> result = projectAiController.getResultPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        ProjectAiResultRespVO respVO = result.getData().getList().get(0);
        assertEquals(20L, respVO.getId());
        assertEquals(10L, respVO.getTaskId());
        assertEquals("project", respVO.getBizType());
        assertEquals(1001L, respVO.getBizId());
        assertEquals("high", respVO.getRiskLevel());
        assertEquals("Project has high operating risk", respVO.getSummary());
        assertEquals(resultJson, respVO.getResultJson());
        assertEquals(evidenceJson, respVO.getEvidenceJson());
        assertEquals("rule-engine-v1", respVO.getModelName());
        assertEquals(LocalDateTime.of(2026, 7, 3, 10, 15), respVO.getCreateTime());
        verify(projectAiAnalysisService).getResultPage(eq(pageReqVO));
    }

    @Test
    void testAnalyzeProject() {
        ProjectAiAnalyzeProjectReqVO reqVO = new ProjectAiAnalyzeProjectReqVO()
                .setProjectId(1001L)
                .setTriggerReason("manual");
        ProjectAiResultRespVO aiResult = new ProjectAiResultRespVO()
                .setId(20L)
                .setBizType("project")
                .setBizId(1001L)
                .setRiskLevel("high")
                .setSummary("Project has high operating risk");
        when(projectAiAnalysisService.analyzeProject(eq(1001L), eq("manual"))).thenReturn(aiResult);

        CommonResult<ProjectAiResultRespVO> result = projectAiController.analyzeProject(reqVO);

        assertTrue(result.isSuccess());
        assertEquals("high", result.getData().getRiskLevel());
        assertEquals("Project has high operating risk", result.getData().getSummary());
        verify(projectAiAnalysisService).analyzeProject(eq(1001L), eq("manual"));
    }

    @Test
    void testAnalyzeCostApply() {
        ProjectAiAnalyzeCostApplyReqVO reqVO = new ProjectAiAnalyzeCostApplyReqVO()
                .setCostApplyId(2001L);
        ProjectAiResultRespVO aiResult = new ProjectAiResultRespVO()
                .setId(40L)
                .setBizType("cost_apply")
                .setBizId(2001L)
                .setRiskLevel("high")
                .setSummary("Cost application has high amount risk");
        when(projectAiAnalysisService.analyzeCostApply(eq(2001L))).thenReturn(aiResult);

        CommonResult<ProjectAiResultRespVO> result = projectAiController.analyzeCostApply(reqVO);

        assertTrue(result.isSuccess());
        assertEquals("high", result.getData().getRiskLevel());
        assertEquals("Cost application has high amount risk", result.getData().getSummary());
        verify(projectAiAnalysisService).analyzeCostApply(eq(2001L));
    }

    @Test
    void testAnalyzeRequisition() {
        ProjectAiAnalyzeRequisitionReqVO reqVO = new ProjectAiAnalyzeRequisitionReqVO()
                .setRequisitionId(3001L);
        ProjectAiResultRespVO aiResult = new ProjectAiResultRespVO()
                .setId(60L)
                .setBizType("material_requisition")
                .setBizId(3001L)
                .setRiskLevel("high")
                .setSummary("Material requisition has stock or price risk");
        when(projectAiAnalysisService.analyzeMaterialRequisition(eq(3001L))).thenReturn(aiResult);

        CommonResult<ProjectAiResultRespVO> result = projectAiController.analyzeRequisition(reqVO);

        assertTrue(result.isSuccess());
        assertEquals("high", result.getData().getRiskLevel());
        assertEquals("Material requisition has stock or price risk", result.getData().getSummary());
        verify(projectAiAnalysisService).analyzeMaterialRequisition(eq(3001L));
    }

    @Test
    void testAnalyzeInventory() {
        ProjectAiAnalyzeInventoryReqVO reqVO = new ProjectAiAnalyzeInventoryReqVO()
                .setMaterialId(5001L);
        ProjectAiResultRespVO aiResult = new ProjectAiResultRespVO()
                .setId(80L)
                .setBizType("inventory")
                .setBizId(5001L)
                .setRiskLevel("high")
                .setSummary("Material inventory has low-stock risk");
        when(projectAiAnalysisService.analyzeInventory(eq(5001L))).thenReturn(aiResult);

        CommonResult<ProjectAiResultRespVO> result = projectAiController.analyzeInventory(reqVO);

        assertTrue(result.isSuccess());
        assertEquals("high", result.getData().getRiskLevel());
        assertEquals("Material inventory has low-stock risk", result.getData().getSummary());
        verify(projectAiAnalysisService).analyzeInventory(eq(5001L));
    }

    @Test
    void testAnalyzeReport() {
        ProjectAiAnalyzeReportReqVO reqVO = new ProjectAiAnalyzeReportReqVO()
                .setReportCode("expense")
                .setTriggerReason("manual");
        ProjectAiResultRespVO aiResult = new ProjectAiResultRespVO()
                .setId(90L)
                .setBizType("report")
                .setBizId(4L)
                .setRiskLevel("normal")
                .setSummary("Report expense generated 2 rows");
        when(projectAiAnalysisService.analyzeReport(eq("expense"), eq("manual"))).thenReturn(aiResult);

        CommonResult<ProjectAiResultRespVO> result = projectAiController.analyzeReport(reqVO);

        assertTrue(result.isSuccess());
        assertEquals("normal", result.getData().getRiskLevel());
        assertEquals("Report expense generated 2 rows", result.getData().getSummary());
        verify(projectAiAnalysisService).analyzeReport(eq("expense"), eq("manual"));
    }

    @Test
    void testSubmitFeedback_usesLoginUser() {
        Long loginUserId = 99L;
        ProjectAiFeedbackSubmitReqVO reqVO = new ProjectAiFeedbackSubmitReqVO()
                .setResultId(20L)
                .setFeedbackType("correct")
                .setFeedbackContent("Need more evidence");
        when(projectAiFeedbackService.submitFeedback(eq(loginUserId), eq(reqVO))).thenReturn(30L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<Long> result = projectAiController.submitFeedback(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(30L, result.getData());
            verify(projectAiFeedbackService).submitFeedback(eq(loginUserId), eq(reqVO));
        }
    }

    @Test
    void testGetFeedbackList() {
        ProjectAiFeedbackRespVO feedback = new ProjectAiFeedbackRespVO()
                .setId(30L)
                .setResultId(20L)
                .setFeedbackType("adopt")
                .setFeedbackUserId(99L);
        when(projectAiFeedbackService.getFeedbackList(eq(20L))).thenReturn(Collections.singletonList(feedback));

        CommonResult<List<ProjectAiFeedbackRespVO>> result = projectAiController.getFeedbackList(20L);

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().size());
        assertEquals(30L, result.getData().get(0).getId());
        assertEquals("adopt", result.getData().get(0).getFeedbackType());
        verify(projectAiFeedbackService).getFeedbackList(eq(20L));
    }

}
