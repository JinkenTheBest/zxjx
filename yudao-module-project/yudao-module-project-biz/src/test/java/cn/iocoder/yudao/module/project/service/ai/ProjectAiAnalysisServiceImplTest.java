package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExportResult;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExportService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectAiAnalysisServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiAnalysisServiceImpl projectAiAnalysisService;

    @Spy
    @InjectMocks
    private ProjectAiTaskLifecycleCoordinator taskLifecycleCoordinator;

    @Mock
    private ProjectAiAnalysisTaskMapper projectAiAnalysisTaskMapper;
    @Mock
    private ProjectAiAnalysisResultMapper projectAiAnalysisResultMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Mock
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Mock
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Mock
    private ProjectMaterialMapper projectMaterialMapper;
    @Mock
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Mock
    private ProjectReportExportService projectReportExportService;
    @Mock
    private ProjectAiRuleService projectAiRuleService;

    @Test
    void testCreateTask_reusesDeterministicTaskNo() {
        ProjectAiTaskCreateReqVO reqVO = new ProjectAiTaskCreateReqVO()
                .setBizType("project")
                .setBizId(1001L)
                .setTriggerType("manual");
        when(projectBaseMapper.selectByIdForUpdate(eq(1001L))).thenReturn(ProjectBaseDO.builder().id(1001L).build());
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-project-1001-manual")))
                .thenReturn(ProjectAiAnalysisTaskDO.builder().id(88L).build());

        Long taskId = projectAiAnalysisService.createTask(reqVO);

        assertEquals(88L, taskId);
        verify(projectAiAnalysisTaskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void testCreateTask_projectLocksProjectRowBeforeCreatingTask() {
        ProjectAiTaskCreateReqVO reqVO = new ProjectAiTaskCreateReqVO()
                .setBizType("project")
                .setBizId(1001L)
                .setTriggerType("manual");
        when(projectBaseMapper.selectByIdForUpdate(eq(1001L)))
                .thenReturn(ProjectBaseDO.builder().id(1001L).build());
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-project-1001-manual"))).thenReturn(null);
        doAnswer(invocation -> {
            invocation.getArgument(0, ProjectAiAnalysisTaskDO.class).setId(99L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));

        assertEquals(99L, projectAiAnalysisService.createTask(reqVO));

        verify(projectBaseMapper).selectByIdForUpdate(eq(1001L));
        verify(projectBaseMapper, never()).selectById(eq(1001L));
    }

    @Test
    void testCreateTask_insertsPendingTask() {
        ProjectAiTaskCreateReqVO reqVO = new ProjectAiTaskCreateReqVO()
                .setBizType("cost_apply")
                .setBizId(2001L)
                .setTriggerType("submit");
        when(projectCostApplyMapper.selectById(eq(2001L))).thenReturn(ProjectCostApplyDO.builder().id(2001L).build());
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(99L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));

        Long taskId = projectAiAnalysisService.createTask(reqVO);

        assertEquals(99L, taskId);
        ArgumentCaptor<ProjectAiAnalysisTaskDO> captor = ArgumentCaptor.forClass(ProjectAiAnalysisTaskDO.class);
        verify(projectAiAnalysisTaskMapper).insert(captor.capture());
        assertEquals("AI-cost_apply-2001-submit", captor.getValue().getTaskNo());
        assertEquals(ProjectAiTaskStatusEnum.PENDING.getStatus(), captor.getValue().getStatus());
        assertNull(captor.getValue().getErrorMessage());
        verify(projectCostApplyMapper).selectById(eq(2001L));
        verify(projectBaseMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    void testCreateTask_targetResourceNotVisible() {
        ProjectAiTaskCreateReqVO reqVO = new ProjectAiTaskCreateReqVO()
                .setBizType("project")
                .setBizId(1001L)
                .setTriggerType("manual");

        assertServiceException(() -> projectAiAnalysisService.createTask(reqVO), PROJECT_NOT_EXISTS);
        verify(projectAiAnalysisTaskMapper, never()).selectByTaskNo(any());
        verify(projectAiAnalysisTaskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void testGetTaskPage_delegatesToMapperWithFilters() {
        ProjectAiTaskPageReqVO pageReqVO = new ProjectAiTaskPageReqVO();
        pageReqVO.setBizType("cost_apply");
        pageReqVO.setBizId(2001L);
        pageReqVO.setTriggerType("cost_apply_review");
        pageReqVO.setStatus(ProjectAiTaskStatusEnum.SUCCESS.getStatus());
        pageReqVO.setCreateTime(new LocalDateTime[] {
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 7, 31, 23, 59)
        });
        PageResult<ProjectAiAnalysisTaskDO> pageResult = new PageResult<>(Collections.singletonList(
                ProjectAiAnalysisTaskDO.builder()
                        .id(10L)
                        .taskNo("AI-cost_apply-2001-cost_apply_review")
                        .build()), 1L);
        when(projectAiAnalysisTaskMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectAiAnalysisTaskDO> result = projectAiAnalysisService.getTaskPage(pageReqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(10L, result.getList().get(0).getId());
        verify(projectAiAnalysisTaskMapper).selectPage(eq(pageReqVO));
    }

    @Test
    void testGetResultPage_delegatesToMapperWithFilters() {
        ProjectAiResultPageReqVO pageReqVO = new ProjectAiResultPageReqVO();
        pageReqVO.setTaskId(10L);
        pageReqVO.setBizType("project");
        pageReqVO.setBizId(1001L);
        pageReqVO.setRiskLevel("high");
        pageReqVO.setCreateTime(new LocalDateTime[] {
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 7, 31, 23, 59)
        });
        PageResult<ProjectAiAnalysisResultDO> pageResult = new PageResult<>(Collections.singletonList(
                ProjectAiAnalysisResultDO.builder()
                        .id(20L)
                        .taskId(10L)
                        .summary("Project has high operating risk")
                        .build()), 1L);
        when(projectAiAnalysisResultMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectAiAnalysisResultDO> result = projectAiAnalysisService.getResultPage(pageReqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(20L, result.getList().get(0).getId());
        verify(projectAiAnalysisResultMapper).selectPage(eq(pageReqVO));
    }

    @Test
    void testCompleteTask_successRecordsStructuredResultAndMarksTaskSuccess() {
        Long taskId = 10L;
        ProjectAiAnalysisTaskDO task = ProjectAiAnalysisTaskDO.builder()
                .id(taskId)
                .bizType("project")
                .bizId(1001L)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build();
        when(projectAiAnalysisTaskMapper.selectById(eq(taskId))).thenReturn(task);
        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("riskScore", "0.8600");
        Map<String, Object> evidenceJson = new LinkedHashMap<>();
        evidenceJson.put("source", "dashboard");
        ProjectAiAnalysisCompleteReqVO reqVO = new ProjectAiAnalysisCompleteReqVO()
                .setRiskLevel("high")
                .setSummary("Cost risk is high")
                .setResultJson(resultJson)
                .setEvidenceJson(evidenceJson)
                .setModelName("rule-engine-v1");
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(20L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        Long resultId = projectAiAnalysisService.completeTask(taskId, reqVO);

        assertEquals(20L, resultId);
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        assertEquals(taskId, resultCaptor.getValue().getTaskId());
        assertEquals("project", resultCaptor.getValue().getBizType());
        assertEquals(1001L, resultCaptor.getValue().getBizId());
        assertEquals("high", resultCaptor.getValue().getRiskLevel());
        assertEquals("Cost risk is high", resultCaptor.getValue().getSummary());
        assertEquals(resultJson, resultCaptor.getValue().getResultJson());
        assertEquals(evidenceJson, resultCaptor.getValue().getEvidenceJson());
        assertEquals("rule-engine-v1", resultCaptor.getValue().getModelName());
        ArgumentCaptor<ProjectAiAnalysisTaskDO> taskCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisTaskDO.class);
        verify(projectAiAnalysisTaskMapper).updateById(taskCaptor.capture());
        assertEquals(ProjectAiTaskStatusEnum.SUCCESS.getStatus(), taskCaptor.getValue().getStatus());
        assertNull(taskCaptor.getValue().getErrorMessage());
    }

    @Test
    void testCompleteTask_reusesExistingResultWhenTaskAlreadySuccess() {
        Long taskId = 10L;
        when(projectAiAnalysisTaskMapper.selectById(eq(taskId))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(taskId)
                .status(ProjectAiTaskStatusEnum.SUCCESS.getStatus())
                .build());
        when(projectAiAnalysisResultMapper.selectListByTaskId(eq(taskId))).thenReturn(Collections.singletonList(
                ProjectAiAnalysisResultDO.builder().id(20L).summary("existing").build()));

        Long resultId = projectAiAnalysisService.completeTask(taskId, new ProjectAiAnalysisCompleteReqVO()
                .setRiskLevel("low")
                .setSummary("ignored"));

        assertEquals(20L, resultId);
        verify(projectAiAnalysisResultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
        verify(projectAiAnalysisTaskMapper, never()).updateById(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void testCompleteTask_notExists() {
        assertServiceException(() -> projectAiAnalysisService.completeTask(10L, new ProjectAiAnalysisCompleteReqVO()),
                AI_TASK_NOT_EXISTS);
    }

    @Test
    void testCompleteTask_statusInvalid() {
        Long taskId = 10L;
        when(projectAiAnalysisTaskMapper.selectById(eq(taskId))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(taskId)
                .status(ProjectAiTaskStatusEnum.FAILED.getStatus())
                .build());

        assertServiceException(() -> projectAiAnalysisService.completeTask(taskId, new ProjectAiAnalysisCompleteReqVO()),
                AI_TASK_STATUS_INVALID);
    }

    @Test
    void testMarkTaskFailed_recordsErrorAndDoesNotInsertResult() {
        Long taskId = 10L;
        when(projectAiAnalysisTaskMapper.selectById(eq(taskId))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(taskId)
                .status(ProjectAiTaskStatusEnum.RUNNING.getStatus())
                .build());

        projectAiAnalysisService.markTaskFailed(taskId, "llm timeout");

        ArgumentCaptor<ProjectAiAnalysisTaskDO> captor = ArgumentCaptor.forClass(ProjectAiAnalysisTaskDO.class);
        verify(projectAiAnalysisTaskMapper).updateById(captor.capture());
        assertEquals(ProjectAiTaskStatusEnum.FAILED.getStatus(), captor.getValue().getStatus());
        assertEquals("llm timeout", captor.getValue().getErrorMessage());
        verify(projectAiAnalysisResultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
    }

    @Test
    void testGetLatestResult_returnsNewestResult() {
        when(projectAiAnalysisResultMapper.selectListByBiz(eq("project"), eq(1001L))).thenReturn(Collections.singletonList(
                ProjectAiAnalysisResultDO.builder()
                        .id(20L)
                        .taskId(10L)
                        .bizType("project")
                        .bizId(1001L)
                        .riskLevel("medium")
                        .summary("Latest project insight")
                        .modelName("rule-engine-v1")
                        .build()));

        ProjectAiResultRespVO result = projectAiAnalysisService.getLatestResult("project", 1001L);

        assertEquals(20L, result.getId());
        assertEquals(10L, result.getTaskId());
        assertEquals("project", result.getBizType());
        assertEquals(1001L, result.getBizId());
        assertEquals("medium", result.getRiskLevel());
        assertEquals("Latest project insight", result.getSummary());
        assertEquals("rule-engine-v1", result.getModelName());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeProject_createsStructuredResultFromProjectFacts() {
        Long projectId = 1001L;
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(projectId)
                .projectCode("PJ-001")
                .projectName("Pump Station Repair")
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .contractAmount(new BigDecimal("1000.00"))
                .receivedAmount(new BigDecimal("200.00"))
                .totalCostAmount(new BigDecimal("960.00"))
                .profitAmount(new BigDecimal("40.00"))
                .profitRate(new BigDecimal("0.0400"))
                .progressPercent(new BigDecimal("70.0000"))
                .planFinishDate(LocalDate.now().minusDays(2))
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(projectId))).thenReturn(project);
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-project-1001-project_summary_manual"))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(10L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(10L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(10L)
                .bizType("project")
                .bizId(projectId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(20L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeProject(projectId, "manual");

        assertEquals(20L, result.getId());
        assertEquals(10L, result.getTaskId());
        assertEquals("project", result.getBizType());
        assertEquals(projectId, result.getBizId());
        assertEquals("high", result.getRiskLevel());
        assertEquals("rule-engine-v1", result.getModelName());
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> resultJson = resultCaptor.getValue().getResultJson();
        assertEquals("0.9600", ((Map<String, Object>) resultJson.get("metrics")).get("totalCostRate").toString());
        assertEquals("0.2000", ((Map<String, Object>) resultJson.get("metrics")).get("receivedRate").toString());
        assertFalse(((List<Map<String, Object>>) resultJson.get("findings")).isEmpty());
        assertFalse(((List<String>) resultJson.get("suggestions")).isEmpty());
        Map<String, Object> evidenceJson = resultCaptor.getValue().getEvidenceJson();
        assertEquals("PJ-001", evidenceJson.get("projectCode"));
        assertEquals(new BigDecimal("1000.00"), evidenceJson.get("contractAmount"));
        assertEquals(new BigDecimal("960.00"), evidenceJson.get("totalCostAmount"));
        assertEquals(new BigDecimal("70.0000"), evidenceJson.get("progressPercent"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeProject_usesEnabledThresholdRuleConfig() {
        Long projectId = 1002L;
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(projectId)
                .projectCode("PJ-002")
                .projectName("Lathe Repair")
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .contractAmount(new BigDecimal("1000.00"))
                .receivedAmount(new BigDecimal("100.00"))
                .totalCostAmount(new BigDecimal("900.00"))
                .profitAmount(new BigDecimal("100.00"))
                .profitRate(new BigDecimal("0.1000"))
                .progressPercent(new BigDecimal("10.0000"))
                .planFinishDate(LocalDate.now().plusDays(5))
                .build();
        Map<String, Object> ruleConfig = new LinkedHashMap<>();
        ruleConfig.put("totalCostRateHighThreshold", "0.9000");
        ProjectAiRuleDefDO thresholdRule = ProjectAiRuleDefDO.builder()
                .id(9003L)
                .ruleCode("project_cost_rate_custom")
                .ruleName("Custom project cost-rate threshold")
                .bizObject("project")
                .analysisType("project_risk")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .enabled(true)
                .sortNo(1)
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(projectId))).thenReturn(project);
        when(projectAiRuleService.getEnabledRules(eq("project"), eq("project_risk")))
                .thenReturn(Collections.singletonList(thresholdRule));
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-project-1002-project_summary_manual"))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(11L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(11L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(11L)
                .bizType("project")
                .bizId(projectId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(21L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeProject(projectId, "manual");

        assertEquals("high", result.getRiskLevel());
        verify(projectAiRuleService).getEnabledRules(eq("project"), eq("project_risk"));
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> resultJson = resultCaptor.getValue().getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");
        assertEquals("0.9000", metrics.get("totalCostRate").toString());
        List<Map<String, Object>> findings = (List<Map<String, Object>>) resultJson.get("findings");
        assertEquals("project_cost_rate_high", findings.get(0).get("type"));
        assertEquals("high", findings.get(0).get("riskLevel"));
        List<Map<String, Object>> appliedRules = (List<Map<String, Object>>) resultJson.get("appliedRules");
        assertEquals(1, appliedRules.size());
        assertEquals("project_cost_rate_custom", appliedRules.get(0).get("ruleCode"));
        assertEquals("0.9000", appliedRules.get(0).get("totalCostRateHighThreshold").toString());
        assertEquals(appliedRules, resultCaptor.getValue().getEvidenceJson().get("appliedRules"));
    }

    @Test
    void testAnalyzeProject_notExists() {
        assertServiceException(() -> projectAiAnalysisService.analyzeProject(1001L, "manual"), PROJECT_NOT_EXISTS);
        verify(projectAiAnalysisTaskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
        verify(projectAiAnalysisResultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeCostApply_createsStructuredResultAndUpdatesRiskLevel() {
        Long costApplyId = 2001L;
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(costApplyId)
                .applyNo("CA-001")
                .projectId(1001L)
                .costType("outsourcing")
                .amount(new BigDecimal("200.00"))
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(1001L)
                .projectCode("PJ-001")
                .contractAmount(new BigDecimal("1000.00"))
                .totalCostAmount(new BigDecimal("850.00"))
                .build();
        when(projectCostApplyMapper.selectById(eq(costApplyId))).thenReturn(costApply);
        when(projectBaseMapper.selectById(eq(1001L))).thenReturn(project);
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-cost_apply-2001-cost_apply_review")))
                .thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(30L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(30L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(30L)
                .bizType("cost_apply")
                .bizId(costApplyId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(40L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeCostApply(costApplyId);

        assertEquals(40L, result.getId());
        assertEquals(30L, result.getTaskId());
        assertEquals("cost_apply", result.getBizType());
        assertEquals(costApplyId, result.getBizId());
        assertEquals("high", result.getRiskLevel());
        assertEquals("rule-engine-v1", result.getModelName());
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> metrics = (Map<String, Object>) resultCaptor.getValue().getResultJson().get("metrics");
        assertEquals(new BigDecimal("200.00"), metrics.get("applyAmount"));
        assertEquals("0.2000", metrics.get("applyAmountRate").toString());
        assertEquals(new BigDecimal("150.00"), metrics.get("remainingBudget"));
        assertFalse(((List<Map<String, Object>>) resultCaptor.getValue().getResultJson().get("findings")).isEmpty());
        Map<String, Object> evidenceJson = resultCaptor.getValue().getEvidenceJson();
        assertEquals("CA-001", evidenceJson.get("applyNo"));
        assertEquals("PJ-001", evidenceJson.get("projectCode"));
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeCostApply_usesEnabledThresholdRuleConfig() {
        Long costApplyId = 2002L;
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(costApplyId)
                .applyNo("CA-002")
                .projectId(1002L)
                .costType("outsourcing")
                .amount(new BigDecimal("120.00"))
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(1002L)
                .projectCode("PJ-002")
                .contractAmount(new BigDecimal("1000.00"))
                .totalCostAmount(new BigDecimal("100.00"))
                .build();
        Map<String, Object> ruleConfig = new LinkedHashMap<>();
        ruleConfig.put("applyAmountRateMediumThreshold", "0.0500");
        ruleConfig.put("applyAmountRateHighThreshold", "0.1000");
        ProjectAiRuleDefDO thresholdRule = ProjectAiRuleDefDO.builder()
                .id(9001L)
                .ruleCode("cost_apply_amount_custom")
                .ruleName("Custom cost amount threshold")
                .bizObject("cost_apply")
                .analysisType("cost_apply_risk")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .enabled(true)
                .sortNo(1)
                .build();
        when(projectCostApplyMapper.selectById(eq(costApplyId))).thenReturn(costApply);
        when(projectBaseMapper.selectById(eq(1002L))).thenReturn(project);
        when(projectAiRuleService.getEnabledRules(eq("cost_apply"), eq("cost_apply_risk")))
                .thenReturn(Collections.singletonList(thresholdRule));
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-cost_apply-2002-cost_apply_review")))
                .thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(130L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(130L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(130L)
                .bizType("cost_apply")
                .bizId(costApplyId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(140L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeCostApply(costApplyId);

        assertEquals("high", result.getRiskLevel());
        verify(projectAiRuleService).getEnabledRules(eq("cost_apply"), eq("cost_apply_risk"));
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> resultJson = resultCaptor.getValue().getResultJson();
        List<Map<String, Object>> findings = (List<Map<String, Object>>) resultJson.get("findings");
        assertEquals("cost_apply_amount_high", findings.get(0).get("type"));
        assertEquals("high", findings.get(0).get("riskLevel"));
        List<Map<String, Object>> appliedRules = (List<Map<String, Object>>) resultJson.get("appliedRules");
        assertEquals(1, appliedRules.size());
        assertEquals("cost_apply_amount_custom", appliedRules.get(0).get("ruleCode"));
        assertEquals("0.1000", appliedRules.get(0).get("applyAmountRateHighThreshold").toString());
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
    }

    @Test
    void testAnalyzeCostApply_notExists() {
        assertServiceException(() -> projectAiAnalysisService.analyzeCostApply(2001L), COST_APPLY_NOT_EXISTS);
        verify(projectAiAnalysisTaskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
        verify(projectAiAnalysisResultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeMaterialRequisition_createsStructuredResultAndUpdatesRiskLevel() {
        Long requisitionId = 3001L;
        Long projectId = 1001L;
        Long materialId = 5001L;
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(requisitionId)
                .requisitionNo("MR-001")
                .projectId(projectId)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(1L)
                .requisitionId(requisitionId)
                .materialId(materialId)
                .qty(new BigDecimal("12.0000"))
                .unitPrice(new BigDecimal("20.00"))
                .amount(new BigDecimal("240.00"))
                .build();
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .id(materialId)
                .materialCode("M-001")
                .materialName("Hydraulic Oil")
                .availableStock(new BigDecimal("5.0000"))
                .referencePrice(new BigDecimal("15.00"))
                .build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(projectId)
                .projectCode("PJ-001")
                .projectName("Pump Station Repair")
                .build();
        when(projectMaterialRequisitionMapper.selectById(eq(requisitionId))).thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(requisitionId)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(materialId))).thenReturn(material);
        when(projectBaseMapper.selectById(eq(projectId))).thenReturn(project);
        when(projectAiAnalysisTaskMapper.selectByTaskNo(
                eq("AI-material_requisition-3001-material_requisition_review"))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(50L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(50L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(50L)
                .bizType("material_requisition")
                .bizId(requisitionId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(60L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeMaterialRequisition(requisitionId);

        assertEquals(60L, result.getId());
        assertEquals(50L, result.getTaskId());
        assertEquals("material_requisition", result.getBizType());
        assertEquals(requisitionId, result.getBizId());
        assertEquals("high", result.getRiskLevel());
        assertEquals("rule-engine-v1", result.getModelName());
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> resultJson = resultCaptor.getValue().getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");
        assertEquals(new BigDecimal("240.00"), metrics.get("totalAmount"));
        assertEquals(1, metrics.get("itemCount"));
        assertEquals(1, metrics.get("shortageItemCount"));
        assertEquals(1, metrics.get("overReferencePriceItemCount"));
        assertFalse(((List<Map<String, Object>>) resultJson.get("findings")).isEmpty());
        assertFalse(((List<String>) resultJson.get("suggestions")).isEmpty());
        Map<String, Object> evidenceJson = resultCaptor.getValue().getEvidenceJson();
        assertEquals("MR-001", evidenceJson.get("requisitionNo"));
        assertEquals("PJ-001", evidenceJson.get("projectCode"));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    void testAnalyzeMaterialRequisition_notExists() {
        assertServiceException(() -> projectAiAnalysisService.analyzeMaterialRequisition(3001L),
                MATERIAL_REQUISITION_NOT_EXISTS);
        verify(projectAiAnalysisTaskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
        verify(projectAiAnalysisResultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeMaterialRequisition_usesEnabledThresholdRuleConfig() {
        Long requisitionId = 3002L;
        Long projectId = 1002L;
        Long materialId = 5002L;
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(requisitionId)
                .requisitionNo("MR-002")
                .projectId(projectId)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(2L)
                .requisitionId(requisitionId)
                .materialId(materialId)
                .qty(new BigDecimal("3.0000"))
                .unitPrice(new BigDecimal("110.00"))
                .amount(new BigDecimal("330.00"))
                .build();
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .id(materialId)
                .materialCode("M-002")
                .materialName("Bearing")
                .availableStock(new BigDecimal("20.0000"))
                .referencePrice(new BigDecimal("100.00"))
                .build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(projectId)
                .projectCode("PJ-002")
                .projectName("Bearing Replacement")
                .build();
        Map<String, Object> ruleConfig = new LinkedHashMap<>();
        ruleConfig.put("referencePriceRateMediumThreshold", "1.0500");
        ProjectAiRuleDefDO thresholdRule = ProjectAiRuleDefDO.builder()
                .id(9002L)
                .ruleCode("material_price_custom")
                .ruleName("Custom material price threshold")
                .bizObject("material_requisition")
                .analysisType("material_requisition_risk")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .enabled(true)
                .sortNo(1)
                .build();
        when(projectMaterialRequisitionMapper.selectById(eq(requisitionId))).thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(requisitionId)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(materialId))).thenReturn(material);
        when(projectBaseMapper.selectById(eq(projectId))).thenReturn(project);
        when(projectAiRuleService.getEnabledRules(eq("material_requisition"), eq("material_requisition_risk")))
                .thenReturn(Collections.singletonList(thresholdRule));
        when(projectAiAnalysisTaskMapper.selectByTaskNo(
                eq("AI-material_requisition-3002-material_requisition_review"))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(51L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(51L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(51L)
                .bizType("material_requisition")
                .bizId(requisitionId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(61L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeMaterialRequisition(requisitionId);

        assertEquals("medium", result.getRiskLevel());
        verify(projectAiRuleService).getEnabledRules(eq("material_requisition"), eq("material_requisition_risk"));
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> resultJson = resultCaptor.getValue().getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");
        assertEquals(1, metrics.get("overReferencePriceItemCount"));
        List<Map<String, Object>> findings = (List<Map<String, Object>>) resultJson.get("findings");
        assertEquals("material_requisition_price_high", findings.get(0).get("type"));
        assertEquals("medium", findings.get(0).get("riskLevel"));
        List<Map<String, Object>> appliedRules = (List<Map<String, Object>>) resultJson.get("appliedRules");
        assertEquals(1, appliedRules.size());
        assertEquals("material_price_custom", appliedRules.get(0).get("ruleCode"));
        assertEquals("1.0500", appliedRules.get(0).get("referencePriceRateMediumThreshold").toString());
        assertEquals(appliedRules, resultCaptor.getValue().getEvidenceJson().get("appliedRules"));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeInventory_createsStructuredResultWithoutUpdatingBusinessMaterial() {
        Long materialId = 5001L;
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .id(materialId)
                .materialCode("M-001")
                .materialName("Hydraulic Oil")
                .safeStock(new BigDecimal("10.0000"))
                .currentStock(new BigDecimal("3.0000"))
                .availableStock(new BigDecimal("3.0000"))
                .referencePrice(new BigDecimal("15.00"))
                .build();
        ProjectStockLedgerDO firstLedger = ProjectStockLedgerDO.builder()
                .id(1L)
                .materialId(materialId)
                .changeQty(new BigDecimal("-2.0000"))
                .build();
        firstLedger.setCreateTime(LocalDateTime.now().minusDays(2));
        ProjectStockLedgerDO secondLedger = ProjectStockLedgerDO.builder()
                .id(2L)
                .materialId(materialId)
                .changeQty(new BigDecimal("-3.0000"))
                .build();
        secondLedger.setCreateTime(LocalDateTime.now().minusDays(5));
        ProjectStockLedgerDO oldLedger = ProjectStockLedgerDO.builder()
                .id(3L)
                .materialId(materialId)
                .changeQty(new BigDecimal("-8.0000"))
                .build();
        oldLedger.setCreateTime(LocalDateTime.now().minusDays(40));
        when(projectMaterialMapper.selectById(eq(materialId))).thenReturn(material);
        when(projectStockLedgerMapper.selectListByMaterialId(eq(materialId)))
                .thenReturn(Arrays.asList(firstLedger, secondLedger, oldLedger));
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-inventory-5001-inventory_warning"))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(70L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(70L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(70L)
                .bizType("inventory")
                .bizId(materialId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(80L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeInventory(materialId);

        assertEquals(80L, result.getId());
        assertEquals(70L, result.getTaskId());
        assertEquals("inventory", result.getBizType());
        assertEquals(materialId, result.getBizId());
        assertEquals("high", result.getRiskLevel());
        assertEquals("rule-engine-v1", result.getModelName());
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> metrics = (Map<String, Object>) resultCaptor.getValue().getResultJson().get("metrics");
        assertEquals(new BigDecimal("10.0000"), metrics.get("safeStock"));
        assertEquals(new BigDecimal("3.0000"), metrics.get("availableStock"));
        assertEquals(new BigDecimal("7.0000"), metrics.get("safeStockGap"));
        assertEquals(2, metrics.get("recentOutboundCount"));
        assertEquals(new BigDecimal("5.0000"), metrics.get("recentOutboundQty"));
        assertFalse(((List<Map<String, Object>>) resultCaptor.getValue().getResultJson().get("findings")).isEmpty());
        Map<String, Object> evidenceJson = resultCaptor.getValue().getEvidenceJson();
        assertEquals("M-001", evidenceJson.get("materialCode"));
        assertEquals(new BigDecimal("10.0000"), evidenceJson.get("safeStock"));
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeInventory_usesEnabledThresholdRuleConfig() {
        Long materialId = 5002L;
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .id(materialId)
                .materialCode("M-002")
                .materialName("Bearing")
                .safeStock(new BigDecimal("5.0000"))
                .currentStock(new BigDecimal("20.0000"))
                .availableStock(new BigDecimal("20.0000"))
                .build();
        ProjectStockLedgerDO ledger = ProjectStockLedgerDO.builder()
                .id(4L)
                .materialId(materialId)
                .changeQty(new BigDecimal("-1.0000"))
                .build();
        ledger.setCreateTime(LocalDateTime.now().minusDays(1));
        Map<String, Object> ruleConfig = new LinkedHashMap<>();
        ruleConfig.put("frequentOutboundCountThreshold", "1");
        ProjectAiRuleDefDO thresholdRule = ProjectAiRuleDefDO.builder()
                .id(9004L)
                .ruleCode("inventory_outbound_custom")
                .ruleName("Custom inventory outbound threshold")
                .bizObject("inventory")
                .analysisType("inventory_warning")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .enabled(true)
                .sortNo(1)
                .build();
        when(projectMaterialMapper.selectById(eq(materialId))).thenReturn(material);
        when(projectStockLedgerMapper.selectListByMaterialId(eq(materialId)))
                .thenReturn(Collections.singletonList(ledger));
        when(projectAiRuleService.getEnabledRules(eq("inventory"), eq("inventory_warning")))
                .thenReturn(Collections.singletonList(thresholdRule));
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-inventory-5002-inventory_warning"))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(71L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(71L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(71L)
                .bizType("inventory")
                .bizId(materialId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(81L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeInventory(materialId);

        assertEquals("medium", result.getRiskLevel());
        verify(projectAiRuleService).getEnabledRules(eq("inventory"), eq("inventory_warning"));
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> resultJson = resultCaptor.getValue().getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");
        assertEquals(1, metrics.get("recentOutboundCount"));
        assertEquals("1.0000", metrics.get("frequentOutboundCountThreshold").toString());
        List<Map<String, Object>> findings = (List<Map<String, Object>>) resultJson.get("findings");
        assertEquals("inventory_frequent_outbound", findings.get(0).get("type"));
        assertEquals("medium", findings.get(0).get("riskLevel"));
        List<Map<String, Object>> appliedRules = (List<Map<String, Object>>) resultJson.get("appliedRules");
        assertEquals(1, appliedRules.size());
        assertEquals("inventory_outbound_custom", appliedRules.get(0).get("ruleCode"));
        assertEquals("1.0000", appliedRules.get(0).get("frequentOutboundCountThreshold").toString());
        assertEquals(appliedRules, resultCaptor.getValue().getEvidenceJson().get("appliedRules"));
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
    }

    @Test
    void testAnalyzeInventory_zeroFrequentOutboundThresholdFailsLoudly() {
        Long materialId = 5003L;
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .id(materialId)
                .materialCode("M-003")
                .materialName("Valve")
                .safeStock(new BigDecimal("5.0000"))
                .currentStock(new BigDecimal("20.0000"))
                .availableStock(new BigDecimal("20.0000"))
                .build();
        Map<String, Object> ruleConfig = new LinkedHashMap<>();
        ruleConfig.put("frequentOutboundCountThreshold", "0");
        ProjectAiRuleDefDO thresholdRule = ProjectAiRuleDefDO.builder()
                .id(9005L)
                .ruleCode("inventory_outbound_zero")
                .ruleName("Invalid inventory outbound threshold")
                .bizObject("inventory")
                .analysisType("inventory_warning")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .enabled(true)
                .sortNo(1)
                .build();
        when(projectMaterialMapper.selectById(eq(materialId))).thenReturn(material);
        when(projectStockLedgerMapper.selectListByMaterialId(eq(materialId)))
                .thenReturn(Collections.emptyList());
        when(projectAiRuleService.getEnabledRules(eq("inventory"), eq("inventory_warning")))
                .thenReturn(Collections.singletonList(thresholdRule));
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-inventory-5003-inventory_warning"))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(72L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(72L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(72L)
                .bizType("inventory")
                .bizId(materialId)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> projectAiAnalysisService.analyzeInventory(materialId));

        assertEquals("Invalid AI threshold rule config: inventory_outbound_zero.frequentOutboundCountThreshold",
                ex.getMessage());
        verify(projectAiAnalysisResultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
    }

    @Test
    void testAnalyzeInventory_materialNotExists() {
        assertServiceException(() -> projectAiAnalysisService.analyzeInventory(5001L), MATERIAL_NOT_EXISTS);
        verify(projectAiAnalysisTaskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
        verify(projectAiAnalysisResultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeReport_createsStructuredSummaryFromExportRows() {
        ProjectReportExportRowRespVO projectRow = new ProjectReportExportRowRespVO()
                .setReportName("Expense Statistics")
                .setDimension("Project")
                .setProjectCode("PJ-001")
                .setProjectName("Pump Station Repair")
                .setMetricName("Expense Amount")
                .setMetricValue("150.00")
                .setMetricUnit("yuan")
                .setRemark("Apply count: 2");
        ProjectReportExportRowRespVO typeRow = new ProjectReportExportRowRespVO()
                .setReportName("Expense Statistics")
                .setDimension("Cost Type")
                .setItemName("labor")
                .setMetricName("Expense Amount")
                .setMetricValue("300.00")
                .setMetricUnit("yuan")
                .setRemark("Apply count: 3");
        when(projectReportExportService.exportReport(any(ProjectReportExportReqVO.class)))
                .thenReturn(new ProjectReportExportResult("expense.xls", "data", Arrays.asList(projectRow, typeRow)));
        when(projectAiAnalysisTaskMapper.selectByTaskNo(eq("AI-report-4-report_summary_expense_manual")))
                .thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(90L);
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(eq(90L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(90L)
                .bizType("report")
                .bizId(4L)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(91L);
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        ProjectAiResultRespVO result = projectAiAnalysisService.analyzeReport("expense", "manual");

        assertEquals(91L, result.getId());
        assertEquals(90L, result.getTaskId());
        assertEquals("report", result.getBizType());
        assertEquals(4L, result.getBizId());
        assertEquals("normal", result.getRiskLevel());
        assertEquals("rule-engine-v1", result.getModelName());
        ArgumentCaptor<ProjectReportExportReqVO> exportReqCaptor =
                ArgumentCaptor.forClass(ProjectReportExportReqVO.class);
        verify(projectReportExportService).exportReport(exportReqCaptor.capture());
        assertEquals("expense", exportReqCaptor.getValue().getReportCode());
        ArgumentCaptor<ProjectAiAnalysisResultDO> resultCaptor = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(projectAiAnalysisResultMapper).insert(resultCaptor.capture());
        Map<String, Object> resultJson = resultCaptor.getValue().getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");
        assertEquals("expense", metrics.get("reportCode"));
        assertEquals(2, metrics.get("rowCount"));
        assertEquals(2, metrics.get("numericMetricCount"));
        assertEquals(new BigDecimal("450.00"), metrics.get("totalMetricValue"));
        assertEquals(new BigDecimal("300.00"), metrics.get("maxMetricValue"));
        assertEquals("Cost Type/labor", metrics.get("maxMetricLabel"));
        assertFalse(((List<Map<String, Object>>) resultJson.get("findings")).isEmpty());
        assertFalse(((List<String>) resultJson.get("suggestions")).isEmpty());
        Map<String, Object> evidenceJson = resultCaptor.getValue().getEvidenceJson();
        assertEquals("expense", evidenceJson.get("reportCode"));
        assertEquals("expense.xls", evidenceJson.get("filename"));
        assertEquals(2, ((List<Map<String, Object>>) evidenceJson.get("rows")).size());
    }

    @Test
    void testAnalyzeReport_rejectsDisabledReceiptTrendAliasesBeforeExport() {
        for (String reportCode : Arrays.asList("receipt_trend", "receipt-trend", " RECEIPT-TREND ")) {
            ServiceException error = assertThrows(ServiceException.class,
                    () -> projectAiAnalysisService.analyzeReport(reportCode, "manual"));
            assertEquals("AI回款趋势分析已停用", error.getMessage());
        }
        verifyNoInteractions(projectReportExportService, projectAiAnalysisTaskMapper);
    }

    @Test
    void testCreateTask_rejectsDisabledReceiptTrendReportIdAndTrigger() {
        ProjectAiTaskCreateReqVO byReportId = new ProjectAiTaskCreateReqVO()
                .setBizType("report").setBizId(10L).setTriggerType("manual");
        ProjectAiTaskCreateReqVO byTrigger = new ProjectAiTaskCreateReqVO()
                .setBizType("report").setBizId(4L).setTriggerType("report_summary_receipt-trend_manual");

        for (ProjectAiTaskCreateReqVO request : Arrays.asList(byReportId, byTrigger)) {
            ServiceException error = assertThrows(ServiceException.class,
                    () -> projectAiAnalysisService.createTask(request));
            assertEquals("AI回款趋势分析已停用", error.getMessage());
        }
        verifyNoInteractions(projectAiAnalysisTaskMapper);
    }

    @Test
    void testGetLatestResult_keepsHistoricalReceiptTrendReadable() {
        when(projectAiAnalysisResultMapper.selectListByBiz("report", 10L)).thenReturn(Collections.singletonList(
                ProjectAiAnalysisResultDO.builder().id(123L).bizType("report").bizId(10L).build()));

        ProjectAiResultRespVO result = projectAiAnalysisService.getLatestResult("report", 10L);

        assertEquals(123L, result.getId());
        assertEquals(10L, result.getBizId());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnalyzeReport_supportsAttachmentNamedReportCodes() {
        Map<String, Long> reportCodes = new LinkedHashMap<>();
        reportCodes.put("project-status", 6L);
        reportCodes.put("project-rank", 7L);
        reportCodes.put("profit-rank", 8L);
        reportCodes.put("cost-structure", 9L);
        reportCodes.put("warning-list", 11L);
        Map<Long, ProjectAiAnalysisTaskDO> tasks = new LinkedHashMap<>();
        AtomicLong taskIdSeq = new AtomicLong(100L);
        AtomicLong resultIdSeq = new AtomicLong(200L);
        when(projectAiAnalysisTaskMapper.selectByTaskNo(any(String.class))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0);
            task.setId(taskIdSeq.incrementAndGet());
            tasks.put(task.getId(), ProjectAiAnalysisTaskDO.builder()
                    .id(task.getId())
                    .bizType(task.getBizType())
                    .bizId(task.getBizId())
                    .triggerType(task.getTriggerType())
                    .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                    .build());
            return 1;
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        when(projectAiAnalysisTaskMapper.selectById(any(Long.class))).thenAnswer(invocation ->
                tasks.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
            ProjectAiAnalysisResultDO result = invocation.getArgument(0);
            result.setId(resultIdSeq.incrementAndGet());
            return 1;
        }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));
        when(projectReportExportService.exportReport(any(ProjectReportExportReqVO.class))).thenAnswer(invocation -> {
            ProjectReportExportReqVO reqVO = invocation.getArgument(0);
            ProjectReportExportRowRespVO row = new ProjectReportExportRowRespVO()
                    .setReportName(reqVO.getReportCode())
                    .setDimension("summary")
                    .setItemName("row")
                    .setMetricName("metric")
                    .setMetricValue("1.00");
            return new ProjectReportExportResult(reqVO.getReportCode() + ".xls", "data",
                    Collections.singletonList(row));
        });

        for (Map.Entry<String, Long> entry : reportCodes.entrySet()) {
            ProjectAiResultRespVO result = projectAiAnalysisService.analyzeReport(entry.getKey(), "manual");

            String normalizedReportCode = entry.getKey().replace('-', '_');
            assertEquals("report", result.getBizType());
            assertEquals(entry.getValue(), result.getBizId());
            Map<String, Object> metrics = (Map<String, Object>) result.getResultJson().get("metrics");
            assertEquals(normalizedReportCode, metrics.get("reportCode"));
            assertEquals(entry.getValue(), metrics.get("reportBizId"));
            assertEquals(1, metrics.get("rowCount"));
            Map<String, Object> evidenceJson = result.getEvidenceJson();
            assertEquals(normalizedReportCode, evidenceJson.get("reportCode"));
            assertEquals(normalizedReportCode + ".xls", evidenceJson.get("filename"));
        }
    }

}
