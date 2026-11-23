package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRejectReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRespVO;
import cn.iocoder.yudao.module.bpm.enums.task.BpmTaskStatusEnum;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskDetailRespVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.ibatis.exceptions.PersistenceException;
import org.flowable.common.engine.api.FlowableOptimisticLockingException;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.sql.SQLTransactionRollbackException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.APPLICATION_PROCESS_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_REASON_TOO_LONG;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectApprovalCenterServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectApprovalCenterServiceImpl projectApprovalCenterService;

    @Mock
    private BpmTaskService bpmTaskService;
    @Mock
    private ProjectInboundReversalApprovalHelper inboundReversalHelper;
    @Mock
    private ProjectStockCostAdjustmentApprovalHelper stockCostHelper;
    @Mock
    private BpmProcessInstanceService bpmProcessInstanceService;
    @Mock
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Mock
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Mock
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Mock
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @Mock
    private ProjectAiAnalysisResultMapper projectAiAnalysisResultMapper;
    @Mock
    private cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService purchaseItemService;
    @Mock
    private cn.iocoder.yudao.module.project.service.purchase.ProjectPurchasePricingService purchasePricingService;
    @Mock
    private cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService materialRequisitionService;
    @Mock
    private cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionResponseAssembler materialResponseAssembler;

    @Test
    void testPlanTodoAndDoneQueryBothConfiguredFlows() {
        ProjectApprovalTaskPageReqVO req = new ProjectApprovalTaskPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setApplicationType("plan_approval");
        when(projectApplicationProcessConfigService.getPlanApprovalProcessKey()).thenReturn("purchase_flow");
        when(projectApplicationProcessConfigService.isGeneralPlanConfigured()).thenReturn(true);
        when(projectApplicationProcessConfigService.getGeneralPlanApprovalProcessKey()).thenReturn("general_flow");
        when(bpmTaskService.getTaskTodoPage(eq(10L), any()))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        when(bpmTaskService.getTaskDonePage(eq(10L), any()))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));

        assertEquals(0L, projectApprovalCenterService.getTodoTaskPage(10L, req).getTotal());
        assertEquals(0L, projectApprovalCenterService.getDoneTaskPage(10L, req).getTotal());

        ArgumentCaptor<ProjectApprovalTaskPageReqVO> todo = ArgumentCaptor.forClass(ProjectApprovalTaskPageReqVO.class);
        ArgumentCaptor<ProjectApprovalTaskPageReqVO> done = ArgumentCaptor.forClass(ProjectApprovalTaskPageReqVO.class);
        verify(bpmTaskService, times(2)).getTaskTodoPage(eq(10L), todo.capture());
        verify(bpmTaskService, times(2)).getTaskDonePage(eq(10L), done.capture());
        assertEquals("purchase_flow", todo.getAllValues().get(0).getProcessDefinitionKey());
        assertEquals("general_flow", todo.getAllValues().get(1).getProcessDefinitionKey());
        assertEquals("purchase_flow", done.getAllValues().get(0).getProcessDefinitionKey());
        assertEquals("general_flow", done.getAllValues().get(1).getProcessDefinitionKey());
    }

    @Test
    void testUnconfiguredPlanDoesNotResolveMissingFlow() {
        ProjectApprovalTaskPageReqVO req = new ProjectApprovalTaskPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setApplicationType("plan_approval");
        when(projectApplicationProcessConfigService.getPlanApprovalProcessKey()).thenReturn("purchase_flow");
        when(bpmTaskService.getTaskTodoPage(eq(10L), any()))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        projectApprovalCenterService.getTodoTaskPage(10L, req);
        verify(bpmTaskService).getTaskTodoPage(eq(10L), any());
        verify(projectApplicationProcessConfigService, never()).getGeneralPlanApprovalProcessKey();
    }

    @Test
    void testGetTodoTaskPage_mergesProjectTasksAndBusinessSummary() {
        Long userId = 10L;
        ProjectApprovalTaskPageReqVO reqVO = new ProjectApprovalTaskPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey()).thenReturn("custom_material_flow");
        when(projectApplicationProcessConfigService.getPlanApprovalProcessKey()).thenReturn("custom_plan_flow");
        Task costTask = task("task-1", "Cost approval", "process-1", LocalDateTime.of(2026, 7, 1, 10, 0));
        Task materialTask = task("task-2", "Material approval", "process-2", LocalDateTime.of(2026, 7, 1, 11, 0));
        Task planTask = task("task-3", "Plan approval", "process-3", LocalDateTime.of(2026, 7, 1, 12, 0));
        when(bpmTaskService.getTaskTodoPage(eq(userId), any())).thenReturn(
                new PageResult<>(Collections.singletonList(costTask), 1L),
                new PageResult<>(Collections.singletonList(materialTask), 1L),
                new PageResult<>(Collections.singletonList(planTask), 1L));
        when(projectCostApplyMapper.selectByProcessInstanceId(eq("process-1"))).thenReturn(ProjectCostApplyDO.builder()
                .id(100L)
                .applyNo("FY-001")
                .projectId(20L)
                .applicantUserId(30L)
                .amount(new BigDecimal("1200.00"))
                .approvalStatus("processing")
                .processInstanceId("process-1")
                .build());
        when(projectMaterialRequisitionMapper.selectByProcessInstanceId(eq("process-2")))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(200L)
                        .requisitionNo("LL-001")
                        .projectId(21L)
                        .applicantUserId(31L)
                        .approvalStatus("processing")
                        .processInstanceId("process-2")
                        .build());
        when(projectPlanApprovalMapper.selectByProcessInstanceId(eq("process-3")))
                .thenReturn(ProjectPlanApprovalDO.builder()
                        .id(300L)
                        .planNo("JH-001")
                        .planType("outsourcing")
                        .projectId(22L)
                        .applicantUserId(32L)
                        .applicantDeptId(42L)
                        .status("processing")
                        .processInstanceId("process-3")
                        .amount(new BigDecimal("113.00"))
                        .taxRate(new BigDecimal("13"))
                        .netAmount(new BigDecimal("100.00000000"))
                        .budget(new BigDecimal("9999999999999999.99"))
                        .build());

        PageResult<ProjectApprovalTaskRespVO> result = projectApprovalCenterService.getTodoTaskPage(userId, reqVO);

        assertEquals(3L, result.getTotal());
        assertEquals("task-3", result.getList().get(0).getTaskId());
        assertEquals("plan_approval", result.getList().get(0).getApplicationType());
        assertEquals(300L, result.getList().get(0).getApplicationId());
        assertEquals("JH-001", result.getList().get(0).getApplicationNo());
        JsonNode listRow = JsonUtils.parseTree(JsonUtils.toJsonString(result.getList().get(0)));
        assertEquals("100.00000000", listRow.path("amountText").asText());
        assertEquals("9999999999999999.99", listRow.path("budgetText").asText());
        assertTrue(listRow.path("grossAmount").isMissingNode());
        assertEquals("task-2", result.getList().get(1).getTaskId());
        assertEquals("material_requisition", result.getList().get(1).getApplicationType());
        assertEquals(200L, result.getList().get(1).getApplicationId());
        assertEquals("LL-001", result.getList().get(1).getApplicationNo());
        assertEquals("task-1", result.getList().get(2).getTaskId());
        assertEquals("cost_apply", result.getList().get(2).getApplicationType());
        assertEquals(new BigDecimal("1200.00"), result.getList().get(2).getAmount());

        ArgumentCaptor<ProjectApprovalTaskPageReqVO> pageCaptor = ArgumentCaptor.forClass(ProjectApprovalTaskPageReqVO.class);
        verify(bpmTaskService, times(3)).getTaskTodoPage(eq(userId), pageCaptor.capture());
        assertEquals("custom_cost_flow", pageCaptor.getAllValues().get(0).getProcessDefinitionKey());
        assertEquals("custom_material_flow", pageCaptor.getAllValues().get(1).getProcessDefinitionKey());
        assertEquals("custom_plan_flow", pageCaptor.getAllValues().get(2).getProcessDefinitionKey());
    }

    @Test
    void testGetDoneTaskPage_filtersNonProjectTasks() {
        Long userId = 10L;
        ProjectApprovalTaskPageReqVO reqVO = new ProjectApprovalTaskPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("project_cost_apply");
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("project_material_requisition");
        when(projectApplicationProcessConfigService.getPlanApprovalProcessKey())
                .thenReturn("project_plan_approval");
        HistoricTaskInstance task = historicTask("done-1", "Done approval", "process-1",
                LocalDateTime.of(2026, 7, 1, 9, 0), LocalDateTime.of(2026, 7, 1, 9, 30));
        HistoricTaskInstance nonProjectTask = historicTaskWithProcessInstance("process-x");
        when(projectCostApplyMapper.selectByProcessInstanceId("process-x")).thenReturn(null);
        when(bpmTaskService.getTaskDonePage(eq(userId), any())).thenReturn(
                new PageResult<>(Collections.singletonList(task), 1L),
                new PageResult<>(Collections.singletonList(nonProjectTask), 1L),
                new PageResult<>(Collections.emptyList(), 0L));
        when(projectCostApplyMapper.selectByProcessInstanceId(eq("process-1"))).thenReturn(ProjectCostApplyDO.builder()
                .id(100L)
                .applyNo("FY-001")
                .projectId(20L)
                .approvalStatus("approved")
                .processInstanceId("process-1")
                .build());

        PageResult<ProjectApprovalTaskRespVO> result = projectApprovalCenterService.getDoneTaskPage(userId, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals("done-1", result.getList().get(0).getTaskId());
        assertEquals("cost_apply", result.getList().get(0).getApplicationType());
        assertEquals(BpmTaskStatusEnum.APPROVE.getStatus(), result.getList().get(0).getStatus());

        ArgumentCaptor<ProjectApprovalTaskPageReqVO> pageCaptor = ArgumentCaptor.forClass(ProjectApprovalTaskPageReqVO.class);
        verify(bpmTaskService, times(3)).getTaskDonePage(eq(userId), pageCaptor.capture());
        assertEquals("project_cost_apply", pageCaptor.getAllValues().get(0).getProcessDefinitionKey());
        assertEquals("project_material_requisition", pageCaptor.getAllValues().get(1).getProcessDefinitionKey());
        assertEquals("project_plan_approval", pageCaptor.getAllValues().get(2).getProcessDefinitionKey());
    }

    @Test
    void testGetTaskDetail_returnsBusinessAndBpmHistory() {
        Long userId = 10L;
        when(projectCostApplyMapper.selectByProcessInstanceId(eq("process-1"))).thenReturn(ProjectCostApplyDO.builder()
                .id(100L)
                .rootApplyId(90L)
                .parentApplyId(90L)
                .versionNo(2)
                .latestFlag(true)
                .applyNo("FY-001")
                .projectId(20L)
                .approvalStatus("processing")
                .processInstanceId("process-1")
                .amount(new BigDecimal("375.46"))
                .taxRate(new BigDecimal("4.37715606"))
                .netAmount(new BigDecimal("359.71472511"))
                .build());
        when(projectCostApplyMapper.selectVersionChain(eq(90L))).thenReturn(Arrays.asList(
                ProjectCostApplyDO.builder()
                        .id(100L)
                        .rootApplyId(90L)
                        .parentApplyId(90L)
                        .versionNo(2)
                        .latestFlag(true)
                        .applyNo("FY-002")
                        .projectId(20L)
                        .approvalStatus("processing")
                        .processInstanceId("process-1")
                        .amount(new BigDecimal("375.46"))
                        .taxRate(new BigDecimal("4.37715606"))
                        .netAmount(new BigDecimal("359.71472511"))
                        .build(),
                ProjectCostApplyDO.builder()
                        .id(90L)
                        .versionNo(1)
                        .latestFlag(false)
                        .applyNo("FY-001")
                        .projectId(20L)
                        .approvalStatus("superseded")
                        .processInstanceId("process-old")
                        .amount(new BigDecimal("207.86"))
                        .taxRate(new BigDecimal("4.37715606"))
                        .netAmount(new BigDecimal("199.14319172"))
                        .build()));
        BpmApprovalDetailRespVO approvalDetail = new BpmApprovalDetailRespVO();
        when(bpmProcessInstanceService.getApprovalDetail(eq(userId), any())).thenReturn(approvalDetail);
        HistoricTaskInstance historyTask = historicTask("history-1", "Leader approved", "process-1",
                LocalDateTime.of(2026, 7, 1, 8, 0), LocalDateTime.of(2026, 7, 1, 8, 30));
        when(bpmTaskService.getTaskListByProcessInstanceId(eq("process-1"), eq(true)))
                .thenReturn(Collections.singletonList(historyTask));
        ProjectAiAnalysisResultDO aiResult = ProjectAiAnalysisResultDO.builder()
                .bizType(ProjectBizTypeConstants.COST_APPLY)
                .bizId(100L)
                .riskLevel("high")
                .summary("cost amount is close to project budget")
                .build();
        when(projectAiAnalysisResultMapper.selectListByBiz(eq(ProjectBizTypeConstants.COST_APPLY), eq(100L)))
                .thenReturn(Collections.singletonList(aiResult));

        ProjectApprovalTaskDetailRespVO result = projectApprovalCenterService.getTaskDetail(userId,
                "process-1", "task-1");

        assertEquals(100L, result.getApplication().getApplicationId());
        assertEquals("cost_apply", result.getApplication().getApplicationType());
        assertEquals(approvalDetail, result.getApprovalDetail());
        assertEquals(1, result.getHistoryTasks().size());
        assertEquals("history-1", result.getHistoryTasks().get(0).getId());
        assertEquals(BpmTaskStatusEnum.APPROVE.getStatus(), result.getHistoryTasks().get(0).getStatus());
        assertEquals(2, result.getVersionChain().size());
        assertEquals(100L, result.getVersionChain().get(0).getApplicationId());
        assertEquals("FY-002", result.getVersionChain().get(0).getApplicationNo());
        assertEquals(2, result.getVersionChain().get(0).getVersionNo());
        assertEquals(Boolean.TRUE, result.getVersionChain().get(0).getLatestFlag());
        assertEquals("processing", result.getVersionChain().get(0).getApprovalStatus());
        assertEquals("process-1", result.getVersionChain().get(0).getProcessInstanceId());
        assertEquals(90L, result.getVersionChain().get(1).getApplicationId());
        assertEquals(Boolean.FALSE, result.getVersionChain().get(1).getLatestFlag());
        assertEquals("superseded", result.getVersionChain().get(1).getApprovalStatus());
        JsonNode detail = JsonUtils.parseTree(JsonUtils.toJsonString(result));
        assertEquals("359.71472511", detail.path("application").path("amountText").asText());
        assertEquals("375.46", detail.path("application").path("grossAmount").asText());
        assertEquals("4.37715606", detail.path("application").path("taxRate").asText());
        assertEquals("359.71472511", detail.path("application").path("netAmount").asText());
        JsonNode superseded = detail.path("versionChain").get(1);
        assertEquals("199.14319172", superseded.path("amountText").asText());
        assertEquals("207.86", superseded.path("grossAmount").asText());
        assertEquals("4.37715606", superseded.path("taxRate").asText());
        assertEquals("199.14319172", superseded.path("netAmount").asText());
        assertEquals(aiResult.getBizType(), result.getAiResult().getBizType());
        assertEquals(aiResult.getBizId(), result.getAiResult().getBizId());
        assertEquals(aiResult.getRiskLevel(), result.getAiResult().getRiskLevel());
        assertEquals(aiResult.getSummary(), result.getAiResult().getSummary());
    }

    @Test
    void testGetTaskDetail_returnsMaterialVersionChainAndLatestApprovalStatus() {
        Long userId = 10L;
        when(materialRequisitionService.validateMaterialRequisition(200L))
                .thenReturn(ProjectMaterialRequisitionDO.builder().id(200L).approvalStatus("approved").build());
        when(materialRequisitionService.getMaterialRequisitionItemList(200L))
                .thenReturn(Collections.emptyList());
        when(materialResponseAssembler.fill(any(cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(projectMaterialRequisitionMapper.selectByProcessInstanceId(eq("process-2")))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(200L)
                        .rootApplyId(180L)
                        .parentApplyId(180L)
                        .versionNo(2)
                        .latestFlag(true)
                        .requisitionNo("LL-002")
                        .projectId(21L)
                        .approvalStatus("processing")
                        .processInstanceId("process-2")
                        .build());
        when(projectMaterialRequisitionMapper.selectVersionChain(eq(180L))).thenReturn(Arrays.asList(
                ProjectMaterialRequisitionDO.builder()
                        .id(200L)
                        .rootApplyId(180L)
                        .parentApplyId(180L)
                        .versionNo(2)
                        .latestFlag(true)
                        .requisitionNo("LL-002")
                        .projectId(21L)
                        .approvalStatus("approved")
                        .processInstanceId("process-2")
                        .build(),
                ProjectMaterialRequisitionDO.builder()
                        .id(180L)
                        .versionNo(1)
                        .latestFlag(false)
                        .requisitionNo("LL-001")
                        .projectId(21L)
                        .approvalStatus("superseded")
                        .processInstanceId("process-old")
                        .build()));
        when(bpmProcessInstanceService.getApprovalDetail(eq(userId), any()))
                .thenReturn(new BpmApprovalDetailRespVO());
        when(bpmTaskService.getTaskListByProcessInstanceId(eq("process-2"), eq(true)))
                .thenReturn(Collections.emptyList());
        ProjectAiAnalysisResultDO aiResult = ProjectAiAnalysisResultDO.builder()
                .bizType(ProjectBizTypeConstants.MATERIAL_REQUISITION)
                .bizId(200L)
                .riskLevel("medium")
                .summary("material price is above reference")
                .build();
        when(projectAiAnalysisResultMapper.selectListByBiz(eq(ProjectBizTypeConstants.MATERIAL_REQUISITION), eq(200L)))
                .thenReturn(Collections.singletonList(aiResult));

        ProjectApprovalTaskDetailRespVO result = projectApprovalCenterService.getTaskDetail(userId,
                "process-2", "task-2");

        assertEquals("material_requisition", result.getApplication().getApplicationType());
        assertEquals("approved", result.getApplication().getApprovalStatus());
        assertEquals(2, result.getVersionChain().size());
        assertEquals(200L, result.getVersionChain().get(0).getApplicationId());
        assertEquals("LL-002", result.getVersionChain().get(0).getApplicationNo());
        assertEquals(2, result.getVersionChain().get(0).getVersionNo());
        assertEquals(Boolean.TRUE, result.getVersionChain().get(0).getLatestFlag());
        assertEquals("approved", result.getVersionChain().get(0).getApprovalStatus());
        assertEquals(180L, result.getVersionChain().get(1).getApplicationId());
        assertEquals(Boolean.FALSE, result.getVersionChain().get(1).getLatestFlag());
        assertEquals(aiResult.getBizType(), result.getAiResult().getBizType());
        assertEquals(aiResult.getBizId(), result.getAiResult().getBizId());
        assertEquals(aiResult.getRiskLevel(), result.getAiResult().getRiskLevel());
        assertEquals(aiResult.getSummary(), result.getAiResult().getSummary());
    }

    @Test
    void testGetTaskDetail_returnsPlanApprovalBusinessSummaryWithoutVersionOrAi() {
        Long userId = 10L;
        when(projectPlanApprovalMapper.selectByProcessInstanceId(eq("process-3")))
                .thenReturn(ProjectPlanApprovalDO.builder()
                        .id(300L)
                        .planNo("JH-001")
                        .projectId(22L)
                        .applicantUserId(32L)
                        .applicantDeptId(42L)
                        .status("processing")
                        .processInstanceId("process-3")
                        .amount(new BigDecimal("125.00"))
                        .taxRate(new BigDecimal("0.00000001"))
                        .netAmount(new BigDecimal("124.99999999"))
                        .budget(new BigDecimal("9999999999999999.99"))
                        .budgetTaxRate(BigDecimal.ZERO)
                        .build());
        when(bpmProcessInstanceService.getApprovalDetail(eq(userId), any()))
                .thenReturn(new BpmApprovalDetailRespVO());
        when(bpmTaskService.getTaskListByProcessInstanceId(eq("process-3"), eq(true)))
                .thenReturn(Collections.emptyList());

        ProjectApprovalTaskDetailRespVO result = projectApprovalCenterService.getTaskDetail(userId,
                "process-3", "task-3");

        assertEquals("plan_approval", result.getApplication().getApplicationType());
        assertEquals(300L, result.getApplication().getApplicationId());
        assertEquals("JH-001", result.getApplication().getApplicationNo());
        assertEquals(22L, result.getApplication().getProjectId());
        assertEquals(32L, result.getApplication().getApplicantUserId());
        assertEquals(42L, result.getApplication().getApplicantDeptId());
        assertEquals("processing", result.getApplication().getApprovalStatus());
        assertEquals(0, result.getVersionChain().size());
        assertEquals(null, result.getAiResult());
        JsonNode item = JsonUtils.parseTree(JsonUtils.toJsonString(result.getApplication()));
        assertEquals("124.99999999", item.path("amountText").asText());
        assertEquals("125.00", item.path("grossAmount").asText());
        assertEquals("0.00000001", item.path("taxRate").asText());
        assertEquals("124.99999999", item.path("netAmount").asText());
        assertEquals("9999999999999999.99", item.path("budget").asText());
        assertEquals("0", item.path("budgetTaxRate").asText());
        assertTrue(item.path("netBudget").isMissingNode());
        assertEquals("9999999999999999.99", item.path("effectiveBudget").asText());
    }

    @Test
    void testGetTaskDetail_returnsRawPurchaseBudgetFromBeforeBudgetTaxWasRemoved() {
        Long userId = 10L;
        when(projectPlanApprovalMapper.selectByProcessInstanceId("purchase-process"))
                .thenReturn(ProjectPlanApprovalDO.builder().id(321L).planNo("采购-预算").planType(" PURCHASE ")
                        .status("processing").processInstanceId("purchase-process")
                        .budget(new BigDecimal("113.75")).budgetTaxRate(new BigDecimal("13"))
                        .netBudget(new BigDecimal("100.66371681")).build());
        when(bpmProcessInstanceService.getApprovalDetail(eq(userId), any())).thenReturn(new BpmApprovalDetailRespVO());
        when(bpmTaskService.getTaskListByProcessInstanceId("purchase-process", true)).thenReturn(Collections.emptyList());

        ProjectApprovalTaskDetailRespVO result = projectApprovalCenterService.getTaskDetail(userId,
                "purchase-process", "purchase-task");

        JsonNode application = JsonUtils.parseTree(JsonUtils.toJsonString(result)).path("application");
        assertEquals("113.75", application.path("budget").asText());
        assertEquals("113.75", application.path("effectiveBudget").asText());
        assertTrue(application.path("budgetTaxRate").isMissingNode());
        assertTrue(application.path("netBudget").isMissingNode());
    }

    @Test
    void testGetTaskDetail_returnsRawOutsourcingBudgetAndKeepsHistoricalTax() {
        Long userId = 10L;
        when(projectPlanApprovalMapper.selectByProcessInstanceId("outsourcing-process"))
                .thenReturn(ProjectPlanApprovalDO.builder().id(322L).planNo("外协-预算").planType("outsourcing")
                        .status("processing").processInstanceId("outsourcing-process")
                        .budget(new BigDecimal("149.63")).budgetTaxRate(new BigDecimal("13"))
                        .netBudget(new BigDecimal("100.00000000")).build());
        when(bpmProcessInstanceService.getApprovalDetail(eq(userId), any())).thenReturn(new BpmApprovalDetailRespVO());
        when(bpmTaskService.getTaskListByProcessInstanceId("outsourcing-process", true)).thenReturn(Collections.emptyList());

        ProjectApprovalTaskDetailRespVO result = projectApprovalCenterService.getTaskDetail(userId,
                "outsourcing-process", "outsourcing-task");

        JsonNode application = JsonUtils.parseTree(JsonUtils.toJsonString(result)).path("application");
        assertEquals("149.63", application.path("budget").asText());
        assertEquals("149.63", application.path("effectiveBudget").asText());
        assertEquals("13", application.path("budgetTaxRate").asText());
        assertEquals("100.00000000", application.path("netBudget").asText());
    }

    @Test
    void testApproveTask_validatesProjectApplicationBeforeDelegating() {
        Long userId = 10L;
        BpmTaskApproveReqVO reqVO = new BpmTaskApproveReqVO();
        reqVO.setId("task-1");
        reqVO.setReason("approved");
        Task task = taskWithProcessInstance("process-1");
        when(bpmTaskService.validateTask(eq(userId), eq("task-1"))).thenReturn(task);
        when(projectCostApplyMapper.selectByProcessInstanceId(eq("process-1"))).thenReturn(ProjectCostApplyDO.builder()
                .id(100L)
                .applyNo("FY-001")
                .processInstanceId("process-1")
                .build());

        projectApprovalCenterService.approveTask(userId, reqVO);

        verify(bpmTaskService).approveTask(eq(userId), eq(reqVO));
    }

    @Test
    void testApproveTask_reportsConcurrentWorkflowChangeWithoutRetrying() {
        Long userId = 10L;
        BpmTaskApproveReqVO request = new BpmTaskApproveReqVO();
        request.setId("task-1");
        Task task = taskWithProcessInstance("process-1");
        when(bpmTaskService.validateTask(userId, "task-1")).thenReturn(task);
        when(projectCostApplyMapper.selectByProcessInstanceId("process-1"))
                .thenReturn(ProjectCostApplyDO.builder().id(100L).processInstanceId("process-1").build());
        doThrow(new FlowableOptimisticLockingException("updated by another transaction"))
                .when(bpmTaskService).approveTask(userId, request);

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectApprovalCenterService.approveTask(userId, request));
        assertEquals(1050200009, error.getCode());
        assertEquals("审批办理发生并发冲突，请核对最新状态后再操作", error.getMessage());
        verify(bpmTaskService).approveTask(userId, request);
    }

    @Test
    void testApproveTask_reportsDeadlockWrappedByFlowableMyBatis() {
        Long userId = 10L;
        BpmTaskApproveReqVO request = new BpmTaskApproveReqVO().setId("task-1");
        Task task = taskWithProcessInstance("process-1");
        when(bpmTaskService.validateTask(userId, "task-1")).thenReturn(task);
        when(projectCostApplyMapper.selectByProcessInstanceId("process-1"))
                .thenReturn(ProjectCostApplyDO.builder().id(100L).processInstanceId("process-1").build());
        doThrow(new PersistenceException(new SQLTransactionRollbackException("Deadlock", "40001", 1213)))
                .when(bpmTaskService).approveTask(userId, request);

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectApprovalCenterService.approveTask(userId, request));
        assertEquals(1050200009, error.getCode());
        verify(bpmTaskService).approveTask(userId, request);
    }

    @Test
    void testApproveTask_nullReasonPassesOperatorToBpm() {
        Long userId = 10L;
        BpmTaskApproveReqVO reqVO = new BpmTaskApproveReqVO();
        reqVO.setId("task-1");
        reqVO.setReason(null);
        Task task = taskWithProcessInstance("process-1");
        when(bpmTaskService.validateTask(eq(userId), eq("task-1"))).thenReturn(task);
        when(projectCostApplyMapper.selectByProcessInstanceId(eq("process-1")))
                .thenReturn(ProjectCostApplyDO.builder().id(100L).processInstanceId("process-1").build());

        projectApprovalCenterService.approveTask(userId, reqVO);

        verify(bpmTaskService).validateTask(eq(userId), eq("task-1"));
        verify(bpmTaskService).approveTask(eq(userId), eq(reqVO));
    }

    @Test
    void testApproveTask_fiveHundredCharacterOpinionPassesUnchangedWithOperatorToBpm() {
        Long userId = 10L;
        String approvalOpinion = String.join("", Collections.nCopies(500, "a"));
        BpmTaskApproveReqVO reqVO = new BpmTaskApproveReqVO();
        reqVO.setId("task-1");
        reqVO.setReason(approvalOpinion);
        Task task = taskWithProcessInstance("process-1");
        when(bpmTaskService.validateTask(eq(userId), eq("task-1"))).thenReturn(task);
        when(projectCostApplyMapper.selectByProcessInstanceId(eq("process-1")))
                .thenReturn(ProjectCostApplyDO.builder().id(100L).processInstanceId("process-1").build());

        projectApprovalCenterService.approveTask(userId, reqVO);

        verify(bpmTaskService).validateTask(eq(userId), eq("task-1"));
        ArgumentCaptor<BpmTaskApproveReqVO> reqCaptor = ArgumentCaptor.forClass(BpmTaskApproveReqVO.class);
        verify(bpmTaskService).approveTask(eq(userId), reqCaptor.capture());
        assertEquals(approvalOpinion, reqCaptor.getValue().getReason());
    }

    @Test
    void testApproveTask_reasonTooLongFailsBeforeBpmApi() {
        BpmTaskApproveReqVO reqVO = new BpmTaskApproveReqVO();
        reqVO.setId("task-1");
        reqVO.setReason(String.join("", Collections.nCopies(501, "a")));

        assertServiceException(() -> projectApprovalCenterService.approveTask(10L, reqVO),
                PLAN_APPROVAL_REASON_TOO_LONG);

        verifyNoInteractions(bpmTaskService);
    }

    @Test
    void testRejectTask_fiveHundredCharacterReasonPassesUnchangedWithOperatorToBpm() {
        Long userId = 10L;
        String originalReason = String.join("", Collections.nCopies(500, "r"));
        BpmTaskRejectReqVO reqVO = new BpmTaskRejectReqVO();
        reqVO.setId("task-1");
        reqVO.setReason(originalReason);
        Task task = taskWithProcessInstance("process-1");
        when(bpmTaskService.validateTask(eq(userId), eq("task-1"))).thenReturn(task);
        when(projectCostApplyMapper.selectByProcessInstanceId(eq("process-1")))
                .thenReturn(ProjectCostApplyDO.builder().id(100L).processInstanceId("process-1").build());

        projectApprovalCenterService.rejectTask(userId, reqVO);

        verify(bpmTaskService).validateTask(eq(userId), eq("task-1"));
        ArgumentCaptor<BpmTaskRejectReqVO> reqCaptor = ArgumentCaptor.forClass(BpmTaskRejectReqVO.class);
        verify(bpmTaskService).rejectTask(eq(userId), reqCaptor.capture());
        assertEquals(originalReason, reqCaptor.getValue().getReason());
    }

    @Test
    void testRejectTask_blankReasonFailsBeforeBpmApi() {
        for (String reason : Arrays.asList(null, "", "   ")) {
            BpmTaskRejectReqVO reqVO = new BpmTaskRejectReqVO();
            reqVO.setId("task-1");
            reqVO.setReason(reason);

            assertServiceException(() -> projectApprovalCenterService.rejectTask(10L, reqVO),
                    PLAN_APPROVAL_REASON_REQUIRED);
        }

        verifyNoInteractions(bpmTaskService);
    }

    @Test
    void testRejectTask_reasonTooLongFailsBeforeBpmApi() {
        BpmTaskRejectReqVO reqVO = new BpmTaskRejectReqVO();
        reqVO.setId("task-1");
        reqVO.setReason(String.join("", Collections.nCopies(501, "r")));

        assertServiceException(() -> projectApprovalCenterService.rejectTask(10L, reqVO),
                PLAN_APPROVAL_REASON_TOO_LONG);

        verifyNoInteractions(bpmTaskService);
    }

    @Test
    void testRejectTask_nonProjectProcessFailsLoudly() {
        Long userId = 10L;
        BpmTaskRejectReqVO reqVO = new BpmTaskRejectReqVO();
        reqVO.setId("task-1");
        reqVO.setReason("reject");
        Task task = taskWithProcessInstance("process-x");
        when(bpmTaskService.validateTask(eq(userId), eq("task-1"))).thenReturn(task);

        cn.iocoder.yudao.framework.common.exception.ServiceException error = org.junit.jupiter.api.Assertions.assertThrows(
                cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectApprovalCenterService.rejectTask(userId, reqVO));
        assertEquals(APPLICATION_PROCESS_NOT_EXISTS.getCode(), error.getCode());
        assertEquals("业务审批失败：申请不存在或无权访问", error.getMessage());
        verify(bpmTaskService, never()).rejectTask(eq(userId), any());
    }

    private Task task(String id, String name, String processInstanceId, LocalDateTime createTime) {
        Task task = mock(Task.class);
        when(task.getId()).thenReturn(id);
        when(task.getName()).thenReturn(name);
        when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        when(task.getCreateTime()).thenReturn(java.sql.Timestamp.valueOf(createTime));
        when(task.getTaskDefinitionKey()).thenReturn("approve");
        return task;
    }

    private Task taskWithProcessInstance(String processInstanceId) {
        Task task = mock(Task.class);
        when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        return task;
    }

    private HistoricTaskInstance historicTask(String id, String name, String processInstanceId,
                                              LocalDateTime createTime, LocalDateTime endTime) {
        HistoricTaskInstance task = mock(HistoricTaskInstance.class);
        when(task.getId()).thenReturn(id);
        when(task.getName()).thenReturn(name);
        when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        when(task.getCreateTime()).thenReturn(java.sql.Timestamp.valueOf(createTime));
        when(task.getEndTime()).thenReturn(java.sql.Timestamp.valueOf(endTime));
        when(task.getDurationInMillis()).thenReturn(1800000L);
        when(task.getTaskDefinitionKey()).thenReturn("approve");
        when(task.getTaskLocalVariables()).thenReturn(Collections.singletonMap("TASK_STATUS",
                BpmTaskStatusEnum.APPROVE.getStatus()));
        return task;
    }

    private HistoricTaskInstance historicTaskWithProcessInstance(String processInstanceId) {
        HistoricTaskInstance task = mock(HistoricTaskInstance.class);
        when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        return task;
    }

}
