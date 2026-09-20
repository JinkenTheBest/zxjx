package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashSet;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_PROCESS_NOT_ASSIGNED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_PROCESS_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectWorkReportServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectWorkReportServiceImpl projectWorkReportService;

    @Mock
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Mock
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private ProjectProcessTaskService projectProcessTaskService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @Mock
    private ProjectCostLedgerPostingService projectCostLedgerPostingService;

    @Test
    void testCreateWorkReport_successUpdatesProcessAndProjectProgress() {
        Long projectId = 10L;
        Long processTaskId = 20L;
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(processTaskId);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId)
                .projectId(projectId)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectWorkReportDO workReport = invocation.getArgument(0);
            workReport.setId(100L);
            return 1;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        Long reportId = projectWorkReportService.createWorkReport(createReqVO);

        assertEquals(100L, reportId);
        ArgumentCaptor<ProjectWorkReportDO> reportCaptor = ArgumentCaptor.forClass(ProjectWorkReportDO.class);
        verify(projectWorkReportMapper).insert(reportCaptor.capture());
        assertEquals(projectId, reportCaptor.getValue().getProjectId());
        assertEquals(processTaskId, reportCaptor.getValue().getProcessTaskId());
        assertEquals(ProjectWorkReportStatusEnum.NORMAL.getStatus(), reportCaptor.getValue().getStatus());
        assertBigDecimal("4.5000", reportCaptor.getValue().getWorkHours());
        assertBigDecimal("2.2500", reportCaptor.getValue().getCompletedQty());
        assertBigDecimal("45.5000", reportCaptor.getValue().getProgressPercent());
        assertEquals(Collections.singletonList("现场照片-1.jpg"), reportCaptor.getValue().getAttachmentUrls());
        verifyNoInteractions(projectOperationLogService);

        ArgumentCaptor<ProjectProcessTaskDO> taskCaptor = ArgumentCaptor.forClass(ProjectProcessTaskDO.class);
        verify(projectProcessTaskMapper).updateById(taskCaptor.capture());
        assertEquals(processTaskId, taskCaptor.getValue().getId());
        assertNull(taskCaptor.getValue().getStatus());
        assertBigDecimal("45.5000", taskCaptor.getValue().getProgressPercent());
        verify(projectProcessTaskService).recalculateProjectProgress(eq(projectId));
    }

    @Test
    void testCreateWorkReport_delegatesLaborHoursToBoundedCostService() {
        Long projectId = 10L;
        Long processTaskId = 20L;
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(processTaskId);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId).projectId(projectId)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            invocation.getArgument(0, ProjectWorkReportDO.class).setId(100L);
            return 1;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectWorkReportService.createWorkReport(createReqVO);

        verify(projectCostLedgerPostingService).syncWorkReportLaborHours(
                eq(100L), eq(projectId), eq(createReqVO.getWorkHours()), eq(createReqVO.getReportDate()));
    }

    @Test
    void testCreateWorkReport_laborHoursFailureStopsProgressAndLogWrites() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(20L).projectId(10L).status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            invocation.getArgument(0, ProjectWorkReportDO.class).setId(101L);
            return 1;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));
        IllegalStateException expected = new IllegalStateException("labor ledger failure");
        org.mockito.Mockito.doThrow(expected).when(projectCostLedgerPostingService)
                .syncWorkReportLaborHours(eq(101L), eq(10L), any(BigDecimal.class), any(LocalDate.class));

        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> projectWorkReportService.createWorkReport(createReqVO));

        assertSame(expected, actual);
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessTaskService, projectOperationLogService);
    }

    @Test
    void testUpdateMyWorkReport_successPreservesImmutableOwnershipAndProcessFields() {
        ProjectWorkReportSaveReqVO updateReqVO = createReqVO(999L);
        updateReqVO.setId(100L);
        updateReqVO.setReportUserId(999L);
        updateReqVO.setReportDeptId(888L);
        updateReqVO.setRequestId("client-must-not-replace-request-id");
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO(20L));
        existing.setRequestId("original-request-id");
        existing.setReportDeptId(41L);
        existing.setStatus(ProjectWorkReportStatusEnum.NORMAL.getStatus());
        when(projectWorkReportMapper.selectByIdForUpdate(eq(100L))).thenReturn(existing);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(20L).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        when(projectWorkReportMapper.updateById(any(ProjectWorkReportDO.class))).thenReturn(1);
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectWorkReportService.updateMyWorkReport(30L, 40L, updateReqVO);

        ArgumentCaptor<ProjectWorkReportDO> reportCaptor = ArgumentCaptor.forClass(ProjectWorkReportDO.class);
        verify(projectWorkReportMapper).updateById(reportCaptor.capture());
        ProjectWorkReportDO saved = reportCaptor.getValue();
        assertEquals(100L, saved.getId());
        assertEquals(10L, saved.getProjectId());
        assertEquals(20L, saved.getProcessTaskId());
        assertEquals(30L, saved.getReportUserId());
        assertEquals(41L, saved.getReportDeptId());
        assertEquals("original-request-id", saved.getRequestId());
        assertEquals(ProjectWorkReportStatusEnum.NORMAL.getStatus(), saved.getStatus());
        assertEquals(updateReqVO.getReportContent(), saved.getReportContent());
        assertEquals(updateReqVO.getProblemDesc(), saved.getProblemDesc());
        assertEquals(updateReqVO.getNextPlan(), saved.getNextPlan());
        assertEquals(updateReqVO.getAttachmentUrls(), saved.getAttachmentUrls());
        assertEquals(updateReqVO.getCompletedQty(), saved.getCompletedQty());
        verify(projectCostLedgerPostingService).syncWorkReportLaborHours(
                eq(100L), eq(10L), eq(updateReqVO.getWorkHours()), eq(updateReqVO.getReportDate()));
        verify(projectProcessTaskMapper).updateById(argThat((ProjectProcessTaskDO task) ->
                task.getId().equals(20L) && task.getProgressPercent().compareTo(updateReqVO.getProgressPercent()) == 0));
        verify(projectProcessTaskService).recalculateProjectProgress(eq(10L));

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_work_report", log.getObjectCode());
        assertEquals("work_report_update", log.getActionType());
        assertEquals("编辑工作汇报", log.getActionName());
        assertEquals(10L, log.getProjectId());
        assertEquals(100L, log.getBizId());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(40L, log.getOperatorDeptId());
        LinkedHashSet<String> snapshotKeys = new LinkedHashSet<>(java.util.Arrays.asList(
                "reportId", "projectId", "processTaskId", "reportDate", "workHours", "progressPercent"));
        assertEquals(snapshotKeys, log.getBeforeSnapshot().keySet());
        assertEquals(snapshotKeys, log.getAfterSnapshot().keySet());
        assertEquals(existing.getId(), log.getBeforeSnapshot().get("reportId"));
        assertEquals(existing.getId(), log.getAfterSnapshot().get("reportId"));
        assertEquals(existing.getProjectId(), log.getBeforeSnapshot().get("projectId"));
        assertEquals(existing.getProjectId(), log.getAfterSnapshot().get("projectId"));
        assertEquals(existing.getProcessTaskId(), log.getBeforeSnapshot().get("processTaskId"));
        assertEquals(existing.getProcessTaskId(), log.getAfterSnapshot().get("processTaskId"));
        assertEquals(existing.getReportDate(), log.getBeforeSnapshot().get("reportDate"));
        assertEquals(updateReqVO.getReportDate(), log.getAfterSnapshot().get("reportDate"));
        assertEquals(existing.getWorkHours(), log.getBeforeSnapshot().get("workHours"));
        assertEquals(updateReqVO.getWorkHours(), log.getAfterSnapshot().get("workHours"));
        assertEquals(existing.getProgressPercent(), log.getBeforeSnapshot().get("progressPercent"));
        assertEquals(updateReqVO.getProgressPercent(), log.getAfterSnapshot().get("progressPercent"));
        assertFalse(log.getBeforeSnapshot().containsKey("reportContent"));
        assertFalse(log.getBeforeSnapshot().containsKey("problemDesc"));
        assertFalse(log.getBeforeSnapshot().containsKey("nextPlan"));
        assertFalse(log.getBeforeSnapshot().containsKey("attachmentUrls"));
        assertFalse(log.getBeforeSnapshot().containsKey("customData"));
        assertFalse(log.getAfterSnapshot().containsKey("reportContent"));
        assertFalse(log.getAfterSnapshot().containsKey("problemDesc"));
        assertFalse(log.getAfterSnapshot().containsKey("nextPlan"));
        assertFalse(log.getAfterSnapshot().containsKey("attachmentUrls"));
        assertFalse(log.getAfterSnapshot().containsKey("customData"));
    }

    @Test
    void testUpdateMyWorkReport_operationLogFailurePropagates() {
        ProjectWorkReportSaveReqVO updateReqVO = createReqVO(20L);
        updateReqVO.setId(100L);
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO(20L));
        existing.setReportDeptId(41L);
        when(projectWorkReportMapper.selectByIdForUpdate(eq(100L))).thenReturn(existing);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(20L).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        when(projectWorkReportMapper.updateById(any(ProjectWorkReportDO.class))).thenReturn(1);
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);
        org.mockito.Mockito.doThrow(new IllegalStateException("operation log failure"))
                .when(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectWorkReportService.updateMyWorkReport(30L, 40L, updateReqVO));

        assertEquals("operation log failure", exception.getMessage());
        verify(projectWorkReportMapper).updateById(any(ProjectWorkReportDO.class));
        verify(projectProcessTaskMapper).updateById(any(ProjectProcessTaskDO.class));
        verify(projectProcessTaskService).recalculateProjectProgress(eq(10L));
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testUpdateMyWorkReport_notOwnedIsHiddenAndHasNoWrites() {
        ProjectWorkReportSaveReqVO updateReqVO = createReqVO(20L);
        updateReqVO.setId(100L);
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO(20L));
        existing.setReportUserId(31L);
        when(projectWorkReportMapper.selectByIdForUpdate(eq(100L))).thenReturn(existing);

        assertServiceException(() -> projectWorkReportService.updateMyWorkReport(30L, 40L, updateReqVO),
                WORK_REPORT_NOT_EXISTS);

        verify(projectWorkReportMapper, never()).updateById(any(ProjectWorkReportDO.class));
        verifyNoInteractions(projectProcessTaskMapper, projectProcessTaskService, projectOperationLogService);
    }

    @Test
    void testUpdateMyWorkReport_nonNormalStatusIsRejectedBeforeWrites() {
        ProjectWorkReportSaveReqVO updateReqVO = createReqVO(20L);
        updateReqVO.setId(100L);
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO(20L));
        existing.setStatus(ProjectWorkReportStatusEnum.REVOKED.getStatus());
        when(projectWorkReportMapper.selectByIdForUpdate(eq(100L))).thenReturn(existing);

        assertServiceException(() -> projectWorkReportService.updateMyWorkReport(30L, 40L, updateReqVO),
                WORK_REPORT_STATUS_INVALID);

        verify(projectWorkReportMapper, never()).updateById(any(ProjectWorkReportDO.class));
        verifyNoInteractions(projectProcessTaskMapper, projectProcessTaskService, projectOperationLogService);
    }

    @Test
    void testCreateWorkReport_processTaskNotExists() {
        assertServiceException(() -> projectWorkReportService.createWorkReport(createReqVO(20L)),
                PROCESS_TASK_NOT_EXISTS);
    }

    @Test
    void testCreateWorkReport_finishedProcessStatusInvalid() {
        Long processTaskId = 20L;
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .build());

        assertServiceException(() -> projectWorkReportService.createWorkReport(createReqVO(processTaskId)),
                WORK_REPORT_PROCESS_STATUS_INVALID);
    }

    @Test
    void testCreateWorkReport_pendingProcessCannotBypassStart() {
        Long processTaskId = 20L;
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId)
                .projectId(10L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build());

        assertServiceException(() -> projectWorkReportService.createWorkReport(createReqVO(processTaskId)),
                WORK_REPORT_PROCESS_STATUS_INVALID);

        verify(projectWorkReportMapper, never()).insert(any(ProjectWorkReportDO.class));
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessTaskService);
    }

    @Test
    void testCreateMyWorkReport_pendingReviewCannotReopenTask() {
        Long processTaskId = 20L;
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId)
                .projectId(10L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus())
                .build());

        assertServiceException(() -> projectWorkReportService.createMyWorkReport(
                30L, 40L, createReqVO(processTaskId)), WORK_REPORT_PROCESS_STATUS_INVALID);

        verify(projectWorkReportMapper, never()).insert(any(ProjectWorkReportDO.class));
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessTaskService);
    }

    @Test
    void testCreateMyWorkReport_successUsesLoginUserAndDept() {
        Long projectId = 10L;
        Long processTaskId = 20L;
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(processTaskId);
        createReqVO.setReportUserId(999L);
        createReqVO.setReportDeptId(888L);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId)
                .projectId(projectId)
                .ownerUserId(loginUserId)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build());
        doAnswer(invocation -> {
            ProjectWorkReportDO workReport = invocation.getArgument(0);
            workReport.setId(101L);
            return 1;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        Long reportId = projectWorkReportService.createMyWorkReport(loginUserId, loginDeptId, createReqVO);

        assertEquals(101L, reportId);
        ArgumentCaptor<ProjectWorkReportDO> reportCaptor = ArgumentCaptor.forClass(ProjectWorkReportDO.class);
        verify(projectWorkReportMapper).insert(reportCaptor.capture());
        assertEquals(loginUserId, reportCaptor.getValue().getReportUserId());
        assertEquals(loginDeptId, reportCaptor.getValue().getReportDeptId());
        assertEquals(projectId, reportCaptor.getValue().getProjectId());
        verify(projectProcessTaskService).recalculateProjectProgress(eq(projectId));
    }

    @Test
    void testCreateMyWorkReport_successWritesMinimalOperationLogWithTrustedOperator() {
        Long projectId = 10L;
        Long processTaskId = 20L;
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(processTaskId);
        createReqVO.setReportUserId(999L);
        createReqVO.setReportDeptId(888L);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId).projectId(projectId).ownerUserId(loginUserId)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            ProjectWorkReportDO workReport = invocation.getArgument(0);
            workReport.setId(101L);
            return 1;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectWorkReportService.createMyWorkReport(loginUserId, loginDeptId, createReqVO);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_work_report", log.getObjectCode());
        assertEquals("work_report_create", log.getActionType());
        assertEquals("创建工作汇报", log.getActionName());
        assertEquals(projectId, log.getProjectId());
        assertEquals(101L, log.getBizId());
        assertEquals(loginUserId, log.getOperatorUserId());
        assertEquals(loginDeptId, log.getOperatorDeptId());
        assertEquals(Collections.emptyMap(), log.getBeforeSnapshot());
        assertEquals(new LinkedHashSet<>(java.util.Arrays.asList("reportId", "projectId", "processTaskId",
                "reportDate", "progressPercent")), log.getAfterSnapshot().keySet());
        assertEquals(101L, log.getAfterSnapshot().get("reportId"));
        assertEquals(projectId, log.getAfterSnapshot().get("projectId"));
        assertEquals(processTaskId, log.getAfterSnapshot().get("processTaskId"));
        assertEquals(createReqVO.getReportDate(), log.getAfterSnapshot().get("reportDate"));
        assertEquals(createReqVO.getProgressPercent(), log.getAfterSnapshot().get("progressPercent"));
        assertFalse(log.getAfterSnapshot().containsKey("reportContent"));
        assertFalse(log.getAfterSnapshot().containsKey("problemDesc"));
        assertFalse(log.getAfterSnapshot().containsKey("nextPlan"));
        assertFalse(log.getAfterSnapshot().containsKey("attachmentUrls"));
        assertFalse(log.getAfterSnapshot().containsKey("customData"));
    }

    @Test
    void testCreateMyWorkReport_operationLogFailurePropagates() {
        Long processTaskId = 20L;
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(processTaskId);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            ProjectWorkReportDO workReport = invocation.getArgument(0);
            workReport.setId(101L);
            return 1;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);
        org.mockito.Mockito.doThrow(new IllegalStateException("operation log failure"))
                .when(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO));

        assertEquals("operation log failure", exception.getMessage());
        verify(projectProcessTaskService).recalculateProjectProgress(eq(10L));
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCreateMyWorkReport_processTaskUpdateFailureDoesNotWriteOperationLog() {
        Long processTaskId = 20L;
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(processTaskId);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            ProjectWorkReportDO workReport = invocation.getArgument(0);
            workReport.setId(101L);
            return 1;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(0);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO));

        assertEquals("Persistence write failed: operation=update work report process task, actualRows=0, expectedRows=1",
                exception.getMessage());
        verifyNoInteractions(projectProcessTaskService, projectOperationLogService);
    }

    @Test
    void testCreateMyWorkReport_sameRequestAndPayloadReturnsExistingId() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        createReqVO.setRequestId("report-request-1");
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO);
        when(projectWorkReportMapper.selectByRequestId(eq("report-request-1"))).thenAnswer(invocation -> {
            assertNotNull(DataPermissionContextHolder.get());
            assertFalse(DataPermissionContextHolder.get().enable());
            return existing;
        });

        Long reportId = projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO);

        assertEquals(100L, reportId);
        assertNull(DataPermissionContextHolder.get());
        verify(projectWorkReportMapper, never()).insert(any(ProjectWorkReportDO.class));
        verifyNoInteractions(projectProcessTaskMapper, projectProcessTaskService,
                projectOperationLogService, projectCostLedgerPostingService);
    }

    @Test
    void testCreateMyWorkReport_blankRequestIdIsNullAndDoesNotDeduplicate() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        createReqVO.setRequestId("  \t");
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(20L).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        int[] ids = {101};
        doAnswer(invocation -> {
            invocation.getArgument(0, ProjectWorkReportDO.class).setId((long) ids[0]++);
            return 1;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO);
        projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO);

        ArgumentCaptor<ProjectWorkReportDO> reportCaptor = ArgumentCaptor.forClass(ProjectWorkReportDO.class);
        verify(projectWorkReportMapper, org.mockito.Mockito.times(2)).insert(reportCaptor.capture());
        assertEquals(2, reportCaptor.getAllValues().size());
        assertNull(reportCaptor.getAllValues().get(0).getRequestId());
        assertNull(reportCaptor.getAllValues().get(1).getRequestId());
        verify(projectWorkReportMapper, never()).selectByRequestId(eq(""));
    }

    @Test
    void testCreateMyWorkReport_sameRequestAndDifferentPayloadThrowsConflict() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        createReqVO.setRequestId("report-request-1");
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO);
        existing.setReportContent("different content");
        when(projectWorkReportMapper.selectByRequestId(eq("report-request-1"))).thenReturn(existing);

        assertServiceException(() -> projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO),
                WORK_REPORT_IDEMPOTENCY_CONFLICT);

        verify(projectWorkReportMapper, never()).insert(any(ProjectWorkReportDO.class));
        verifyNoInteractions(projectProcessTaskMapper, projectProcessTaskService, projectOperationLogService);
    }

    @Test
    void testCreateMyWorkReport_sameRequestAndDifferentDepartmentThrowsConflict() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        createReqVO.setRequestId("report-request-1");
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO);
        existing.setReportDeptId(41L);
        when(projectWorkReportMapper.selectByRequestId(eq("report-request-1"))).thenReturn(existing);

        assertServiceException(() -> projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO),
                WORK_REPORT_IDEMPOTENCY_CONFLICT);

        verify(projectWorkReportMapper, never()).insert(any(ProjectWorkReportDO.class));
        verifyNoInteractions(projectProcessTaskMapper, projectProcessTaskService);
    }

    @Test
    void testCreateMyWorkReport_concurrentDuplicateWithSamePayloadReturnsExistingId() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        createReqVO.setRequestId("report-request-1");
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO);
        when(projectWorkReportMapper.selectByRequestId(eq("report-request-1"))).thenReturn(null);
        when(projectWorkReportMapper.selectByRequestIdForUpdate(eq("report-request-1"))).thenAnswer(invocation -> {
            assertNotNull(DataPermissionContextHolder.get());
            assertFalse(DataPermissionContextHolder.get().enable());
            return existing;
        });
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(20L).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            throw new DuplicateKeyException("uk_work_report_request_id");
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));

        Long reportId = projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO);

        assertEquals(100L, reportId);
        assertNull(DataPermissionContextHolder.get());
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessTaskService, projectOperationLogService);
    }

    @Test
    void testCreateMyWorkReport_concurrentDuplicateWithDifferentPayloadThrowsConflict() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        createReqVO.setRequestId("report-request-1");
        ProjectWorkReportDO existing = existingWorkReport(100L, createReqVO);
        existing.setProgressPercent(new BigDecimal("50.0000"));
        when(projectWorkReportMapper.selectByRequestId(eq("report-request-1"))).thenReturn(null);
        when(projectWorkReportMapper.selectByRequestIdForUpdate(eq("report-request-1"))).thenReturn(existing);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(20L).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            throw new DuplicateKeyException("uk_work_report_request_id");
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));

        assertServiceException(() -> projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO),
                WORK_REPORT_IDEMPOTENCY_CONFLICT);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessTaskService, projectOperationLogService);
    }

    @Test
    void testCreateMyWorkReport_unrelatedDuplicateKeyRethrowsOriginalException() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        createReqVO.setRequestId("report-request-1");
        DuplicateKeyException duplicate = new DuplicateKeyException("PRIMARY");
        when(projectWorkReportMapper.selectByRequestId(eq("report-request-1"))).thenReturn(null);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(20L).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            throw duplicate;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));

        DuplicateKeyException actual = assertThrows(DuplicateKeyException.class,
                () -> projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO));

        assertSame(duplicate, actual);
        verify(projectWorkReportMapper, never()).selectByRequestIdForUpdate(any());
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessTaskService);
    }

    @Test
    void testCreateMyWorkReport_requestDuplicateWithoutCurrentRowRethrowsOriginalException() {
        ProjectWorkReportSaveReqVO createReqVO = createReqVO(20L);
        createReqVO.setRequestId("report-request-1");
        DuplicateKeyException duplicate = new DuplicateKeyException("uk_work_report_request_id");
        when(projectWorkReportMapper.selectByRequestId(eq("report-request-1"))).thenReturn(null);
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(20L))).thenReturn(ProjectProcessTaskDO.builder()
                .id(20L).projectId(10L).ownerUserId(30L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).build());
        doAnswer(invocation -> {
            throw duplicate;
        }).when(projectWorkReportMapper).insert(any(ProjectWorkReportDO.class));

        DuplicateKeyException actual = assertThrows(DuplicateKeyException.class,
                () -> projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO));

        assertSame(duplicate, actual);
        verify(projectWorkReportMapper).selectByRequestIdForUpdate(eq("report-request-1"));
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessTaskService);
    }

    @Test
    void testCreateMyWorkReport_processNotAssignedToLoginUser() {
        Long processTaskId = 20L;
        when(projectProcessTaskMapper.selectByIdForUpdate(eq(processTaskId))).thenReturn(ProjectProcessTaskDO.builder()
                .id(processTaskId)
                .projectId(10L)
                .ownerUserId(31L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build());

        assertServiceException(() -> projectWorkReportService.createMyWorkReport(30L, 40L, createReqVO(processTaskId)),
                WORK_REPORT_PROCESS_NOT_ASSIGNED);
    }

    @Test
    void testGetWorkReportPage() {
        ProjectWorkReportPageReqVO pageReqVO = new ProjectWorkReportPageReqVO();
        ProjectWorkReportDO workReport = ProjectWorkReportDO.builder().id(100L).build();
        PageResult<ProjectWorkReportDO> pageResult = new PageResult<>(Collections.singletonList(workReport), 1L);
        when(projectWorkReportMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectWorkReportDO> result = projectWorkReportService.getWorkReportPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    @Test
    void testGetWorkReport_success() {
        Long reportId = 100L;
        ProjectWorkReportDO workReport = ProjectWorkReportDO.builder()
                .id(reportId)
                .projectId(10L)
                .build();
        when(projectWorkReportMapper.selectById(eq(reportId))).thenReturn(workReport);

        ProjectWorkReportDO result = projectWorkReportService.getWorkReport(reportId);

        assertPojoEquals(workReport, result);
    }

    @Test
    void testGetWorkReport_notExists() {
        assertServiceException(() -> projectWorkReportService.getWorkReport(100L), WORK_REPORT_NOT_EXISTS);
    }

    @Test
    void testGetMyWorkReportPage_usesLoginUser() {
        Long loginUserId = 30L;
        ProjectWorkReportPageReqVO pageReqVO = new ProjectWorkReportPageReqVO();
        pageReqVO.setReportUserId(999L);
        ProjectWorkReportDO workReport = ProjectWorkReportDO.builder()
                .id(100L)
                .reportUserId(loginUserId)
                .build();
        PageResult<ProjectWorkReportDO> pageResult = new PageResult<>(Collections.singletonList(workReport), 1L);
        when(projectWorkReportMapper.selectMyPage(eq(loginUserId), eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectWorkReportDO> result = projectWorkReportService.getMyWorkReportPage(loginUserId, pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    @Test
    void testGetMyWorkReport_success() {
        Long loginUserId = 30L;
        Long reportId = 100L;
        ProjectWorkReportDO workReport = ProjectWorkReportDO.builder()
                .id(reportId)
                .reportUserId(loginUserId)
                .build();
        when(projectWorkReportMapper.selectByIdAndReportUserId(eq(reportId), eq(loginUserId))).thenReturn(workReport);

        ProjectWorkReportDO result = projectWorkReportService.getMyWorkReport(loginUserId, reportId);

        assertPojoEquals(workReport, result);
    }

    @Test
    void testGetMyWorkReport_notExistsWhenNotOwned() {
        assertServiceException(() -> projectWorkReportService.getMyWorkReport(30L, 100L), WORK_REPORT_NOT_EXISTS);
    }

    private ProjectWorkReportSaveReqVO createReqVO(Long processTaskId) {
        ProjectWorkReportSaveReqVO reqVO = new ProjectWorkReportSaveReqVO();
        reqVO.setProcessTaskId(processTaskId);
        reqVO.setReportUserId(30L);
        reqVO.setReportDeptId(40L);
        reqVO.setReportDate(LocalDate.of(2026, 7, 1));
        reqVO.setWorkHours(new BigDecimal("4.5000"));
        reqVO.setCompletedQty(new BigDecimal("2.2500"));
        reqVO.setProgressPercent(new BigDecimal("45.5000"));
        reqVO.setReportContent("拆解检修完成");
        reqVO.setProblemDesc("等待备件");
        reqVO.setNextPlan("继续装配");
        reqVO.setAttachmentUrls(Collections.singletonList("现场照片-1.jpg"));
        return reqVO;
    }

    private ProjectWorkReportDO existingWorkReport(Long id, ProjectWorkReportSaveReqVO reqVO) {
        return ProjectWorkReportDO.builder()
                .id(id)
                .requestId(reqVO.getRequestId())
                .projectId(10L)
                .processTaskId(reqVO.getProcessTaskId())
                .reportUserId(reqVO.getReportUserId())
                .reportDeptId(reqVO.getReportDeptId())
                .reportDate(reqVO.getReportDate())
                .workHours(reqVO.getWorkHours())
                .completedQty(reqVO.getCompletedQty())
                .progressPercent(reqVO.getProgressPercent())
                .reportContent(reqVO.getReportContent())
                .problemDesc(reqVO.getProblemDesc())
                .nextPlan(reqVO.getNextPlan())
                .attachmentUrls(reqVO.getAttachmentUrls())
                .customData(reqVO.getCustomData())
                .status(ProjectWorkReportStatusEnum.NORMAL.getStatus())
                .build();
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
