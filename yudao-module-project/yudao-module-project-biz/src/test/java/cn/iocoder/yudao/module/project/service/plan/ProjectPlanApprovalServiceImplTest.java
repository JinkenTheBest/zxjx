package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.dto.ProjectPlanApprovalPageDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NODE_ALREADY_PROCESSED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_REASON_TOO_LONG;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_CONFIG_KEY_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectPlanApprovalServiceImplTest extends BaseMockitoUnitTest {

    private static final String SUPPLEMENTARY_EMOJI = "\uD83D\uDEE0";

    @org.mockito.Mock
    private cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseProcessGate purchaseProcessGate;

    @InjectMocks
    private ProjectPlanApprovalServiceImpl projectPlanApprovalService;

    @Mock
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private BpmProcessInstanceApi processInstanceApi;
    @Mock
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void markFirstApprovalNodeCompleted_locksActiveTenantRowAndSetsMarkerOnce() throws Exception {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setTenantId(1L);
        LocalDateTime completedAt = LocalDateTime.of(2026, 8, 13, 12, 30);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.markFirstApprovalNodeCompleted("plan-process-1", "task-1", "ApproveNode_1", 1L,
                completedAt);

        ArgumentCaptor<ProjectPlanApprovalDO> captor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("task-1", captor.getValue().getFirstNodeTaskId());
        assertEquals("ApproveNode_1", captor.getValue().getFirstNodeDefinitionKey());
        assertEquals(completedAt, captor.getValue().getFirstNodeCompletedAt());
        verify(projectPlanApprovalMapper).selectByProcessInstanceIdForUpdate(eq("plan-process-1"));
    }

    @Test
    void markFirstApprovalNodeCompleted_acceptsSubmittedStatus() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(ProjectApprovalStatusEnum.SUBMITTED.getStatus());
        planApproval.setTenantId(1L);
        LocalDateTime completedAt = LocalDateTime.of(2026, 8, 13, 13, 0);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("submitted-process")))
                .thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.markFirstApprovalNodeCompleted("submitted-process", "task-submitted",
                "ApproveNode_Submitted", 1L, completedAt);

        verify(projectPlanApprovalMapper).selectByProcessInstanceIdForUpdate(eq("submitted-process"));
        verify(projectPlanApprovalMapper).updateById(any(ProjectPlanApprovalDO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"firstNodeCompletedAt", "firstNodeTaskId", "firstNodeDefinitionKey"})
    void markFirstApprovalNodeCompleted_doesNotOverwriteAnyExistingMarker(String existingMarker) throws Exception {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setTenantId(1L);
        setMarker(planApproval, existingMarker);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("marked-process")))
                .thenReturn(planApproval);

        projectPlanApprovalService.markFirstApprovalNodeCompleted("marked-process", "task-new", "ApproveNode_New",
                1L, LocalDateTime.of(2026, 8, 13, 13, 30));

        verify(projectPlanApprovalMapper).selectByProcessInstanceIdForUpdate(eq("marked-process"));
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "canceled", "approved", "rejected"})
    void markFirstApprovalNodeCompleted_ignoresDraftAndTerminalStatuses(String status) {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(status);
        planApproval.setTenantId(1L);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("inactive-process")))
                .thenReturn(planApproval);

        projectPlanApprovalService.markFirstApprovalNodeCompleted("inactive-process", "task-late", "ApproveNode_Late",
                1L, LocalDateTime.of(2026, 8, 13, 14, 0));

        verify(projectPlanApprovalMapper).selectByProcessInstanceIdForUpdate(eq("inactive-process"));
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }

    @Test
    void markFirstApprovalNodeCompleted_rejectsLateCompletionAfterWithdraw() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(ProjectApprovalStatusEnum.WITHDRAWN.getStatus());
        planApproval.setTenantId(1L);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("withdrawn-process")))
                .thenReturn(planApproval);

        assertServiceException(
                () -> projectPlanApprovalService.markFirstApprovalNodeCompleted("withdrawn-process", "late-task",
                        "ApproveNode", 1L, LocalDateTime.of(2026, 8, 14, 10, 0)),
                PLAN_APPROVAL_STATUS_INVALID);

        verify(projectPlanApprovalMapper).selectByProcessInstanceIdForUpdate(eq("withdrawn-process"));
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }

    @Test
    void markFirstApprovalNodeCompleted_setsTenantContextForMapperAndRestoresItAfterSuccess() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setTenantId(7L);
        TenantContextHolder.setTenantId(99L);
        TenantContextHolder.setIgnore(true);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("context-process")))
                .thenAnswer(invocation -> {
                    assertEquals(7L, TenantContextHolder.getTenantId());
                    assertTrue(!TenantContextHolder.isIgnore());
                    return planApproval;
                });
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenAnswer(invocation -> {
            assertEquals(7L, TenantContextHolder.getTenantId());
            assertTrue(!TenantContextHolder.isIgnore());
            return 1;
        });

        projectPlanApprovalService.markFirstApprovalNodeCompleted("context-process", "task-context",
                "ApproveNode_Context", 7L, LocalDateTime.of(2026, 8, 13, 14, 30));

        assertEquals(99L, TenantContextHolder.getTenantId());
        assertTrue(TenantContextHolder.isIgnore());
        verify(projectPlanApprovalMapper).selectByProcessInstanceIdForUpdate(eq("context-process"));
        TenantContextHolder.clear();
    }

    @Test
    void markFirstApprovalNodeCompleted_restoresTenantContextWhenMapperFails() {
        TenantContextHolder.setTenantId(99L);
        TenantContextHolder.setIgnore(true);
        RuntimeException failure = new RuntimeException("marker write failed");
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setTenantId(7L);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("failure-process")))
                .thenAnswer(invocation -> {
                    assertEquals(7L, TenantContextHolder.getTenantId());
                    assertTrue(!TenantContextHolder.isIgnore());
                    return planApproval;
                });
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenThrow(failure);

        RuntimeException thrown = assertThrows(RuntimeException.class, () ->
                projectPlanApprovalService.markFirstApprovalNodeCompleted("failure-process", "task-failure",
                        "ApproveNode_Failure", 7L, LocalDateTime.of(2026, 8, 13, 15, 0)));

        assertSame(failure, thrown);
        assertEquals(99L, TenantContextHolder.getTenantId());
        assertTrue(TenantContextHolder.isIgnore());
        TenantContextHolder.clear();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void markFirstApprovalNodeCompleted_failsLoudWhenUpdateAffectsWrongRowCount(int actualRows) {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setTenantId(7L);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("row-count-process")))
                .thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(actualRows);

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
                projectPlanApprovalService.markFirstApprovalNodeCompleted("row-count-process", "task-row-count",
                        "ApproveNode_RowCount", 7L, LocalDateTime.of(2026, 8, 13, 15, 30)));

        assertEquals("Persistence write failed: operation=markFirstApprovalNodeCompleted.updateMarker, actualRows="
                + actualRows + ", expectedRows=1", thrown.getMessage());
    }

    @Test
    void markFirstApprovalNodeCompleted_ignoresExistingMarkerWrongTenantAndInactiveRows() throws Exception {
        ProjectPlanApprovalDO marked = processingPlan(100L);
        marked.setTenantId(1L);
        marked.setFirstNodeTaskId("first-task");
        ProjectPlanApprovalDO wrongTenant = processingPlan(101L);
        wrongTenant.setTenantId(2L);
        ProjectPlanApprovalDO draft = draftPlan(102L);
        draft.setTenantId(1L);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("marked-process"))).thenReturn(marked);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("wrong-tenant-process")))
                .thenReturn(wrongTenant);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("draft-process"))).thenReturn(draft);

        projectPlanApprovalService.markFirstApprovalNodeCompleted("marked-process", "task-2", "ApproveNode_2", 1L,
                LocalDateTime.now());
        projectPlanApprovalService.markFirstApprovalNodeCompleted("wrong-tenant-process", "task-3", "ApproveNode_3",
                1L, LocalDateTime.now());
        projectPlanApprovalService.markFirstApprovalNodeCompleted("draft-process", "task-4", "ApproveNode_4", 1L,
                LocalDateTime.now());

        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }

    @Test
    void markFirstApprovalNodeCompleted_ignoresUnknownProcessAndMalformedEventData() throws Exception {
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("missing-process"))).thenReturn(null);

        projectPlanApprovalService.markFirstApprovalNodeCompleted("missing-process", "task-1", "ApproveNode_1", 1L,
                LocalDateTime.now());
        projectPlanApprovalService.markFirstApprovalNodeCompleted("", "task-1", "ApproveNode_1", 1L,
                LocalDateTime.now());
        projectPlanApprovalService.markFirstApprovalNodeCompleted("missing-process", "", "ApproveNode_1", 1L,
                LocalDateTime.now());
        projectPlanApprovalService.markFirstApprovalNodeCompleted("missing-process", "task-1", "", 1L,
                LocalDateTime.now());
        projectPlanApprovalService.markFirstApprovalNodeCompleted("missing-process", "task-1", "ApproveNode_1", 1L,
                null);
        projectPlanApprovalService.markFirstApprovalNodeCompleted("null-tenant-process", "task-1", "ApproveNode_1", null,
                LocalDateTime.now());

        verify(projectPlanApprovalMapper, org.mockito.Mockito.times(1))
                .selectByProcessInstanceIdForUpdate(eq("missing-process"));
        verify(projectPlanApprovalMapper, never()).selectByProcessInstanceIdForUpdate(eq("null-tenant-process"));
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }

    @Test
    void testCreatePlanApproval_successCreatesDraftWithApplicantAndCustomIndex() {
        ProjectPlanApprovalSaveReqVO reqVO = saveReqVO();
        reqVO.setPlanType("outsourcing");
        when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        doAnswer(invocation -> {
            ProjectPlanApprovalDO inserted = invocation.getArgument(0);
            inserted.setId(100L);
            return 1;
        }).when(projectPlanApprovalMapper).insert(any(ProjectPlanApprovalDO.class));

        Long id = projectPlanApprovalService.createPlanApproval(30L, 40L, reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectPlanApprovalDO> insertCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).insert(insertCaptor.capture());
        assertTrue(insertCaptor.getValue().getPlanNo().matches("JH-[0-9a-f]{32}"));
        assertEquals(20L, insertCaptor.getValue().getProjectId());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), insertCaptor.getValue().getStatus());
        assertEquals(30L, insertCaptor.getValue().getApplicantUserId());
        assertEquals(40L, insertCaptor.getValue().getApplicantDeptId());
        verify(projectCustomIndexService).refreshIndex(eq("project_plan_approval"), eq(100L),
                eq(reqVO.getCustomData()));
        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_create", 100L, 30L, 40L);
        assertEquals(Collections.emptyMap(), operationLog.getBeforeSnapshot());
        assertCompletePlanApprovalSnapshot(operationLog.getAfterSnapshot(),
                toPlanApprovalSnapshot(insertCaptor.getValue()));
        assertEquals("一期计划", operationLog.getRemark());
    }

    @Test
    void testCreatePlanApproval_duplicatePlanNo() {
        when(projectPlanApprovalMapper.selectByPlanNo(anyString()))
                .thenReturn(ProjectPlanApprovalDO.builder().id(99L).build());

        ProjectPlanApprovalSaveReqVO req = saveReqVO();
        req.setPlanType("outsourcing");
        assertServiceException(() -> projectPlanApprovalService.createPlanApproval(30L, 40L, req),
                PLAN_APPROVAL_NO_DUPLICATE);
    }

    @Test
    void testCreatePlanApproval_projectNotExists() {
        ProjectPlanApprovalSaveReqVO req = saveReqVO();
        req.setPlanType("outsourcing");
        assertServiceException(() -> projectPlanApprovalService.createPlanApproval(30L, 40L, req),
                PROJECT_NOT_EXISTS);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreatePlanApproval_nonSingleInsertRowCountFailsBeforeDownstreamSideEffects(int insertedRows) {
        when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(projectPlanApprovalMapper.insert(any(ProjectPlanApprovalDO.class))).thenReturn(insertedRows);

        ProjectPlanApprovalSaveReqVO req = saveReqVO();
        req.setPlanType("outsourcing");
        IllegalStateException exception = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> projectPlanApprovalService.createPlanApproval(30L, 40L, req));

        assertEquals("Failed to create plan approval: expected 1 inserted row, but got " + insertedRows,
                exception.getMessage());
        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testUpdatePlanApproval_successPreservesWorkflowFieldsRefreshesIndexAndLogsOperator() {
        ProjectPlanApprovalSaveReqVO reqVO = saveReqVO();
        reqVO.setId(100L);
        reqVO.setPlanNo("JH-002");
        reqVO.setContent("调整后的采购计划");
        reqVO.setCustomData(Collections.singletonMap("urgent", false));
        reqVO.setRemark("二期计划");
        ProjectPlanApprovalDO dbPlanApproval = draftPlan(100L);
        Map<String, Object> expectedBeforeSnapshot = toPlanApprovalSnapshot(dbPlanApproval);
        ProjectPlanApprovalDO expectedAfter = draftPlan(100L);
        expectedAfter.setPlanNo("JH-001");
        expectedAfter.setContent("调整后的采购计划");
        expectedAfter.setCustomData(Collections.singletonMap("urgent", false));
        expectedAfter.setRemark("二期计划");
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(dbPlanApproval);
        when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.updatePlanApproval(30L, 40L, reqVO);

        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(updateCaptor.capture());
        assertEquals(100L, updateCaptor.getValue().getId());
        assertEquals("JH-001", updateCaptor.getValue().getPlanNo());
        assertEquals("调整后的采购计划", updateCaptor.getValue().getContent());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), updateCaptor.getValue().getStatus());
        assertEquals(30L, updateCaptor.getValue().getApplicantUserId());
        assertEquals(40L, updateCaptor.getValue().getApplicantDeptId());
        verify(projectCustomIndexService).refreshIndex(eq("project_plan_approval"), eq(100L),
                eq(reqVO.getCustomData()));
        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_update", 100L, 30L, 40L);
        assertCompletePlanApprovalSnapshot(operationLog.getBeforeSnapshot(), expectedBeforeSnapshot);
        assertCompletePlanApprovalSnapshot(operationLog.getAfterSnapshot(),
                toPlanApprovalSnapshot(expectedAfter));
        assertEquals("二期计划", operationLog.getRemark());
    }

    @Test
    void testUpdatePlanApproval_nullOptionalFieldsPreserveStoredValuesAcrossWriteIndexAndAudit() {
        ProjectPlanApprovalSaveReqVO reqVO = saveReqVO();
        reqVO.setId(100L);
        reqVO.setContent(null);
        reqVO.setCustomData(null);
        reqVO.setRemark(null);
        ProjectPlanApprovalDO dbPlanApproval = draftPlan(100L);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(dbPlanApproval);
        when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.updatePlanApproval(30L, 40L, reqVO);

        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(updateCaptor.capture());
        ProjectPlanApprovalDO effectiveUpdate = updateCaptor.getValue();
        assertEquals(dbPlanApproval.getContent(), effectiveUpdate.getContent());
        assertEquals(dbPlanApproval.getCustomData(), effectiveUpdate.getCustomData());
        assertEquals(dbPlanApproval.getRemark(), effectiveUpdate.getRemark());
        verify(projectCustomIndexService).refreshIndex(eq("project_plan_approval"), eq(100L),
                eq(dbPlanApproval.getCustomData()));
        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_update", 100L, 30L, 40L);
        assertEquals(dbPlanApproval.getContent(), operationLog.getAfterSnapshot().get("content"));
        assertEquals(dbPlanApproval.getCustomData(), operationLog.getAfterSnapshot().get("customData"));
        assertEquals(dbPlanApproval.getRemark(), operationLog.getAfterSnapshot().get("remark"));
        assertEquals(dbPlanApproval.getRemark(), operationLog.getRemark());
    }

    @Test
    void testUpdatePlanApproval_missingIdFailsBeforeMapper() {
        ProjectPlanApprovalSaveReqVO reqVO = saveReqVO();

        assertServiceException(() -> projectPlanApprovalService.updatePlanApproval(30L, 40L, reqVO),
                PLAN_APPROVAL_NOT_EXISTS);

        verify(projectPlanApprovalMapper, never()).selectByIdForUpdate(any());
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testSubmitPlanApproval_successCreatesProcessMarksProcessingAndLogs() {
        Long id = 100L;
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(400L));
        ProjectPlanApprovalDO planApproval = draftPlan(id);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(id))).thenReturn(planApproval);
        when(projectApplicationProcessConfigService.getPlanApprovalProcessKey()).thenReturn("custom_plan_flow");
        when(processInstanceApi.createProcessInstance(eq(30L), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("plan-process-1");
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.submitPlanApproval(30L, 40L, id, assignees);

        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> processCaptor =
                ArgumentCaptor.forClass(BpmProcessInstanceCreateReqDTO.class);
        verify(processInstanceApi).createProcessInstance(eq(30L), processCaptor.capture());
        assertEquals("custom_plan_flow", processCaptor.getValue().getProcessDefinitionKey());
        assertEquals(String.valueOf(id), processCaptor.getValue().getBusinessKey());
        assertEquals(id, processCaptor.getValue().getVariables().get("planApprovalId"));
        assertEquals("JH-001", processCaptor.getValue().getVariables().get("planNo"));
        assertEquals(20L, processCaptor.getValue().getVariables().get("projectId"));
        assertEquals(2001L, processCaptor.getValue().getVariables().get("sourceId"));
        assertEquals("material", processCaptor.getValue().getVariables().get("planType"));
        assertEquals("华东维修材料有限公司", processCaptor.getValue().getVariables().get("supplier"));
        assertEquals(new BigDecimal("1200.00"), processCaptor.getValue().getVariables().get("amount"));
        assertEquals(new BigDecimal("1500.00"), processCaptor.getValue().getVariables().get("budget"));
        assertEquals("维修项目需要补充材料", processCaptor.getValue().getVariables().get("reason"));
        assertEquals(Collections.singletonList("file-1"),
                processCaptor.getValue().getVariables().get("attachmentUrls"));
        assertEquals(30L, processCaptor.getValue().getVariables().get("applicantUserId"));
        assertEquals(40L, processCaptor.getValue().getVariables().get("applicantDeptId"));
        assertEquals(assignees, processCaptor.getValue().getStartUserSelectAssignees());
        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), updateCaptor.getValue().getStatus());
        assertEquals("plan-process-1", updateCaptor.getValue().getProcessInstanceId());
        assertNotNull(updateCaptor.getValue().getSubmitTime());
        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_submit", id, 30L, 40L);
        assertEquals(null, operationLog.getReason());
        assertEquals("一期计划", operationLog.getRemark());
        assertPlanApprovalSnapshot(operationLog.getBeforeSnapshot(),
                ProjectApprovalStatusEnum.DRAFT.getStatus(), null);
        assertPlanApprovalSnapshot(operationLog.getAfterSnapshot(),
                ProjectApprovalStatusEnum.PROCESSING.getStatus(), "plan-process-1");
    }

    @Test
    void testSubmitPlanApproval_updateZeroFailsWithoutSuccessLog() {
        Long id = 100L;
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(id))).thenReturn(draftPlan(id));
        when(projectApplicationProcessConfigService.getPlanApprovalProcessKey()).thenReturn("custom_plan_flow");
        when(processInstanceApi.createProcessInstance(eq(30L), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("plan-process-1");
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(0);

        assertPersistenceFailure(() -> projectPlanApprovalService.submitPlanApproval(30L, 40L, id, null),
                "submitPlanApproval.updateStatus", 0);

        verify(processInstanceApi).createProcessInstance(eq(30L), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdatePlanApproval_nonSingleUpdateRowCountFailsBeforeDownstreamSideEffects(int updatedRows) {
        ProjectPlanApprovalSaveReqVO reqVO = saveReqVO();
        reqVO.setId(100L);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(draftPlan(100L));
        when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(updatedRows);

        assertServiceException(() -> projectPlanApprovalService.updatePlanApproval(30L, 40L, reqVO),
                PLAN_APPROVAL_STATUS_INVALID);

        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testSubmitPlanApproval_updateTwoFailsWithoutSuccessLog() {
        Long id = 100L;
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(id))).thenReturn(draftPlan(id));
        when(projectApplicationProcessConfigService.getPlanApprovalProcessKey()).thenReturn("custom_plan_flow");
        when(processInstanceApi.createProcessInstance(eq(30L), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("plan-process-1");
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(2);

        assertPersistenceFailure(() -> projectPlanApprovalService.submitPlanApproval(30L, 40L, id, null),
                "submitPlanApproval.updateStatus", 2);

        verify(processInstanceApi).createProcessInstance(eq(30L), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testSubmitPlanApproval_missingProcessKeyFailsWithoutStateChange() {
        Long id = 100L;
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(id))).thenReturn(draftPlan(id));
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                .exception(PROCESS_CONFIG_KEY_EMPTY))
                .when(projectApplicationProcessConfigService).getPlanApprovalProcessKey();

        assertServiceException(() -> projectPlanApprovalService.submitPlanApproval(30L, 40L, id, null),
                PROCESS_CONFIG_KEY_EMPTY);
        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testSubmitPlanApproval_submittedVersionCannotStartSecondProcess() {
        Long id = 100L;
        ProjectPlanApprovalDO planApproval = draftPlan(id);
        planApproval.setProcessInstanceId("old-process");
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(id))).thenReturn(planApproval);

        assertServiceException(() -> projectPlanApprovalService.submitPlanApproval(30L, 40L, id, null),
                PLAN_APPROVAL_STATUS_INVALID);
        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
    }

    @Test
    void testApprovePlanApproval_successMarksApprovedAndLogsOperatorAndOpinion() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.approvePlanApproval("plan-process-1", 30L, "  同意，按计划执行  ");

        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(updateCaptor.capture());
        assertEquals(100L, updateCaptor.getValue().getId());
        assertEquals(ProjectApprovalStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
        assertNotNull(updateCaptor.getValue().getApproveTime());
        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_approve", 100L, 30L, null);
        assertEquals(null, operationLog.getReason());
        assertEquals("同意，按计划执行", operationLog.getRemark());
        assertPlanApprovalSnapshot(operationLog.getBeforeSnapshot(),
                ProjectApprovalStatusEnum.PROCESSING.getStatus(), "plan-process-1");
        assertPlanApprovalSnapshot(operationLog.getAfterSnapshot(),
                ProjectApprovalStatusEnum.APPROVED.getStatus(), "plan-process-1");
    }

    @Test
    void testApprovePlanApproval_updateZeroFailsWithoutSuccessLog() {
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(processingPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(0);

        assertPersistenceFailure(
                () -> projectPlanApprovalService.approvePlanApproval("plan-process-1", 30L, "同意"),
                "approvePlanApproval.updateStatus", 0);

        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testApprovePlanApproval_updateTwoFailsWithoutSuccessLog() {
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(processingPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(2);

        assertPersistenceFailure(
                () -> projectPlanApprovalService.approvePlanApproval("plan-process-1", 30L, "同意"),
                "approvePlanApproval.updateStatus", 2);

        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testApprovePlanApproval_alreadyApprovedReturnsWithoutSideEffects() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(ProjectApprovalStatusEnum.APPROVED.getStatus());
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(planApproval);

        projectPlanApprovalService.approvePlanApproval("plan-process-1", 30L, "  同意  ");

        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testApprovePlanApproval_rejectedStatusFailsLoud() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(ProjectApprovalStatusEnum.REJECTED.getStatus());
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(planApproval);

        assertServiceException(
                () -> projectPlanApprovalService.approvePlanApproval("plan-process-1", 30L, "同意"),
                PLAN_APPROVAL_STATUS_INVALID);

        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testApprovePlanApproval_blankOpinionIsNormalizedToEmptyRemark() {
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(processingPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.approvePlanApproval("plan-process-1", 30L, "  \t  ");

        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_approve", 100L, 30L, null);
        assertEquals(null, operationLog.getReason());
        assertEquals("", operationLog.getRemark());
    }

    @Test
    void testApprovePlanApproval_fiveHundredEmojiOpinionIsAcceptedAfterTrim() {
        String normalizedOpinion = String.join("", Collections.nCopies(500, SUPPLEMENTARY_EMOJI));
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(processingPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.approvePlanApproval("plan-process-1", 30L, "  " + normalizedOpinion + "  ");

        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_approve", 100L, 30L, null);
        assertEquals(null, operationLog.getReason());
        assertEquals(normalizedOpinion, operationLog.getRemark());
        assertEquals(500, operationLog.getRemark().codePointCount(0, operationLog.getRemark().length()));
    }

    @Test
    void testApprovePlanApproval_fiveHundredOneEmojiOpinionFailsBeforeSideEffects() {
        String approvalOpinion = "  "
                + String.join("", Collections.nCopies(501, SUPPLEMENTARY_EMOJI)) + "  ";

        assertServiceException(
                () -> projectPlanApprovalService.approvePlanApproval("plan-process-1", 30L, approvalOpinion),
                PLAN_APPROVAL_REASON_TOO_LONG);

        verify(projectPlanApprovalMapper, never()).selectByProcessInstanceIdForUpdate(anyString());
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testRejectPlanApproval_successMarksRejectedWithoutBusinessSideEffects() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.rejectPlanApproval("plan-process-1", 30L, "  预算超限  ");

        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.REJECTED.getStatus(), updateCaptor.getValue().getStatus());
        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_reject", 100L, 30L, null);
        assertEquals("预算超限", operationLog.getReason());
        assertEquals(null, operationLog.getRemark());
        assertPlanApprovalSnapshot(operationLog.getBeforeSnapshot(),
                ProjectApprovalStatusEnum.PROCESSING.getStatus(), "plan-process-1");
        assertPlanApprovalSnapshot(operationLog.getAfterSnapshot(),
                ProjectApprovalStatusEnum.REJECTED.getStatus(), "plan-process-1");
    }

    @Test
    void testRejectPlanApproval_updateZeroFailsWithoutSuccessLog() {
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(processingPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(0);

        assertPersistenceFailure(
                () -> projectPlanApprovalService.rejectPlanApproval("plan-process-1", 30L, "预算超限"),
                "rejectPlanApproval.updateStatus", 0);

        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testRejectPlanApproval_updateTwoFailsWithoutSuccessLog() {
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(processingPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(2);

        assertPersistenceFailure(
                () -> projectPlanApprovalService.rejectPlanApproval("plan-process-1", 30L, "预算超限"),
                "rejectPlanApproval.updateStatus", 2);

        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testRejectPlanApproval_alreadyRejectedReturnsWithoutSideEffects() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(ProjectApprovalStatusEnum.REJECTED.getStatus());
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(planApproval);

        projectPlanApprovalService.rejectPlanApproval("plan-process-1", 30L, "  预算超限  ");

        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testRejectPlanApproval_approvedStatusFailsLoud() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(ProjectApprovalStatusEnum.APPROVED.getStatus());
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(planApproval);

        assertServiceException(
                () -> projectPlanApprovalService.rejectPlanApproval("plan-process-1", 30L, "预算超限"),
                PLAN_APPROVAL_STATUS_INVALID);

        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verifyNoInteractions(processInstanceApi, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testRejectPlanApproval_fiveHundredEmojiReasonIsAcceptedAfterTrim() {
        String normalizedReason = String.join("", Collections.nCopies(500, SUPPLEMENTARY_EMOJI));
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        when(projectPlanApprovalMapper.selectByProcessInstanceIdForUpdate(eq("plan-process-1")))
                .thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.rejectPlanApproval("plan-process-1", 30L, "  " + normalizedReason + "  ");

        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_reject", 100L, 30L, null);
        assertEquals(normalizedReason, operationLog.getReason());
        assertEquals(null, operationLog.getRemark());
        assertEquals(500, operationLog.getReason().codePointCount(0, operationLog.getReason().length()));
    }

    @Test
    void testRejectPlanApproval_blankReasonFailsBeforeSideEffects() {
        assertServiceException(() -> projectPlanApprovalService.rejectPlanApproval("plan-process-1", 30L, "  "),
                PLAN_APPROVAL_REASON_REQUIRED);

        verify(projectPlanApprovalMapper, never()).selectByProcessInstanceIdForUpdate(anyString());
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testRejectPlanApproval_fiveHundredOneEmojiReasonFailsBeforeSideEffects() {
        String reason = "  " + String.join("", Collections.nCopies(501, SUPPLEMENTARY_EMOJI)) + "  ";

        assertServiceException(() -> projectPlanApprovalService.rejectPlanApproval("plan-process-1", 30L, reason),
                PLAN_APPROVAL_REASON_TOO_LONG);

        verify(projectPlanApprovalMapper, never()).selectByProcessInstanceIdForUpdate(anyString());
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testWithdrawPlanApproval_successCancelsProcessAndMarksWithdrawn() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "  计划调整  ");

        verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(30L), eq("plan-process-1"), eq("计划调整"));
        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.WITHDRAWN.getStatus(), updateCaptor.getValue().getStatus());
        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_withdraw", 100L, 30L, 40L);
        assertEquals("计划调整", operationLog.getReason());
        assertEquals(null, operationLog.getRemark());
        assertPlanApprovalSnapshot(operationLog.getBeforeSnapshot(),
                ProjectApprovalStatusEnum.PROCESSING.getStatus(), "plan-process-1");
        assertPlanApprovalSnapshot(operationLog.getAfterSnapshot(),
                ProjectApprovalStatusEnum.WITHDRAWN.getStatus(), "plan-process-1");
    }

    @Test
    void testWithdrawPlanApproval_submittedWithoutMarkerIsAllowed() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(ProjectApprovalStatusEnum.SUBMITTED.getStatus());
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "  计划调整  ");

        verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(30L), eq("plan-process-1"), eq("计划调整"));
        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.WITHDRAWN.getStatus(), updateCaptor.getValue().getStatus());
        verifyOperationLog("plan_withdraw", 100L, 30L, 40L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "approved", "confirmed", "rejected", "withdrawn", "canceled",
            "superseded", "voided"})
    void testWithdrawPlanApproval_nonWithdrawableStatusFailsWithoutSideEffects(String status) {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setStatus(status);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);

        assertServiceException(
                () -> projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "撤回原因"),
                PLAN_APPROVAL_STATUS_INVALID);

        verify(processInstanceApi, never()).cancelProcessInstanceByAdmin(any(), anyString(), anyString());
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"firstNodeCompletedAt", "firstNodeTaskId", "firstNodeDefinitionKey"})
    void testWithdrawPlanApproval_anyNodeMarkerRejectsBeforeSideEffects(String marker) {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        setMarker(planApproval, marker);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);

        assertServiceException(
                () -> projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "计划调整"),
                PLAN_APPROVAL_NODE_ALREADY_PROCESSED);

        verify(processInstanceApi, never()).cancelProcessInstanceByAdmin(any(), anyString(), anyString());
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCancelPlanApproval_draftIsCanceledAndLoggedWithoutBpm() {
        ProjectPlanApprovalDO planApproval = draftPlan(100L);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.cancelPlanApproval(30L, 40L, 100L, "  取消原因  ");

        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(projectPlanApprovalMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_cancel", 100L, 30L, 40L);
        assertEquals("取消计划审批", operationLog.getActionName());
        assertEquals("取消原因", operationLog.getReason());
        ProjectPlanApprovalDO expectedBefore = draftPlan(100L);
        assertEquals(toPlanApprovalSnapshot(expectedBefore), operationLog.getBeforeSnapshot());
        Map<String, Object> expectedAfter = toPlanApprovalSnapshot(expectedBefore);
        expectedAfter.put("status", ProjectApprovalStatusEnum.CANCELED.getStatus());
        assertEquals(expectedAfter, operationLog.getAfterSnapshot());
        verifyNoInteractions(processInstanceApi);
    }

    @Test
    void testCancelPlanApproval_operationSnapshotsRetainAttachmentValues() {
        List<String> attachmentUrls = new java.util.ArrayList<>(Collections.singletonList("file-1"));
        ProjectPlanApprovalDO planApproval = draftPlan(100L);
        planApproval.setAttachmentUrls(attachmentUrls);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);

        projectPlanApprovalService.cancelPlanApproval(30L, 40L, 100L, "取消原因");

        ProjectOperationLogCreateReqDTO operationLog = verifyOperationLog("plan_cancel", 100L, 30L, 40L);
        attachmentUrls.add("file-2");
        assertEquals(Collections.singletonList("file-1"), operationLog.getBeforeSnapshot().get("attachmentUrls"));
        assertEquals(Collections.singletonList("file-1"), operationLog.getAfterSnapshot().get("attachmentUrls"));
    }

    @Test
    void testCancelPlanApproval_repeatedCanceledPlanFailsWithoutSideEffects() {
        ProjectPlanApprovalDO planApproval = draftPlan(100L);
        planApproval.setStatus(ProjectApprovalStatusEnum.CANCELED.getStatus());
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);

        assertServiceException(
                () -> projectPlanApprovalService.cancelPlanApproval(30L, 40L, 100L, "重复取消"),
                PLAN_APPROVAL_STATUS_INVALID);

        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verifyNoInteractions(processInstanceApi, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"submitted", "processing", "approved", "rejected", "withdrawn", "canceled"})
    void testCancelPlanApproval_nonDraftStatusFailsWithoutBusinessSideEffects(String status) {
        ProjectPlanApprovalDO planApproval = draftPlan(100L);
        planApproval.setStatus(status);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);

        assertServiceException(
                () -> projectPlanApprovalService.cancelPlanApproval(30L, 40L, 100L, "取消原因"),
                PLAN_APPROVAL_STATUS_INVALID);

        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verifyNoInteractions(processInstanceApi, projectOperationLogService);
    }

    @Test
    void testCancelPlanApproval_updateFailureDoesNotWriteSuccessLog() {
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(draftPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(0);

        assertPersistenceFailure(
                () -> projectPlanApprovalService.cancelPlanApproval(30L, 40L, 100L, "取消原因"),
                "cancelPlanApproval.updateStatus", 0);

        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        verifyNoInteractions(processInstanceApi);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void testWithdrawPlanApproval_missingProcessInstanceFailsBeforeBpm(String processInstanceId) {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        planApproval.setProcessInstanceId(processInstanceId);
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);

        assertServiceException(
                () -> projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "撤回原因"),
                PLAN_APPROVAL_STATUS_INVALID);

        verifyNoInteractions(processInstanceApi, projectOperationLogService);
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
    }

    @Test
    void testWithdrawPlanApproval_bpmFailurePropagatesBeforeBusinessWrites() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        RuntimeException failure = new RuntimeException("bpm cancel failed");
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);
        doThrow(failure).when(processInstanceApi)
                .cancelProcessInstanceByAdmin(eq(30L), eq("plan-process-1"), eq("撤回原因"));

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "撤回原因"));

        assertSame(failure, actual);
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testWithdrawPlanApproval_operationLogFailurePropagatesAfterSingleUpdate() {
        ProjectPlanApprovalDO planApproval = processingPlan(100L);
        RuntimeException failure = new RuntimeException("operation log failed");
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(planApproval);
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);
        doThrow(failure).when(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "撤回原因"));

        assertSame(failure, actual);
        verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(30L), eq("plan-process-1"), eq("撤回原因"));
    }

    @Test
    void testWithdrawPlanApproval_updateZeroFailsWithoutSuccessLog() {
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(processingPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(0);

        assertPersistenceFailure(
                () -> projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "计划调整"),
                "withdrawPlanApproval.updateStatus", 0);

        verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(30L), eq("plan-process-1"), eq("计划调整"));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testWithdrawPlanApproval_updateTwoFailsWithoutSuccessLog() {
        when(projectPlanApprovalMapper.selectByIdForUpdate(eq(100L))).thenReturn(processingPlan(100L));
        when(projectPlanApprovalMapper.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(2);

        assertPersistenceFailure(
                () -> projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "  计划调整  "),
                "withdrawPlanApproval.updateStatus", 2);

        verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(30L), eq("plan-process-1"), eq("计划调整"));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testWithdrawPlanApproval_blankReasonFailsBeforeSideEffects() {
        assertServiceException(() -> projectPlanApprovalService.withdrawPlanApproval(30L, 40L, 100L, "  "),
                PLAN_APPROVAL_REASON_REQUIRED);

        verify(projectPlanApprovalMapper, never()).selectByIdForUpdate(any());
        verify(processInstanceApi, never()).cancelProcessInstanceByAdmin(any(), anyString(), anyString());
        verify(projectPlanApprovalMapper, never()).updateById(any(ProjectPlanApprovalDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testValidatePlanApproval_notExists() {
        assertServiceException(() -> projectPlanApprovalService.validatePlanApproval(100L),
                PLAN_APPROVAL_NOT_EXISTS);
    }

    @Test
    void testGetPlanApprovalPage_mapsControllerRequestToServiceDto() {
        ProjectPlanApprovalPageReqVO pageReqVO = new ProjectPlanApprovalPageReqVO();
        pageReqVO.setPageNo(3);
        pageReqVO.setPageSize(25);
        pageReqVO.setPlanNo("JH-2026-001");
        pageReqVO.setProjectId(20L);
        pageReqVO.setPlanType("material");
        pageReqVO.setStatus("processing");
        pageReqVO.setApplicantUserId(30L);
        pageReqVO.setApplicantDeptId(40L);
        PageResult<ProjectPlanApprovalDO> pageResult =
                new PageResult<>(Collections.singletonList(ProjectPlanApprovalDO.builder().id(100L).build()), 1L);
        when(projectPlanApprovalMapper.selectPage(any(ProjectPlanApprovalPageDTO.class))).thenReturn(pageResult);

        PageResult<ProjectPlanApprovalDO> result = projectPlanApprovalService.getPlanApprovalPage(pageReqVO);

        assertPojoEquals(pageResult, result);
        ArgumentCaptor<ProjectPlanApprovalPageDTO> queryCaptor =
                ArgumentCaptor.forClass(ProjectPlanApprovalPageDTO.class);
        verify(projectPlanApprovalMapper).selectPage(queryCaptor.capture());
        ProjectPlanApprovalPageDTO query = queryCaptor.getValue();
        assertEquals(3, query.getPageNo());
        assertEquals(25, query.getPageSize());
        assertEquals("JH-2026-001", query.getPlanNo());
        assertEquals(20L, query.getProjectId());
        assertEquals("material", query.getPlanType());
        assertEquals("processing", query.getStatus());
        assertEquals(30L, query.getApplicantUserId());
        assertEquals(40L, query.getApplicantDeptId());
    }

    private ProjectPlanApprovalSaveReqVO saveReqVO() {
        ProjectPlanApprovalSaveReqVO reqVO = new ProjectPlanApprovalSaveReqVO();
        reqVO.setPlanNo("JH-001");
        reqVO.setProjectId(20L);
        reqVO.setSourceId(2001L);
        reqVO.setPlanType("material");
        reqVO.setSupplier("华东维修材料有限公司");
        reqVO.setAmount(new BigDecimal("1200.00"));
        reqVO.setBudget(new BigDecimal("1500.00"));
        reqVO.setContent("采购维修材料");
        reqVO.setReason("维修项目需要补充材料");
        reqVO.setAttachmentUrls(Collections.singletonList("file-1"));
        reqVO.setCustomData(Collections.singletonMap("urgent", true));
        reqVO.setRemark("一期计划");
        return reqVO;
    }

    private ProjectPlanApprovalDO draftPlan(Long id) {
        return ProjectPlanApprovalDO.builder()
                .id(id)
                .planNo("JH-001")
                .projectId(20L)
                .sourceId(2001L)
                .planType("material")
                .supplier("华东维修材料有限公司")
                .amount(new BigDecimal("1200.00"))
                .budget(new BigDecimal("1500.00"))
                .status(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .applicantUserId(30L)
                .applicantDeptId(40L)
                .content("采购维修材料")
                .reason("维修项目需要补充材料")
                .attachmentUrls(Collections.singletonList("file-1"))
                .customData(Collections.singletonMap("urgent", true))
                .remark("一期计划")
                .build();
    }

    private void setMarker(ProjectPlanApprovalDO planApproval, String marker) {
        if ("firstNodeCompletedAt".equals(marker)) {
            planApproval.setFirstNodeCompletedAt(LocalDateTime.of(2026, 8, 13, 10, 0));
        } else if ("firstNodeTaskId".equals(marker)) {
            planApproval.setFirstNodeTaskId("first-task");
        } else {
            planApproval.setFirstNodeDefinitionKey("ApproveNode_First");
        }
    }

    private ProjectPlanApprovalDO processingPlan(Long id) {
        ProjectPlanApprovalDO planApproval = draftPlan(id);
        planApproval.setStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus());
        planApproval.setProcessInstanceId("plan-process-1");
        return planApproval;
    }

    private ProjectOperationLogCreateReqDTO verifyOperationLog(String actionType, Long bizId, Long operatorUserId,
            Long operatorDeptId) {
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertEquals("project_plan_approval", logCaptor.getValue().getObjectCode());
        assertEquals(actionType, logCaptor.getValue().getActionType());
        assertEquals(bizId, logCaptor.getValue().getBizId());
        assertEquals(20L, logCaptor.getValue().getProjectId());
        assertEquals(operatorUserId, logCaptor.getValue().getOperatorUserId());
        assertEquals(operatorDeptId, logCaptor.getValue().getOperatorDeptId());
        return logCaptor.getValue();
    }

    private void assertPlanApprovalSnapshot(Map<String, Object> snapshot, String status, String processInstanceId) {
        assertNotNull(snapshot);
        assertTrue(snapshot.containsKey("status"));
        assertTrue(snapshot.containsKey("processInstanceId"));
        assertEquals(status, snapshot.get("status"));
        assertEquals(processInstanceId, snapshot.get("processInstanceId"));
    }

    private Map<String, Object> toPlanApprovalSnapshot(ProjectPlanApprovalDO planApproval) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", planApproval.getId());
        snapshot.put("planNo", planApproval.getPlanNo());
        snapshot.put("projectId", planApproval.getProjectId());
        snapshot.put("sourceId", planApproval.getSourceId());
        snapshot.put("planType", planApproval.getPlanType());
        snapshot.put("supplier", planApproval.getSupplier());
        snapshot.put("amount", planApproval.getAmount());
        snapshot.put("taxRate", planApproval.getTaxRate());
        snapshot.put("netAmount", planApproval.getNetAmount());
        snapshot.put("budget", planApproval.getBudget());
        snapshot.put("budgetTaxRate", planApproval.getBudgetTaxRate());
        snapshot.put("netBudget", planApproval.getNetBudget());
        snapshot.put("status", planApproval.getStatus());
        snapshot.put("processInstanceId", planApproval.getProcessInstanceId());
        snapshot.put("applicantUserId", planApproval.getApplicantUserId());
        snapshot.put("applicantDeptId", planApproval.getApplicantDeptId());
        snapshot.put("submitTime", planApproval.getSubmitTime());
        snapshot.put("approveTime", planApproval.getApproveTime());
        snapshot.put("content", planApproval.getContent());
        snapshot.put("reason", planApproval.getReason());
        snapshot.put("attachmentUrls", planApproval.getAttachmentUrls());
        snapshot.put("customData", planApproval.getCustomData());
        snapshot.put("remark", planApproval.getRemark());
        return snapshot;
    }

    private void assertCompletePlanApprovalSnapshot(Map<String, Object> actual, Map<String, Object> expected) {
        assertNotNull(actual);
        expected.forEach((field, value) -> {
            assertTrue(actual.containsKey(field), () -> "missing snapshot field: " + field);
            assertEquals(value, actual.get(field), field);
        });
    }

    private void assertPersistenceFailure(Executable executable, String operation, int actualRows) {
        IllegalStateException error = assertThrows(IllegalStateException.class, executable);
        assertEquals("Persistence write failed: operation=" + operation + ", actualRows=" + actualRows
                + ", expectedRows=1", error.getMessage());
    }

}
