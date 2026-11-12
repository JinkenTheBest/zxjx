package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDispatchActionEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessHandoverStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchRecordReqDTO;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.CannotAcquireLockException;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_ALREADY_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_FINAL_HANDOVER_ATTACHMENT_UNSUPPORTED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_OPERATOR_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_PROGRESS_INCOMPLETE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_TOPOLOGY_FROZEN;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectProcessTaskServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProcessTaskServiceImpl projectProcessTaskService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTemplateMapper projectProcessTemplateMapper;
    @Mock
    private ProjectProcessTemplateItemMapper projectProcessTemplateItemMapper;
    @Mock
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Mock
    private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @Mock
    private ProjectDispatchHistoryService projectDispatchHistoryService;
    @Mock
    private ProjectLifecycleService projectLifecycleService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @Mock
    private ProjectProcessHandoverService projectProcessHandoverService;
    @Mock
    private ProjectProcessProgressService projectProcessProgressService;
    @Mock
    private ProjectAcceptanceApplicationService projectAcceptanceApplicationService;
    @Mock
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @Mock
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;

    @Test
    void testGenerateFromTemplate_success() {
        Long projectId = 10L;
        Long templateId = 20L;
        when(projectBaseMapper.selectByIdForUpdate(eq(projectId)))
                .thenReturn(ProjectBaseDO.builder().id(projectId).build());
        when(projectProcessTemplateMapper.selectById(eq(templateId))).thenReturn(ProjectProcessTemplateDO.builder()
                .id(templateId).build());
        when(projectProcessTaskMapper.selectListByProjectId(eq(projectId))).thenReturn(Collections.emptyList());
        when(projectProcessTaskMapper.selectListByProjectIdAndTemplateId(eq(projectId), eq(templateId)))
                .thenReturn(Collections.emptyList());
        when(projectProcessTemplateItemMapper.selectListByTemplateId(eq(templateId))).thenReturn(Arrays.asList(
                templateItem(100L, "disassemble", "拆解", 1, "40.0000"),
                templateItem(101L, "assemble", "装配", 2, "60.0000")));

        projectProcessTaskService.generateFromTemplate(projectId, templateId);

        ArgumentCaptor<List<ProjectProcessTaskDO>> taskCaptor = taskListCaptor();
        verify(projectProcessTaskMapper).insertBatch(taskCaptor.capture());
        assertEquals(2, taskCaptor.getValue().size());
        ProjectProcessTaskDO firstTask = taskCaptor.getValue().get(0);
        assertEquals(projectId, firstTask.getProjectId());
        assertEquals(100L, firstTask.getTemplateItemId());
        assertEquals("disassemble", firstTask.getProcessCode());
        assertEquals(ProjectProcessStatusEnum.PENDING.getStatus(), firstTask.getStatus());
        assertBigDecimal("0.0000", firstTask.getProgressPercent());
        verify(projectProcessProgressService).recalculateProjectProgress(eq(projectId));
    }

    @Test
    void testGenerateFromTemplate_projectNotExists() {
        assertServiceException(() -> projectProcessTaskService.generateFromTemplate(10L, 20L), PROJECT_NOT_EXISTS);
    }

    @Test
    void testGenerateFromTemplate_templateNotExists() {
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L).build());

        assertServiceException(() -> projectProcessTaskService.generateFromTemplate(10L, 20L),
                PROCESS_TEMPLATE_NOT_EXISTS);
    }

    @Test
    void testGenerateFromTemplate_alreadyExists() {
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L).build());
        when(projectProcessTemplateMapper.selectById(eq(20L))).thenReturn(ProjectProcessTemplateDO.builder()
                .id(20L).build());
        when(projectProcessTaskMapper.selectListByProjectId(eq(10L))).thenReturn(Collections.emptyList());
        when(projectProcessTaskMapper.selectListByProjectIdAndTemplateId(eq(10L), eq(20L)))
                .thenReturn(Collections.singletonList(ProjectProcessTaskDO.builder().id(30L).build()));

        assertServiceException(() -> projectProcessTaskService.generateFromTemplate(10L, 20L),
                PROCESS_TASK_ALREADY_EXISTS);
    }

    @Test
    void testGenerateFromTemplate_itemEmpty() {
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L).build());
        when(projectProcessTemplateMapper.selectById(eq(20L))).thenReturn(ProjectProcessTemplateDO.builder()
                .id(20L).build());
        when(projectProcessTaskMapper.selectListByProjectId(eq(10L))).thenReturn(Collections.emptyList());
        when(projectProcessTaskMapper.selectListByProjectIdAndTemplateId(eq(10L), eq(20L)))
                .thenReturn(Collections.emptyList());
        when(projectProcessTemplateItemMapper.selectListByTemplateId(eq(20L))).thenReturn(Collections.emptyList());

        assertServiceException(() -> projectProcessTaskService.generateFromTemplate(10L, 20L),
                PROCESS_TEMPLATE_ITEM_EMPTY);
    }

    @Test
    void testGenerateFromTemplate_startedTopologyFrozen() {
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L).build());
        when(projectProcessTemplateMapper.selectById(eq(20L))).thenReturn(ProjectProcessTemplateDO.builder()
                .id(20L).build());
        when(projectProcessTaskMapper.selectListByProjectId(eq(10L))).thenReturn(Collections.singletonList(
                ProjectProcessTaskDO.builder()
                        .id(30L)
                        .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                        .build()));

        assertServiceException(() -> projectProcessTaskService.generateFromTemplate(10L, 20L),
                PROCESS_TASK_TOPOLOGY_FROZEN);

        verify(projectProcessTaskMapper, never()).insertBatch(any());
        verifyNoInteractions(projectProcessProgressService);
    }

    @Test
    void testGenerateFromTemplate_allPendingAllowsDifferentTemplate() {
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L).build());
        when(projectProcessTemplateMapper.selectById(eq(20L))).thenReturn(ProjectProcessTemplateDO.builder()
                .id(20L).build());
        when(projectProcessTaskMapper.selectListByProjectId(eq(10L))).thenReturn(Collections.singletonList(
                ProjectProcessTaskDO.builder()
                        .id(30L)
                        .templateId(19L)
                        .status(ProjectProcessStatusEnum.PENDING.getStatus())
                        .build()));
        when(projectProcessTaskMapper.selectListByProjectIdAndTemplateId(eq(10L), eq(20L)))
                .thenReturn(Collections.emptyList());
        when(projectProcessTemplateItemMapper.selectListByTemplateId(eq(20L))).thenReturn(Collections.singletonList(
                templateItem(100L, "assemble", "装配", 2, "100.0000")));

        projectProcessTaskService.generateFromTemplate(10L, 20L);

        verify(projectProcessTaskMapper).insertBatch(any());
        verify(projectProcessProgressService).recalculateProjectProgress(eq(10L));
    }

    @Test
    void testAssignProcessTask_success() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(10L, ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessTaskService.assignProcessTask(100L, 200L, 300L, 40L, "派工");

        ArgumentCaptor<ProjectProcessTaskDO> taskCaptor = ArgumentCaptor.forClass(ProjectProcessTaskDO.class);
        verify(projectProcessTaskMapper).updateById(taskCaptor.capture());
        assertEquals(100L, taskCaptor.getValue().getId());
        assertEquals(200L, taskCaptor.getValue().getOwnerDeptId());
        assertEquals(300L, taskCaptor.getValue().getOwnerUserId());
    }

    @Test
    void testAssignProcessTask_recordsProgressAndImmutableBeforeAfterSnapshots() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(11L)
                .ownerUserId(12L)
                .processCode("cut")
                .processName("切割")
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .progressPercent(new BigDecimal("35.5000"))
                .customData(new LinkedHashMap<>(Collections.singletonMap("stage", "before")))
                .remark("待料")
                .build();
        mockProjectThenTaskLock(task, project(10L, ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);
        when(projectDispatchHistoryService.hasEffectiveDispatchHistory(100L, 11L, 12L)).thenReturn(true);
        when(projectDispatchHistoryService.recordDispatch(any(ProjectDispatchRecordReqDTO.class))).thenReturn(501L);

        projectProcessTaskService.assignProcessTask(100L, 21L, 22L, 40L, "改派");

        ArgumentCaptor<ProjectDispatchRecordReqDTO> historyCaptor =
                ArgumentCaptor.forClass(ProjectDispatchRecordReqDTO.class);
        verify(projectDispatchHistoryService).recordDispatch(historyCaptor.capture());
        ProjectDispatchRecordReqDTO record = historyCaptor.getValue();
        assertEquals(new BigDecimal("35.5000"), record.getTransferProgress());
        assertEquals(12L, record.getBeforeSnapshot().get("ownerUserId"));
        assertEquals(21L, record.getAfterSnapshot().get("ownerDeptId"));
        assertEquals(22L, record.getAfterSnapshot().get("ownerUserId"));
        assertEquals("切割", record.getBeforeSnapshot().get("processName"));
        assertEquals("待料", record.getAfterSnapshot().get("remark"));
        assertNotSame(task.getCustomData(), record.getBeforeSnapshot().get("customData"));
    }

    @Test
    void testAssignProcessTask_locksProjectBeforeTask() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(task.getProjectId())
                .status(ProjectMainStatusEnum.DISPATCHED.getStatus())
                .build();
        when(projectProcessTaskMapper.selectById(eq(task.getId()))).thenReturn(task);
        when(projectBaseMapper.selectByIdForUpdate(eq(task.getProjectId()))).thenReturn(project);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);
        when(projectDispatchHistoryService.recordDispatch(any(ProjectDispatchRecordReqDTO.class))).thenReturn(503L);

        projectProcessTaskService.assignProcessTask(task.getId(), 20L, 30L, 40L, "派工");

        InOrder lockOrder = inOrder(projectProcessTaskMapper, projectBaseMapper);
        lockOrder.verify(projectProcessTaskMapper).selectById(eq(task.getId()));
        lockOrder.verify(projectBaseMapper).selectByIdForUpdate(eq(task.getProjectId()));
        lockOrder.verify(projectProcessTaskMapper).selectByIdForUpdate(eq(task.getId()));
    }

    @Test
    void testAssignProcessTask_recordsDispatchHistoryWhenUnassigned() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .progressPercent(new BigDecimal("12.2500"))
                .build();
        mockProjectThenTaskLock(task, project(10L, ProjectMainStatusEnum.TECHNICAL_CONFIRMED));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);
        when(projectDispatchHistoryService.recordDispatch(any(ProjectDispatchRecordReqDTO.class))).thenReturn(500L);

        projectProcessTaskService.assignProcessTask(100L, 200L, 300L, 40L, "首次派工");

        verify(projectTechnicalPrepareService).validateProjectTechnicalConfirmed(eq(10L));
        ArgumentCaptor<ProjectDispatchRecordReqDTO> historyCaptor =
                ArgumentCaptor.forClass(ProjectDispatchRecordReqDTO.class);
        verify(projectDispatchHistoryService).recordDispatch(historyCaptor.capture());
        assertEquals(ProjectDispatchActionEnum.DISPATCH.getAction(), historyCaptor.getValue().getActionType());
        assertEquals(10L, historyCaptor.getValue().getProjectId());
        assertEquals(100L, historyCaptor.getValue().getProcessTaskId());
        assertEquals(200L, historyCaptor.getValue().getToOwnerDeptId());
        assertEquals(300L, historyCaptor.getValue().getToOwnerUserId());
        assertEquals(40L, historyCaptor.getValue().getOperatorUserId());
        assertEquals("首次派工", historyCaptor.getValue().getReason());
        assertEquals(new BigDecimal("12.2500"), historyCaptor.getValue().getTransferProgress());
        assertNotNull(historyCaptor.getValue().getBeforeSnapshot());
        assertNotNull(historyCaptor.getValue().getAfterSnapshot());
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_assign", 100L, 10L, 40L, "首次派工", null);
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), 100L, 10L,
                ProjectProcessStatusEnum.PENDING.getStatus(), null, null, null, null);
        assertTaskSnapshot(operationLog.getAfterSnapshot(), 100L, 10L,
                ProjectProcessStatusEnum.PENDING.getStatus(), 200L, 300L, null, null);
        assertEquals(500L, operationLog.getAfterSnapshot().get("dispatchHistoryId"));
        verifyLifecycleTarget(ProjectMainStatusEnum.PENDING_DISPATCH);
        verifyLifecycleTarget(ProjectMainStatusEnum.DISPATCHED);
    }

    @Test
    void testAssignProcessTask_recordsReassignHistoryWhenAlreadyAssigned() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(11L)
                .ownerUserId(12L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(10L, ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);
        when(projectDispatchHistoryService.hasEffectiveDispatchHistory(100L, 11L, 12L)).thenReturn(true);

        projectProcessTaskService.assignProcessTask(100L, 21L, 22L, 40L, "改派");

        ArgumentCaptor<ProjectDispatchRecordReqDTO> historyCaptor =
                ArgumentCaptor.forClass(ProjectDispatchRecordReqDTO.class);
        verify(projectDispatchHistoryService).recordDispatch(historyCaptor.capture());
        assertEquals(ProjectDispatchActionEnum.REASSIGN.getAction(), historyCaptor.getValue().getActionType());
        assertEquals(11L, historyCaptor.getValue().getFromOwnerDeptId());
        assertEquals(12L, historyCaptor.getValue().getFromOwnerUserId());
        assertEquals(21L, historyCaptor.getValue().getToOwnerDeptId());
        assertEquals(22L, historyCaptor.getValue().getToOwnerUserId());
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_assign", 100L, 10L, 40L, "改派", null);
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), 100L, 10L,
                ProjectProcessStatusEnum.PENDING.getStatus(), 11L, 12L, null, null);
        assertTaskSnapshot(operationLog.getAfterSnapshot(), 100L, 10L,
                ProjectProcessStatusEnum.PENDING.getStatus(), 21L, 22L, null, null);
    }

    @Test
    void testAssignProcessTask_technicalNotConfirmed() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(10L, ProjectMainStatusEnum.DISPATCHED));
        doThrow(exception(PROJECT_STATUS_PRECONDITION_FAILED)).when(projectTechnicalPrepareService)
                .validateProjectTechnicalConfirmed(eq(10L));

        assertServiceException(() -> projectProcessTaskService.assignProcessTask(100L, 200L, 300L, 40L, "派工"),
                PROJECT_STATUS_PRECONDITION_FAILED);
    }

    @Test
    void testAssignProcessTask_nullReasonAllowed() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessTaskService.assignProcessTask(task.getId(), 20L, 30L, 40L, null);

        verify(projectDispatchHistoryService).recordDispatch(argThat(record -> record.getReason() == null));
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_assign", task.getId(), task.getProjectId(), 40L, null, null);
        assertTaskSnapshot(operationLog.getAfterSnapshot(), task.getId(), task.getProjectId(),
                ProjectProcessStatusEnum.PENDING.getStatus(), 20L, 30L, null, null);
    }

    @Test
    void testAssignProcessTask_reasonAtMaxLengthAllowed() {
        String reason = paddedEmojiText(500);
        String normalizedReason = emojiText(500);
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessTaskService.assignProcessTask(task.getId(), 20L, 30L, 40L, reason);

        verify(projectDispatchHistoryService).recordDispatch(
                argThat(record -> normalizedReason.equals(record.getReason())));
        verifyTaskOperationLog("process_task_assign", task.getId(), task.getProjectId(), 40L,
                normalizedReason, null);
    }

    @Test
    void testAssignProcessTask_reasonTooLongFailsBeforeTaskLookup() {
        String reason = paddedEmojiText(501);

        assertServiceException(() -> projectProcessTaskService.assignProcessTask(
                100L, 20L, 30L, 40L, reason), PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectProcessTaskMapper, projectDispatchHistoryService, projectOperationLogService);
    }

    @Test
    void testAssignProcessTask_terminalStatusFailsBeforeMutation() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.DISPATCHED));

        assertServiceException(() -> projectProcessTaskService.assignProcessTask(
                task.getId(), 20L, 30L, 40L, "终态改派"), PROCESS_TASK_STATUS_INVALID);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectDispatchHistoryService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testAssignProcessTask_sameOwnerReplayIsNoOp() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectDispatchHistoryService.hasEffectiveDispatchHistory(
                eq(task.getId()), eq(task.getOwnerDeptId()), eq(task.getOwnerUserId()))).thenReturn(true);

        projectProcessTaskService.assignProcessTask(task.getId(), 20L, 30L, 40L, "重放");

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verify(projectDispatchHistoryService).hasEffectiveDispatchHistory(
                eq(task.getId()), eq(task.getOwnerDeptId()), eq(task.getOwnerUserId()));
        verify(projectDispatchHistoryService, never()).recordDispatch(any(ProjectDispatchRecordReqDTO.class));
        verifyNoInteractions(projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testAssignProcessTask_sameOwnerReplayRejectsPendingHandover() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessHandoverReviewMapper.selectPendingByRelatedTaskId(eq(task.getId())))
                .thenReturn(ProjectProcessHandoverReviewDO.builder()
                        .id(500L)
                        .status(ProjectProcessHandoverStatusEnum.PENDING.getStatus())
                        .build());

        assertServiceException(() -> projectProcessTaskService.assignProcessTask(
                task.getId(), task.getOwnerDeptId(), task.getOwnerUserId(), 40L, "重放"),
                PROCESS_HANDOVER_STATUS_INVALID);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verify(projectDispatchHistoryService, never()).hasEffectiveDispatchHistory(any(), any(), any());
        verify(projectDispatchHistoryService, never()).recordDispatch(any(ProjectDispatchRecordReqDTO.class));
        verifyNoInteractions(projectTechnicalPrepareService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testAssignProcessTask_defaultOwnerWithoutHistoryRecordsInitialDispatch() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectDispatchHistoryService.recordDispatch(any(ProjectDispatchRecordReqDTO.class))).thenReturn(501L);

        projectProcessTaskService.assignProcessTask(task.getId(), 20L, 30L, 40L, "首次派工");

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        ArgumentCaptor<ProjectDispatchRecordReqDTO> historyCaptor =
                ArgumentCaptor.forClass(ProjectDispatchRecordReqDTO.class);
        verify(projectDispatchHistoryService).recordDispatch(historyCaptor.capture());
        assertEquals(ProjectDispatchActionEnum.DISPATCH.getAction(), historyCaptor.getValue().getActionType());
        assertEquals(null, historyCaptor.getValue().getFromOwnerDeptId());
        assertEquals(null, historyCaptor.getValue().getFromOwnerUserId());
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_assign", task.getId(), task.getProjectId(), 40L, "首次派工", null);
        assertEquals(501L, operationLog.getAfterSnapshot().get("dispatchHistoryId"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testAssignProcessTask_nonSingleUpdateFailsBeforeDownstreamEffects(int actualRows) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.TECHNICAL_CONFIRMED));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessTaskService.assignProcessTask(task.getId(), 20L, 30L, 40L, "派工"));

        assertEquals("Persistence write failed: operation=assign process task, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verify(projectDispatchHistoryService).hasEffectiveDispatchHistory(eq(task.getId()), eq(null), eq(null));
        verify(projectDispatchHistoryService, never()).recordDispatch(any(ProjectDispatchRecordReqDTO.class));
        verifyNoInteractions(projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testSupplementProcessTask_recordsSupplementHistoryAndAuditSnapshot() {
        Map<String, Object> customData = new LinkedHashMap<>(Collections.singletonMap("stage", "supplement-before"));
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(100L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .progressPercent(new BigDecimal("42.1250"))
                .customData(customData)
                .build());
        when(projectDispatchHistoryService.recordDispatch(any(ProjectDispatchRecordReqDTO.class))).thenReturn(500L);

        projectProcessTaskService.supplementProcessTask(100L, 21L, 31L, 40L, "补派");

        ArgumentCaptor<ProjectDispatchRecordReqDTO> historyCaptor =
                ArgumentCaptor.forClass(ProjectDispatchRecordReqDTO.class);
        InOrder operationOrder = inOrder(projectTechnicalPrepareService, projectDispatchHistoryService,
                projectOperationLogService);
        operationOrder.verify(projectTechnicalPrepareService).validateProjectTechnicalConfirmed(eq(10L));
        operationOrder.verify(projectDispatchHistoryService).recordDispatch(historyCaptor.capture());
        operationOrder.verify(projectOperationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        assertEquals(ProjectDispatchActionEnum.SUPPLEMENT.getAction(), historyCaptor.getValue().getActionType());
        assertEquals(20L, historyCaptor.getValue().getFromOwnerDeptId());
        assertEquals(30L, historyCaptor.getValue().getFromOwnerUserId());
        assertEquals(21L, historyCaptor.getValue().getToOwnerDeptId());
        assertEquals(31L, historyCaptor.getValue().getToOwnerUserId());
        assertEquals(40L, historyCaptor.getValue().getOperatorUserId());
        assertEquals("补派", historyCaptor.getValue().getReason());
        assertEquals(new BigDecimal("42.1250"), historyCaptor.getValue().getTransferProgress());
        assertNotNull(historyCaptor.getValue().getBeforeSnapshot());
        assertNotNull(historyCaptor.getValue().getAfterSnapshot());
        assertNotSame(customData, historyCaptor.getValue().getBeforeSnapshot().get("customData"));
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_supplement", 100L, 10L, 40L, "补派", null);
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), 100L, 10L,
                ProjectProcessStatusEnum.PENDING.getStatus(), 20L, 30L, null, null);
        Map<String, Object> afterSnapshot = operationLog.getAfterSnapshot();
        assertEquals(3, afterSnapshot.size());
        assertEquals(500L, afterSnapshot.get("dispatchHistoryId"));
        assertEquals(21L, afterSnapshot.get("ownerDeptId"));
        assertEquals(31L, afterSnapshot.get("ownerUserId"));
        assertFalse(afterSnapshot.containsKey("customData"));
        assertFalse(afterSnapshot.containsKey("remark"));
        assertFalse(operationLog.getBeforeSnapshot().equals(afterSnapshot));
    }

    @Test
    void testSupplementProcessTask_technicalConfirmationFailureSkipsDispatchAndOperationLog() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);
        doThrow(exception(PROJECT_STATUS_PRECONDITION_FAILED)).when(projectTechnicalPrepareService)
                .validateProjectTechnicalConfirmed(eq(task.getProjectId()));

        assertServiceException(() -> projectProcessTaskService.supplementProcessTask(
                task.getId(), 21L, 31L, 40L, "补派"), PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectDispatchHistoryService, projectOperationLogService);
    }

    @Test
    void testSupplementProcessTask_dispatchHistoryFailureSkipsOperationLog() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        IllegalStateException dispatchFailure = new IllegalStateException("dispatch history failed");
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);
        when(projectDispatchHistoryService.recordDispatch(any(ProjectDispatchRecordReqDTO.class)))
                .thenThrow(dispatchFailure);

        IllegalStateException actualFailure = assertThrows(IllegalStateException.class,
                () -> projectProcessTaskService.supplementProcessTask(
                        task.getId(), 21L, 31L, 40L, "补派"));

        assertEquals(dispatchFailure, actualFailure);
        verify(projectTechnicalPrepareService).validateProjectTechnicalConfirmed(eq(task.getProjectId()));
        verify(projectDispatchHistoryService).recordDispatch(any(ProjectDispatchRecordReqDTO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testSupplementProcessTask_nullReasonAllowed() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);

        projectProcessTaskService.supplementProcessTask(task.getId(), 21L, 31L, 40L, null);

        verify(projectDispatchHistoryService).recordDispatch(argThat(record -> record.getReason() == null));
        verifyTaskOperationLog("process_task_supplement", task.getId(), task.getProjectId(), 40L, null, null);
    }

    @Test
    void testSupplementProcessTask_reasonAtMaxLengthAllowed() {
        String reason = paddedEmojiText(500);
        String normalizedReason = emojiText(500);
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);

        projectProcessTaskService.supplementProcessTask(task.getId(), 21L, 31L, 40L, reason);

        verify(projectDispatchHistoryService).recordDispatch(
                argThat(record -> normalizedReason.equals(record.getReason())));
        verifyTaskOperationLog("process_task_supplement", task.getId(), task.getProjectId(), 40L,
                normalizedReason, null);
    }

    @Test
    void testSupplementProcessTask_reasonTooLongFailsBeforeTaskLookup() {
        String reason = paddedEmojiText(501);

        assertServiceException(() -> projectProcessTaskService.supplementProcessTask(
                100L, 20L, 30L, 40L, reason), PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectProcessTaskMapper, projectDispatchHistoryService, projectOperationLogService);
    }

    @Test
    void testSupplementProcessTask_terminalStatusFailsBeforeDispatch() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .build();
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);

        assertServiceException(() -> projectProcessTaskService.supplementProcessTask(
                task.getId(), 20L, 30L, 40L, "终态补派"), PROCESS_TASK_STATUS_INVALID);

        verifyNoInteractions(projectDispatchHistoryService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(longs = {30L, 40L})
    void testWithdrawProcessTask_recordsWithdrawHistory(long ownerUserId) {
        String reason = paddedEmojiText(500);
        String normalizedReason = emojiText(500);
        Map<String, Object> customData = new LinkedHashMap<>(Collections.singletonMap("stage", "withdraw-before"));
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(100L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(ownerUserId)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .progressPercent(new BigDecimal("66.7500"))
                .customData(customData)
                .build());
        when(projectProcessTaskMapper.update(eq(null), any())).thenReturn(1);
        when(projectDispatchHistoryService.recordDispatch(any(ProjectDispatchRecordReqDTO.class))).thenReturn(502L);

        projectProcessTaskService.withdrawProcessTask(100L, 40L, reason);

        ArgumentCaptor<ProjectDispatchRecordReqDTO> historyCaptor =
                ArgumentCaptor.forClass(ProjectDispatchRecordReqDTO.class);
        verify(projectDispatchHistoryService).recordDispatch(historyCaptor.capture());
        assertEquals(ProjectDispatchActionEnum.WITHDRAW.getAction(), historyCaptor.getValue().getActionType());
        assertEquals(20L, historyCaptor.getValue().getFromOwnerDeptId());
        assertEquals(Long.valueOf(ownerUserId), historyCaptor.getValue().getFromOwnerUserId());
        assertEquals(40L, historyCaptor.getValue().getOperatorUserId());
        assertEquals(normalizedReason, historyCaptor.getValue().getReason());
        assertEquals(new BigDecimal("66.7500"), historyCaptor.getValue().getTransferProgress());
        assertNotNull(historyCaptor.getValue().getBeforeSnapshot());
        assertNotNull(historyCaptor.getValue().getAfterSnapshot());
        assertNotSame(customData, historyCaptor.getValue().getBeforeSnapshot().get("customData"));
        verify(projectProcessTaskMapper).update(eq(null), any());
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_withdraw", 100L, 10L, 40L, normalizedReason, null);
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), 100L, 10L,
                ProjectProcessStatusEnum.PENDING.getStatus(), 20L, ownerUserId, null, null);
        assertTaskSnapshot(operationLog.getAfterSnapshot(), 100L, 10L,
                ProjectProcessStatusEnum.PENDING.getStatus(), null, null, null, null);
        assertEquals(502L, operationLog.getAfterSnapshot().get("dispatchHistoryId"));
    }

    @Test
    void testWithdrawProcessTask_blankReasonFailsBeforeTaskLookup() {
        assertServiceException(() -> projectProcessTaskService.withdrawProcessTask(100L, 40L, "  "),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectProcessTaskMapper, projectDispatchHistoryService, projectOperationLogService);
    }

    @Test
    void testWithdrawProcessTask_reasonTooLongFailsBeforeTaskLookup() {
        String reason = paddedEmojiText(501);

        assertServiceException(() -> projectProcessTaskService.withdrawProcessTask(100L, 40L, reason),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectProcessTaskMapper, projectDispatchHistoryService, projectOperationLogService);
    }

    @Test
    void testWithdrawProcessTask_alreadyWithdrawnFailsStatusBeforeDispatch() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);

        assertServiceException(() -> projectProcessTaskService.withdrawProcessTask(
                task.getId(), 40L, "重复撤回"), PROCESS_TASK_STATUS_INVALID);

        verify(projectProcessTaskMapper, never()).update(eq(null), any());
        verifyNoInteractions(projectDispatchHistoryService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testWithdrawProcessTask_nonSingleUpdateFailsBeforeDispatch(int actualRows) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(40L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);
        when(projectProcessTaskMapper.update(eq(null), any())).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessTaskService.withdrawProcessTask(task.getId(), 40L, "撤回"));

        assertEquals("Persistence write failed: operation=withdraw process task, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verifyNoInteractions(projectDispatchHistoryService, projectOperationLogService);
    }

    @Test
    void testWithdrawProcessTask_missingOperatorFailsBeforeMutationAndAudit() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();

        assertServiceException(() -> projectProcessTaskService.withdrawProcessTask(
                task.getId(), null, "未登录撤回"), PROCESS_TASK_OPERATOR_UNAUTHORIZED);

        verify(projectProcessTaskMapper, never()).update(eq(null), any());
        verifyNoInteractions(projectDispatchHistoryService, projectOperationLogService);
    }

    @Test
    void testWithdrawProcessTask_statusInvalid() {
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(100L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(100L)
                .ownerUserId(40L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build());

        assertServiceException(() -> projectProcessTaskService.withdrawProcessTask(100L, 40L, "撤回派工"),
                PROCESS_TASK_STATUS_INVALID);
    }

    @Test
    void testWithdrawProcessTask_nonOwnerCannotWithdrawStartedTask() {
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(100L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(100L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build());

        assertServiceException(() -> projectProcessTaskService.withdrawProcessTask(100L, 40L, "撤回派工"),
                PROCESS_TASK_STATUS_INVALID);

        verify(projectProcessTaskMapper, never()).update(eq(null), any());
        verifyNoInteractions(projectDispatchHistoryService, projectOperationLogService);
    }

    @Test
    void testServiceContract_removesOperatorlessAssignOverload() {
        assertFalse(Arrays.stream(ProjectProcessTaskService.class.getMethods())
                .anyMatch(method -> method.getName().equals("assignProcessTask")
                        && method.getParameterCount() == 3));
    }

    @Test
    void testAssignProcessTask_locksBeforeRejectingPendingRelatedReview() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessHandoverReviewMapper.selectPendingByRelatedTaskId(eq(task.getId())))
                .thenReturn(ProjectProcessHandoverReviewDO.builder()
                        .id(500L)
                        .status(ProjectProcessHandoverStatusEnum.PENDING.getStatus())
                        .build());

        assertServiceException(() -> projectProcessTaskService.assignProcessTask(
                task.getId(), 20L, 31L, 40L, "审核中改派"), PROCESS_HANDOVER_STATUS_INVALID);

        InOrder order = inOrder(projectProcessTaskMapper, projectBaseMapper, projectProcessHandoverReviewMapper);
        order.verify(projectProcessTaskMapper).selectById(eq(task.getId()));
        order.verify(projectBaseMapper).selectByIdForUpdate(eq(task.getProjectId()));
        order.verify(projectProcessTaskMapper).selectByIdForUpdate(eq(task.getId()));
        order.verify(projectProcessHandoverReviewMapper).selectPendingByRelatedTaskId(eq(task.getId()));
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verify(projectDispatchHistoryService, never()).hasEffectiveDispatchHistory(any(), any(), any());
        verify(projectDispatchHistoryService, never()).recordDispatch(any(ProjectDispatchRecordReqDTO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testStartProcessTask_rejectsOldOwnerAfterSerializedReassignment() {
        ProjectProcessTaskDO reassignedTask = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .sortNo(1)
                .ownerUserId(31L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        ProjectProcessTaskDO snapshot = ProjectProcessTaskDO.builder()
                .id(100L).projectId(10L).sortNo(1).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus()).build();
        mockProjectSnapshot(snapshot, project(snapshot.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessTaskMapper.selectByIdForUpdate(reassignedTask.getId())).thenReturn(reassignedTask);

        assertServiceException(() -> projectProcessTaskService.startProcessTask(reassignedTask.getId(), 30L),
                PROCESS_TASK_OPERATOR_UNAUTHORIZED);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessHandoverService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testStartProcessTask_rejectsNextTaskBeforePreviousApproval() {
        ProjectProcessTaskDO nextTask = ProjectProcessTaskDO.builder()
                .id(101L)
                .projectId(10L)
                .sortNo(2)
                .ownerUserId(31L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        ProjectProcessTaskDO previousTask = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .sortNo(1)
                .status(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus())
                .build();
        mockProjectThenTaskLock(nextTask, project(nextTask.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessTaskMapper.selectPreviousTask(eq(nextTask))).thenReturn(previousTask);
        doThrow(exception(PROCESS_HANDOVER_STATUS_INVALID)).when(projectProcessHandoverService)
                .validatePreviousTaskApproved(eq(previousTask.getId()), eq(nextTask.getId()));

        assertServiceException(() -> projectProcessTaskService.startProcessTask(nextTask.getId(), 31L),
                PROCESS_HANDOVER_STATUS_INVALID);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testStartProcessTask_previousTaskLockConflictFailsAsHandoverStatus() {
        ProjectProcessTaskDO nextTask = ProjectProcessTaskDO.builder()
                .id(101L)
                .projectId(10L)
                .sortNo(2)
                .ownerUserId(31L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        mockProjectSnapshot(nextTask, project(nextTask.getProjectId(), ProjectMainStatusEnum.DISPATCHED));
        when(projectProcessTaskMapper.selectPreviousTask(eq(nextTask)))
                .thenThrow(new CannotAcquireLockException("previous task is being reviewed"));

        assertServiceException(() -> projectProcessTaskService.startProcessTask(nextTask.getId(), 31L),
                PROCESS_HANDOVER_STATUS_INVALID);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessHandoverService, projectLifecycleService);
    }

    @Test
    void testStartProcessTask_locksProjectAndPreviousTopologyBeforeCurrentTask() {
        ProjectProcessTaskDO nextTask = ProjectProcessTaskDO.builder()
                .id(101L).projectId(10L).sortNo(2).ownerUserId(31L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus()).build();
        ProjectProcessTaskDO previousTask = ProjectProcessTaskDO.builder()
                .id(100L).projectId(10L).sortNo(1)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus()).build();
        mockProjectThenTaskLock(nextTask, project(nextTask.getProjectId(), ProjectMainStatusEnum.PRODUCING));
        when(projectProcessTaskMapper.selectPreviousTask(eq(nextTask))).thenReturn(previousTask);
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessTaskService.startProcessTask(nextTask.getId(), 31L);

        InOrder lockOrder = inOrder(projectProcessTaskMapper, projectBaseMapper, monthlyExpenseLockService);
        lockOrder.verify(projectProcessTaskMapper).selectById(eq(nextTask.getId()));
        lockOrder.verify(monthlyExpenseLockService).lockForMonths(
                argThat(months -> months.size() == 1 && months.contains(java.time.YearMonth.now(java.time.ZoneId.of("Asia/Shanghai")))),
                argThat(projectIds -> projectIds.size() == 1 && projectIds.contains(nextTask.getProjectId())));
        lockOrder.verify(projectBaseMapper).selectByIdForProcessFlowForUpdate(eq(nextTask.getProjectId()));
        lockOrder.verify(projectProcessTaskMapper).selectPreviousTask(eq(nextTask));
        lockOrder.verify(projectProcessTaskMapper).selectByIdForUpdate(eq(nextTask.getId()));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"cancelled", "voided", "completed", "pending_dispatch",
            "pending_acceptance", "unexpected_status"})
    void testStartProcessTask_rejectsProjectOutsideAllowedStatusesBeforeTaskLock(String projectStatus) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L).projectId(10L).sortNo(1).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus()).build();
        mockProjectSnapshot(task, ProjectBaseDO.builder().id(10L).status(projectStatus).build());

        assertServiceException(() -> projectProcessTaskService.startProcessTask(task.getId(), 30L),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectProcessTaskMapper, never()).selectByIdForUpdate(any());
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessHandoverService, projectTechnicalPrepareService,
                projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testPauseProcessTask_rejectsNonOwner() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerUserId(31L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.PRODUCING));

        assertServiceException(() -> projectProcessTaskService.pauseProcessTask(100L, 30L),
                PROCESS_TASK_OPERATOR_UNAUTHORIZED);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testPauseProcessTask_ownedTaskUsesLockedState() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .progressPercent(new BigDecimal("40.0000"))
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .remark("等待物料")
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.PRODUCING));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessTaskService.pauseProcessTask(100L, 30L);

        verify(projectProcessTaskMapper).updateById(eq(ProjectProcessTaskDO.builder()
                .id(100L)
                .status(ProjectProcessStatusEnum.PAUSED.getStatus())
                .build()));
        InOrder lockOrder = inOrder(projectProcessTaskMapper, projectBaseMapper);
        lockOrder.verify(projectProcessTaskMapper).selectById(eq(task.getId()));
        lockOrder.verify(projectBaseMapper).selectByIdForProcessFlowForUpdate(eq(task.getProjectId()));
        lockOrder.verify(projectProcessTaskMapper).selectByIdForUpdate(eq(task.getId()));
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_pause", task.getId(), task.getProjectId(), 30L, null, null);
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), task.getId(), task.getProjectId(),
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), 20L, 30L,
                new BigDecimal("40.0000"), "等待物料");
        assertTaskSnapshot(operationLog.getAfterSnapshot(), task.getId(), task.getProjectId(),
                ProjectProcessStatusEnum.PAUSED.getStatus(), 20L, 30L,
                new BigDecimal("40.0000"), "等待物料");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"cancelled", "voided", "completed", "dispatched",
            "pending_acceptance", "unexpected_status"})
    void testPauseProcessTask_rejectsProjectOutsideProducingBeforeTaskLock(String projectStatus) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build();
        mockProjectSnapshot(task,
                ProjectBaseDO.builder().id(task.getProjectId()).status(projectStatus).build());

        assertServiceException(() -> projectProcessTaskService.pauseProcessTask(task.getId(), 30L),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectProcessTaskMapper, never()).selectByIdForUpdate(any());
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testPauseProcessTask_nonSingleUpdateFailsBeforeOperationLog(int actualRows) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.PRODUCING));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessTaskService.pauseProcessTask(task.getId(), 30L));

        assertEquals("Persistence write failed: operation=pause process task, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testFinishProcessTask_rejectsNonOwner() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerUserId(31L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.PRODUCING));

        assertServiceException(() -> projectProcessTaskService.finishProcessTask(
                100L, 30L, Collections.emptyList(), null), PROCESS_TASK_OPERATOR_UNAUTHORIZED);

        verify(projectProcessTaskMapper, never()).selectNextTask(any());
        verifyNoInteractions(projectProcessHandoverService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testFinishProcessTask_rejectsIncompleteProgressWithoutMutation() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .progressPercent(new BigDecimal("99.0000"))
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.PRODUCING));

        assertServiceException(() -> projectProcessTaskService.finishProcessTask(
                task.getId(), 30L, Collections.emptyList(), null), PROCESS_TASK_PROGRESS_INCOMPLETE);

        verify(projectProcessTaskMapper, never()).selectNextTask(any());
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessHandoverService, projectProcessProgressService,
                projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testFinishProcessTask_nonFinalDelegatesToHandoverWithoutDirectFinish() {
        ProjectProcessTaskDO currentTask = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .sortNo(1)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .remark("既有任务备注")
                .build();
        ProjectProcessTaskDO nextTask = ProjectProcessTaskDO.builder()
                .id(101L)
                .projectId(10L)
                .sortNo(2)
                .ownerUserId(31L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        List<String> attachments = Collections.singletonList("/handover/evidence.pdf");
        mockProjectThenTaskLock(currentTask,
                project(currentTask.getProjectId(), ProjectMainStatusEnum.PRODUCING));
        when(projectProcessTaskMapper.selectNextTask(eq(currentTask))).thenReturn(nextTask);

        projectProcessTaskService.finishProcessTask(currentTask.getId(), 30L, attachments, "交接");

        verify(projectProcessHandoverService).submit(eq(currentTask.getId()), eq(30L), eq(attachments), eq("交接"));
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectLifecycleService);
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_finish", currentTask.getId(), currentTask.getProjectId(), 30L, null, "交接");
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), currentTask.getId(), currentTask.getProjectId(),
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), null, 30L, null, "既有任务备注");
        assertTaskSnapshot(operationLog.getAfterSnapshot(), currentTask.getId(), currentTask.getProjectId(),
                ProjectProcessStatusEnum.PENDING_REVIEW.getStatus(), null, 30L, null, "既有任务备注");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"cancelled", "voided", "completed", "dispatched",
            "pending_acceptance", "unexpected_status"})
    void testFinishProcessTask_rejectsUnfinishedTaskOutsideProducingAfterTaskLock(String projectStatus) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L).projectId(10L).sortNo(1).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build();
        mockProjectThenTaskLock(task, ProjectBaseDO.builder().id(10L).status(projectStatus).build());

        assertServiceException(() -> projectProcessTaskService.finishProcessTask(
                task.getId(), 30L, Collections.emptyList(), null), PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectProcessTaskMapper).selectByIdForUpdate(task.getId());
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessHandoverService, projectProcessProgressService,
                projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testFinishProcessTask_finalRejectsHandoverAttachmentsWithoutMutation() {
        ProjectProcessTaskDO finalTask = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .sortNo(2)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build();
        mockProjectThenTaskLock(finalTask,
                project(finalTask.getProjectId(), ProjectMainStatusEnum.PRODUCING));

        assertServiceException(() -> projectProcessTaskService.finishProcessTask(finalTask.getId(), 30L,
                Collections.singletonList("/handover/not-allowed.pdf"), "末道"),
                PROCESS_TASK_FINAL_HANDOVER_ATTACHMENT_UNSUPPORTED);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessHandoverService, projectLifecycleService);
    }

    @Test
    void testFinishProcessTask_duplicateFinalFinishLocatesInitialWithoutSecondTransition() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.PENDING_ACCEPTANCE));

        projectProcessTaskService.finishProcessTask(100L, 30L, Collections.emptyList(), null);

        verify(projectAcceptanceApplicationService).findProcessingInitial(30L, 100L);
        verify(projectAcceptanceApplicationService, never()).createProcessingInitial(any(), any());

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessHandoverService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testStartProcessTask_successWhenPending() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L).projectId(10L).sortNo(1).ownerDeptId(20L).ownerUserId(30L)
                .progressPercent(new BigDecimal("0.0000")).remark("准备开工")
                .status(ProjectProcessStatusEnum.PENDING.getStatus()).build();
        when(projectBaseMapper.selectByIdForProcessFlowForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder()
                .id(10L)
                .status(ProjectMainStatusEnum.DISPATCHED.getStatus())
                .build());
        when(projectProcessTaskMapper.selectById(eq(100L))).thenReturn(task);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(100L))).thenReturn(task);
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessTaskService.startProcessTask(100L, 30L);

        verify(projectTechnicalPrepareService).validateProjectTechnicalConfirmed(eq(10L));
        ArgumentCaptor<ProjectProcessTaskDO> taskCaptor = ArgumentCaptor.forClass(ProjectProcessTaskDO.class);
        verify(projectProcessTaskMapper).updateById(taskCaptor.capture());
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), taskCaptor.getValue().getStatus());
        InOrder topologyLockOrder = inOrder(projectBaseMapper, projectProcessTaskMapper, monthlyExpenseLockService);
        topologyLockOrder.verify(projectProcessTaskMapper).selectById(eq(100L));
        topologyLockOrder.verify(monthlyExpenseLockService).lockForMonths(
                argThat(months -> months.size() == 1 && months.contains(java.time.YearMonth.now(java.time.ZoneId.of("Asia/Shanghai")))),
                argThat(projectIds -> projectIds.size() == 1 && projectIds.contains(10L)));
        topologyLockOrder.verify(projectBaseMapper).selectByIdForProcessFlowForUpdate(eq(10L));
        topologyLockOrder.verify(projectProcessTaskMapper).selectPreviousTask(eq(task));
        topologyLockOrder.verify(projectProcessTaskMapper).selectByIdForUpdate(eq(100L));
        verifyProcessFlowLifecycleTarget(ProjectMainStatusEnum.PRODUCING);
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_start", task.getId(), task.getProjectId(), 30L, null, null);
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), task.getId(), task.getProjectId(),
                ProjectProcessStatusEnum.PENDING.getStatus(), 20L, 30L,
                new BigDecimal("0.0000"), "准备开工");
        assertTaskSnapshot(operationLog.getAfterSnapshot(), task.getId(), task.getProjectId(),
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), 20L, 30L,
                new BigDecimal("0.0000"), "准备开工");
        assertEquals(null, operationLog.getBeforeSnapshot().get("startTime"));
        assertNotNull(operationLog.getAfterSnapshot().get("startTime"));
    }

    @Test
    void testStartProcessTask_successWhenPausedWritesResumeLog() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L).projectId(10L).sortNo(1).ownerDeptId(20L).ownerUserId(30L)
                .progressPercent(new BigDecimal("40.0000")).remark("等待物料")
                .status(ProjectProcessStatusEnum.PAUSED.getStatus()).build();
        when(projectBaseMapper.selectByIdForProcessFlowForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder()
                .id(10L)
                .status(ProjectMainStatusEnum.PRODUCING.getStatus())
                .build());
        when(projectProcessTaskMapper.selectById(eq(100L))).thenReturn(task);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(100L))).thenReturn(task);
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessTaskService.startProcessTask(100L, 30L);

        verify(projectTechnicalPrepareService).validateProjectTechnicalConfirmed(eq(10L));
        ArgumentCaptor<ProjectProcessTaskDO> taskCaptor = ArgumentCaptor.forClass(ProjectProcessTaskDO.class);
        verify(projectProcessTaskMapper).updateById(taskCaptor.capture());
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), taskCaptor.getValue().getStatus());
        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_start", task.getId(), task.getProjectId(), 30L, null, null);
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), task.getId(), task.getProjectId(),
                ProjectProcessStatusEnum.PAUSED.getStatus(), 20L, 30L,
                new BigDecimal("40.0000"), "等待物料");
        assertTaskSnapshot(operationLog.getAfterSnapshot(), task.getId(), task.getProjectId(),
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), 20L, 30L,
                new BigDecimal("40.0000"), "等待物料");
        assertNotNull(operationLog.getAfterSnapshot().get("startTime"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testStartProcessTask_nonSingleUpdateFailsBeforeLifecycleAndOperationLog(int actualRows) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .sortNo(1)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);
        when(projectProcessTaskMapper.selectById(eq(task.getId()))).thenReturn(task);
        when(projectBaseMapper.selectByIdForProcessFlowForUpdate(eq(task.getProjectId()))).thenReturn(ProjectBaseDO.builder()
                .id(task.getProjectId())
                .status(ProjectMainStatusEnum.DISPATCHED.getStatus())
                .build());
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessTaskService.startProcessTask(task.getId(), 30L));

        assertEquals("Persistence write failed: operation=start process task, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verifyNoInteractions(projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testStartProcessTask_statusInvalid() {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.DISPATCHED));

        assertServiceException(() -> projectProcessTaskService.startProcessTask(100L, 30L),
                PROCESS_TASK_STATUS_INVALID);
    }

    @Test
    void testFinishProcessTask_updatesStatusAndProjectProgress() {
        Long taskId = 100L;
        Long projectId = 10L;
        String remark = paddedEmojiText(500);
        String normalizedRemark = emojiText(500);
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(taskId).projectId(projectId).sortNo(2).ownerDeptId(20L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .progressPercent(new BigDecimal("75.0000")).remark("加工中").build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(projectId)
                .status(ProjectMainStatusEnum.PRODUCING.getStatus())
                .build();
        when(projectProcessTaskMapper.selectById(eq(taskId))).thenReturn(task);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(taskId))).thenReturn(task);
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);
        when(projectBaseMapper.selectByIdForProcessFlowForUpdate(eq(projectId))).thenReturn(project);

        projectProcessTaskService.finishProcessTask(taskId, 30L, Collections.emptyList(), remark);

        ArgumentCaptor<ProjectProcessTaskDO> taskCaptor = ArgumentCaptor.forClass(ProjectProcessTaskDO.class);
        verify(projectProcessTaskMapper).updateById(taskCaptor.capture());
        assertEquals(ProjectProcessStatusEnum.FINISHED.getStatus(), taskCaptor.getValue().getStatus());
        assertBigDecimal("100.0000", taskCaptor.getValue().getProgressPercent());
        assertEquals(normalizedRemark, taskCaptor.getValue().getRemark());
        InOrder lockOrder = inOrder(projectProcessTaskMapper, projectBaseMapper);
        lockOrder.verify(projectProcessTaskMapper).selectById(eq(taskId));
        lockOrder.verify(projectBaseMapper).selectByIdForProcessFlowForUpdate(eq(projectId));
        lockOrder.verify(projectProcessTaskMapper).selectByIdForUpdate(eq(taskId));
        lockOrder.verify(projectProcessTaskMapper).selectNextTask(eq(task));
        verify(projectProcessProgressService).recalculateProjectProgress(eq(projectId));
        verifyProcessFlowLifecycleTarget(ProjectMainStatusEnum.PENDING_ACCEPTANCE);
        ProjectOperationLogCreateReqDTO operationLog = verifyTaskOperationLog(
                "process_task_finish", taskId, projectId, 30L, null, normalizedRemark);
        assertTaskSnapshot(operationLog.getBeforeSnapshot(), taskId, projectId,
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), 20L, 30L,
                new BigDecimal("75.0000"), "加工中");
        assertTaskSnapshot(operationLog.getAfterSnapshot(), taskId, projectId,
                ProjectProcessStatusEnum.FINISHED.getStatus(), 20L, 30L,
                new BigDecimal("100.0000"), normalizedRemark);
        assertEquals(null, operationLog.getBeforeSnapshot().get("finishTime"));
        assertNotNull(operationLog.getAfterSnapshot().get("finishTime"));
    }

    @Test
    void testFinishProcessTask_remarkTooLongFailsBeforeTaskLookup() {
        String remark = paddedEmojiText(501);

        assertServiceException(() -> projectProcessTaskService.finishProcessTask(
                100L, 30L, Collections.emptyList(), remark), PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectProcessTaskMapper, projectProcessHandoverService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testFinishProcessTask_nonSingleFinalUpdateFailsBeforeProgressLifecycleAndLog(int actualRows) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .sortNo(2)
                .ownerUserId(30L)
                .progressPercent(new BigDecimal("100.0000"))
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build();
        mockProjectThenTaskLock(task, project(task.getProjectId(), ProjectMainStatusEnum.PRODUCING));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(actualRows);

        ServiceException failure = assertThrows(ServiceException.class,
                () -> projectProcessTaskService.finishProcessTask(
                        task.getId(), 30L, Collections.emptyList(), "完工"));

        assertEquals("工序完成失败：数据处理未完成，请稍后重试", failure.getMessage());
        verifyNoInteractions(projectProcessProgressService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testFinishProcessTask_allFinishedAdvancesPendingAcceptance() {
        Long taskId = 100L;
        Long projectId = 10L;
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(taskId).projectId(projectId).sortNo(2).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build();
        mockProjectThenTaskLock(task, project(projectId, ProjectMainStatusEnum.PRODUCING));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessTaskService.finishProcessTask(taskId, 30L, Collections.emptyList(), "生产完工");

        verify(projectProcessProgressService).recalculateProjectProgress(eq(projectId));
        verifyProcessFlowLifecycleTarget(ProjectMainStatusEnum.PENDING_ACCEPTANCE);
    }

    @Test
    void testRecalculateProjectProgress_delegatesToProgressService() {
        projectProcessTaskService.recalculateProjectProgress(10L);

        verify(projectProcessProgressService).recalculateProjectProgress(eq(10L));
    }

    @Test
    void testFinishProcessTask_notExists() {
        assertServiceException(() -> projectProcessTaskService.finishProcessTask(
                100L, 30L, Collections.emptyList(), null), PROCESS_TASK_NOT_EXISTS);
    }

    @Test
    void testGetMyProcessTaskPage() {
        Long ownerUserId = 300L;
        ProjectProcessTaskPageReqVO pageReqVO = new ProjectProcessTaskPageReqVO();
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder().id(100L).ownerUserId(ownerUserId).build();
        PageResult<ProjectProcessTaskDO> pageResult = new PageResult<>(Collections.singletonList(task), 1L);
        when(projectProcessTaskMapper.selectMyPage(eq(ownerUserId), eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectProcessTaskDO> result = projectProcessTaskService.getMyProcessTaskPage(ownerUserId,
                pageReqVO);

        assertEquals(pageResult, result);
    }

    @Test
    void testGetMyProcessTask_success() {
        Long ownerUserId = 300L;
        Long taskId = 100L;
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder().id(taskId).ownerUserId(ownerUserId).build();
        when(projectProcessTaskMapper.selectByIdAndOwnerUserId(eq(taskId), eq(ownerUserId))).thenReturn(task);

        ProjectProcessTaskDO result = projectProcessTaskService.getMyProcessTask(ownerUserId, taskId);

        assertEquals(task, result);
    }

    @Test
    void testGetMyProcessTask_notExistsWhenNotOwned() {
        assertServiceException(() -> projectProcessTaskService.getMyProcessTask(300L, 100L), PROCESS_TASK_NOT_EXISTS);
    }

    private ProjectProcessTemplateItemDO templateItem(Long id, String processCode, String processName, Integer sortNo,
            String weightPercent) {
        return ProjectProcessTemplateItemDO.builder()
                .id(id)
                .processCode(processCode)
                .processName(processName)
                .sortNo(sortNo)
                .weightPercent(new BigDecimal(weightPercent))
                .defaultOwnerDeptId(200L)
                .defaultOwnerUserId(300L)
                .build();
    }

    private void mockProjectThenTaskLock(ProjectProcessTaskDO task, ProjectBaseDO project) {
        mockProjectSnapshot(task, project);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(task.getId()))).thenReturn(task);
    }

    private void mockProjectSnapshot(ProjectProcessTaskDO task, ProjectBaseDO project) {
        when(projectProcessTaskMapper.selectById(eq(task.getId()))).thenReturn(task);
        lenient().when(projectBaseMapper.selectByIdForUpdate(eq(project.getId()))).thenReturn(project);
        lenient().when(projectBaseMapper.selectByIdForProcessFlowForUpdate(eq(project.getId()))).thenReturn(project);
    }

    private ProjectBaseDO project(Long projectId, ProjectMainStatusEnum status) {
        return ProjectBaseDO.builder().id(projectId).status(status.getStatus()).build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ArgumentCaptor<List<ProjectProcessTaskDO>> taskListCaptor() {
        return ArgumentCaptor.forClass((Class) List.class);
    }

    private ProjectOperationLogCreateReqDTO verifyTaskOperationLog(String actionType, Long taskId, Long projectId,
            Long operatorUserId, String reason, String remark) {
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO operationLog = logCaptor.getValue();
        assertEquals("project_process_task", operationLog.getObjectCode());
        assertEquals(taskId, operationLog.getBizId());
        assertEquals(projectId, operationLog.getProjectId());
        assertEquals(actionType, operationLog.getActionType());
        assertNotNull(operationLog.getActionName());
        assertEquals(operatorUserId, operationLog.getOperatorUserId());
        assertEquals(reason, operationLog.getReason());
        assertEquals(remark, operationLog.getRemark());
        assertNotNull(operationLog.getBeforeSnapshot());
        assertNotNull(operationLog.getAfterSnapshot());
        return operationLog;
    }

    private void assertTaskSnapshot(Map<String, Object> snapshot, Long taskId, Long projectId, String status,
            Long ownerDeptId, Long ownerUserId, BigDecimal progressPercent, String remark) {
        assertNotNull(snapshot);
        assertTrue(snapshot.containsKey("id"));
        assertTrue(snapshot.containsKey("projectId"));
        assertTrue(snapshot.containsKey("ownerDeptId"));
        assertTrue(snapshot.containsKey("ownerUserId"));
        assertTrue(snapshot.containsKey("status"));
        assertTrue(snapshot.containsKey("progressPercent"));
        assertTrue(snapshot.containsKey("startTime"));
        assertTrue(snapshot.containsKey("finishTime"));
        assertTrue(snapshot.containsKey("remark"));
        assertEquals(taskId, snapshot.get("id"));
        assertEquals(projectId, snapshot.get("projectId"));
        assertEquals(ownerDeptId, snapshot.get("ownerDeptId"));
        assertEquals(ownerUserId, snapshot.get("ownerUserId"));
        assertEquals(status, snapshot.get("status"));
        assertEquals(progressPercent, snapshot.get("progressPercent"));
        assertEquals(remark, snapshot.get("remark"));
    }

    private String paddedEmojiText(int count) {
        return "  " + emojiText(count) + "  ";
    }

    private String emojiText(int count) {
        StringBuilder value = new StringBuilder();
        for (int i = 0; i < count; i++) {
            value.append("\uD83D\uDD27");
        }
        return value.toString();
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private void verifyLifecycleTarget(ProjectMainStatusEnum status) {
        verify(projectLifecycleService).transition(argThat(reqDTO -> status.getStatus().equals(reqDTO.getTargetStatus())));
    }

    private void verifyProcessFlowLifecycleTarget(ProjectMainStatusEnum status) {
        verify(projectLifecycleService).transitionForProcessFlow(
                argThat(reqDTO -> status.getStatus().equals(reqDTO.getTargetStatus())));
    }

}
