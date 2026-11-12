package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectProcessHandoverStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_NEXT_OWNER_MISSING;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_REJECT_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_TASK_NOT_ADJACENT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_OPERATOR_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectProcessHandoverServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProcessHandoverServiceImpl projectProcessHandoverService;

    @Mock
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessProgressService projectProcessProgressService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @BeforeEach
    void setUpActiveProject() {
        lenient().when(projectBaseMapper.selectByIdForHandoverReviewForUpdate(any()))
                .thenReturn(ProjectBaseDO.builder().id(10L).status("producing").build());
    }

    @Test
    void testSubmit_snapshotsAdjacentNextOwnerAndIncrementsRound() {
        ProjectProcessTaskDO previousTask = previousTask();
        ProjectProcessTaskDO nextTask = nextTask();
        String remark = emojiText(500);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessTaskMapper.selectNextTask(eq(previousTask))).thenReturn(nextTask);
        when(projectProcessHandoverReviewMapper.selectLatestByTaskPairForProcessFlow(
                eq(previousTask.getId()), eq(nextTask.getId())))
                .thenReturn(ProjectProcessHandoverReviewDO.builder().reviewRound(2).build());
        when(projectProcessHandoverReviewMapper.insert(any(ProjectProcessHandoverReviewDO.class)))
                .thenAnswer(invocation -> {
                    ProjectProcessHandoverReviewDO review = invocation.getArgument(0);
                    review.setId(500L);
                    return 1;
                });
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        Long reviewId = projectProcessHandoverService.submit(previousTask.getId(), 11L,
                Arrays.asList("/handover/a.pdf", "/handover/b.jpg"), "  " + remark + "  ");

        assertEquals(500L, reviewId);
        ArgumentCaptor<ProjectProcessHandoverReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(ProjectProcessHandoverReviewDO.class);
        verify(projectProcessHandoverReviewMapper).insert(reviewCaptor.capture());
        ProjectProcessHandoverReviewDO review = reviewCaptor.getValue();
        assertEquals(previousTask.getProjectId(), review.getProjectId());
        assertEquals(previousTask.getId(), review.getPreviousTaskId());
        assertEquals(nextTask.getId(), review.getNextTaskId());
        assertEquals(3, review.getReviewRound());
        assertEquals(ProjectProcessHandoverStatusEnum.PENDING.getStatus(), review.getStatus());
        assertEquals(11L, review.getSubmittedBy());
        assertEquals(22L, review.getReviewerUserId());
        assertEquals(Arrays.asList("/handover/a.pdf", "/handover/b.jpg"), review.getAttachmentUrls());
        assertEquals(remark, review.getRemark());

        verify(projectProcessTaskMapper).updateById(eq(ProjectProcessTaskDO.builder()
                .id(previousTask.getId())
                .status(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus())
                .build()));
        InOrder lockOrder = inOrder(projectProcessTaskMapper, projectProcessHandoverReviewMapper);
        lockOrder.verify(projectProcessTaskMapper).selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()));
        lockOrder.verify(projectProcessTaskMapper).selectNextTask(eq(previousTask));
        lockOrder.verify(projectProcessHandoverReviewMapper).selectLatestByTaskPairForProcessFlow(
                eq(previousTask.getId()), eq(nextTask.getId()));
        lockOrder.verify(projectProcessHandoverReviewMapper).insert(any(ProjectProcessHandoverReviewDO.class));
    }

    @Test
    void testSubmit_rejectsNonOwner() {
        ProjectProcessTaskDO previousTask = previousTask();
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);

        assertServiceException(() -> projectProcessHandoverService.submit(
                previousTask.getId(), 99L, Collections.emptyList(), null),
                PROCESS_TASK_OPERATOR_UNAUTHORIZED);

        verify(projectProcessTaskMapper, never()).selectNextTask(any());
        verifyNoInteractions(projectProcessHandoverReviewMapper);
    }

    @Test
    void testSubmit_rejectsMissingNextOwner() {
        ProjectProcessTaskDO previousTask = previousTask();
        ProjectProcessTaskDO nextTask = nextTask().setOwnerUserId(null);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessTaskMapper.selectNextTask(eq(previousTask))).thenReturn(nextTask);

        assertServiceException(() -> projectProcessHandoverService.submit(
                previousTask.getId(), 11L, Collections.emptyList(), null),
                PROCESS_HANDOVER_NEXT_OWNER_MISSING);

        verify(projectProcessHandoverReviewMapper, never()).insert(any(ProjectProcessHandoverReviewDO.class));
    }

    @Test
    void testSubmit_rejectsNonAdjacentTaskBySortNoAndId() {
        ProjectProcessTaskDO previousTask = previousTask();
        ProjectProcessTaskDO invalidNextTask = nextTask().setSortNo(previousTask.getSortNo()).setId(99L);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessTaskMapper.selectNextTask(eq(previousTask))).thenReturn(invalidNextTask);

        assertServiceException(() -> projectProcessHandoverService.submit(
                previousTask.getId(), 11L, Collections.emptyList(), null),
                PROCESS_HANDOVER_TASK_NOT_ADJACENT);

        verify(projectProcessHandoverReviewMapper, never()).insert(any(ProjectProcessHandoverReviewDO.class));
    }

    @Test
    void testSubmit_translatesConcurrentDuplicateKey() {
        ProjectProcessTaskDO previousTask = previousTask();
        ProjectProcessTaskDO nextTask = nextTask();
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessTaskMapper.selectNextTask(eq(previousTask))).thenReturn(nextTask);
        when(projectProcessHandoverReviewMapper.insert(any(ProjectProcessHandoverReviewDO.class)))
                .thenThrow(new DuplicateKeyException("concurrent handover"));

        assertServiceException(() -> projectProcessHandoverService.submit(
                previousTask.getId(), 11L, Collections.emptyList(), null),
                PROCESS_HANDOVER_DUPLICATE);

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testSubmit_nonSingleReviewInsertFailsBeforeTaskUpdate(int affectedRows) {
        ProjectProcessTaskDO previousTask = previousTask();
        ProjectProcessTaskDO nextTask = nextTask();
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessTaskMapper.selectNextTask(eq(previousTask))).thenReturn(nextTask);
        when(projectProcessHandoverReviewMapper.insert(any(ProjectProcessHandoverReviewDO.class)))
                .thenReturn(affectedRows);

        assertPersistenceWriteFailure("submit.insertReview", affectedRows,
                () -> projectProcessHandoverService.submit(
                        previousTask.getId(), 11L, Collections.emptyList(), null));

        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessProgressService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testSubmit_nonSinglePreviousTaskUpdateFailsWithoutReturningReviewId(int affectedRows) {
        ProjectProcessTaskDO previousTask = previousTask();
        ProjectProcessTaskDO nextTask = nextTask();
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessTaskMapper.selectNextTask(eq(previousTask))).thenReturn(nextTask);
        when(projectProcessHandoverReviewMapper.insert(any(ProjectProcessHandoverReviewDO.class)))
                .thenAnswer(invocation -> {
                    ProjectProcessHandoverReviewDO review = invocation.getArgument(0);
                    review.setId(500L);
                    return 1;
                });
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(affectedRows);

        assertPersistenceWriteFailure("submit.updatePreviousTask", affectedRows,
                () -> projectProcessHandoverService.submit(
                        previousTask.getId(), 11L, Collections.emptyList(), null));

        verifyNoInteractions(projectProcessProgressService, projectOperationLogService);
    }

    @Test
    void testSubmit_emoji501RemarkFailsBeforeLookupOrSideEffects() {
        String remark = "  " + emojiText(501) + "  ";

        assertServiceException(
                () -> projectProcessHandoverService.submit(100L, 11L, Collections.emptyList(), remark),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectProcessHandoverReviewMapper, projectProcessTaskMapper,
                projectProcessProgressService, projectOperationLogService);
    }

    @Test
    void testSubmit_allowsMissingOptionalRemark() {
        ProjectProcessTaskDO previousTask = previousTask();
        ProjectProcessTaskDO nextTask = nextTask();
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessTaskMapper.selectNextTask(eq(previousTask))).thenReturn(nextTask);
        when(projectProcessHandoverReviewMapper.insert(any(ProjectProcessHandoverReviewDO.class)))
                .thenAnswer(invocation -> {
                    ProjectProcessHandoverReviewDO review = invocation.getArgument(0);
                    review.setId(500L);
                    return 1;
                });
        when(projectProcessTaskMapper.updateById(any(ProjectProcessTaskDO.class))).thenReturn(1);

        Long reviewId = projectProcessHandoverService.submit(
                previousTask.getId(), 11L, Collections.emptyList(), null);

        assertEquals(500L, reviewId);
        ArgumentCaptor<ProjectProcessHandoverReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(ProjectProcessHandoverReviewDO.class);
        verify(projectProcessHandoverReviewMapper).insert(reviewCaptor.capture());
        assertNull(reviewCaptor.getValue().getRemark());
    }

    @Test
    void testSubmit_existingPendingReviewUsesDuplicateError() {
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessHandoverReviewMapper.selectPendingByRelatedTaskIdForProcessFlow(
                eq(previousTask.getId())))
                .thenReturn(pendingReview());

        assertServiceException(() -> projectProcessHandoverService.submit(
                previousTask.getId(), 11L, Collections.emptyList(), null), PROCESS_HANDOVER_DUPLICATE);

        verify(projectProcessTaskMapper, never()).selectNextTask(any());
    }

    @Test
    void testApprove_usesReviewerSnapshotAndPreservesSubmitRemark() {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        String remark = emojiText(500);
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectProcessHandoverReviewMapper.selectByIdForUpdate(eq(review.getId()))).thenReturn(review);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessHandoverReviewMapper.updateById(any(ProjectProcessHandoverReviewDO.class))).thenReturn(1);
        when(projectProcessTaskMapper.updateForHandoverReview(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessHandoverService.approve(review.getId(), 22L, "  " + remark + "  ");

        ArgumentCaptor<ProjectProcessHandoverReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(ProjectProcessHandoverReviewDO.class);
        verify(projectProcessHandoverReviewMapper).updateById(reviewCaptor.capture());
        assertEquals(ProjectProcessHandoverStatusEnum.APPROVED.getStatus(), reviewCaptor.getValue().getStatus());
        assertEquals(remark, reviewCaptor.getValue().getReviewRemark());
        assertNull(reviewCaptor.getValue().getRemark());
        ArgumentCaptor<ProjectProcessTaskDO> taskCaptor = ArgumentCaptor.forClass(ProjectProcessTaskDO.class);
        verify(projectProcessTaskMapper).updateForHandoverReview(taskCaptor.capture());
        assertEquals(previousTask.getId(), taskCaptor.getValue().getId());
        assertEquals(ProjectProcessStatusEnum.FINISHED.getStatus(), taskCaptor.getValue().getStatus());
        assertEquals(0, new BigDecimal("100.0000").compareTo(taskCaptor.getValue().getProgressPercent()));
        assertNotNull(taskCaptor.getValue().getFinishTime());
        assertEquals("22", taskCaptor.getValue().getUpdater());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectProcessHandoverReviewMapper, projectBaseMapper, projectProcessTaskMapper,
                projectProcessProgressService, projectOperationLogService);
        order.verify(projectProcessHandoverReviewMapper).selectById(eq(review.getId()));
        order.verify(projectBaseMapper).selectByIdForHandoverReviewForUpdate(eq(review.getProjectId()));
        order.verify(projectProcessTaskMapper).selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()));
        order.verify(projectProcessHandoverReviewMapper).selectByIdForUpdate(eq(review.getId()));
        order.verify(projectProcessHandoverReviewMapper).updateById(any(ProjectProcessHandoverReviewDO.class));
        order.verify(projectProcessTaskMapper).updateForHandoverReview(any(ProjectProcessTaskDO.class));
        order.verify(projectProcessProgressService).recalculateProjectProgress(eq(previousTask.getProjectId()));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertHandoverLog(logCaptor.getValue(), review, previousTask, reviewCaptor.getValue(),
                taskCaptor.getValue(), "handover_approve", "工序交接通过", 22L, null, remark);
    }

    @Test
    void testApprove_allowsMissingOptionalRemark() {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectProcessHandoverReviewMapper.selectByIdForUpdate(eq(review.getId()))).thenReturn(review);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessHandoverReviewMapper.updateById(any(ProjectProcessHandoverReviewDO.class))).thenReturn(1);
        when(projectProcessTaskMapper.updateForHandoverReview(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessHandoverService.approve(review.getId(), 22L, null);

        ArgumentCaptor<ProjectProcessHandoverReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(ProjectProcessHandoverReviewDO.class);
        verify(projectProcessHandoverReviewMapper).updateById(reviewCaptor.capture());
        assertNull(reviewCaptor.getValue().getReviewRemark());
    }

    @Test
    void testApprove_longRemarkFailsBeforeLookupOrSideEffects() {
        String remark = "  " + emojiText(501) + "  ";

        assertServiceException(() -> projectProcessHandoverService.approve(500L, 22L, remark),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectProcessHandoverReviewMapper, projectProcessTaskMapper,
                projectProcessProgressService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testApprove_nonSingleReviewUpdateFailsBeforeTaskUpdateAndSideEffects(int affectedRows) {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectProcessHandoverReviewMapper.selectByIdForUpdate(eq(review.getId()))).thenReturn(review);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessHandoverReviewMapper.updateById(any(ProjectProcessHandoverReviewDO.class)))
                .thenReturn(affectedRows);

        assertPersistenceWriteFailure("approve.updateReview", affectedRows,
                () -> projectProcessHandoverService.approve(review.getId(), 22L, null));

        verify(projectProcessTaskMapper, never()).updateForHandoverReview(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessProgressService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testApprove_nonSinglePreviousTaskUpdateFailsBeforeProgressAndLog(int affectedRows) {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectProcessHandoverReviewMapper.selectByIdForUpdate(eq(review.getId()))).thenReturn(review);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessHandoverReviewMapper.updateById(any(ProjectProcessHandoverReviewDO.class))).thenReturn(1);
        when(projectProcessTaskMapper.updateForHandoverReview(any(ProjectProcessTaskDO.class))).thenReturn(affectedRows);

        assertPersistenceWriteFailure("approve.updatePreviousTask", affectedRows,
                () -> projectProcessHandoverService.approve(review.getId(), 22L, null));

        verifyNoInteractions(projectProcessProgressService, projectOperationLogService);
    }

    @Test
    void testApprove_rejectsUserWhoIsNotSnapshotReviewer() {
        ProjectProcessHandoverReviewDO review = pendingReview();
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);

        assertServiceException(() -> projectProcessHandoverService.approve(review.getId(), 33L, null),
                PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED);

        verify(projectProcessHandoverReviewMapper, never()).updateById(any(ProjectProcessHandoverReviewDO.class));
        verifyNoInteractions(projectProcessTaskMapper);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"cancelled", "voided", "completed", "dispatched",
            "pending_acceptance", "unexpected_status"})
    void testApprove_rejectsProjectOutsideProducingBeforeTaskLock(String projectStatus) {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectBaseMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getProjectId())))
                .thenReturn(ProjectBaseDO.builder().id(previousTask.getProjectId()).status(projectStatus).build());

        assertServiceException(() -> projectProcessHandoverService.approve(review.getId(), 22L, null),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectProcessTaskMapper, never()).selectByIdForHandoverReviewForUpdate(any());
        verify(projectProcessHandoverReviewMapper, never()).updateById(any(ProjectProcessHandoverReviewDO.class));
        verify(projectProcessTaskMapper, never()).updateForHandoverReview(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessProgressService, projectOperationLogService);
    }

    @Test
    void testReject_requiresReasonBeforeMutation() {
        assertServiceException(() -> projectProcessHandoverService.reject(500L, 22L, " "),
                PROCESS_HANDOVER_REJECT_REASON_REQUIRED);

        verifyNoInteractions(projectProcessHandoverReviewMapper, projectProcessTaskMapper,
                projectProcessProgressService, projectOperationLogService);
    }

    @Test
    void testReject_requiresNonNullReasonBeforeMutation() {
        assertServiceException(() -> projectProcessHandoverService.reject(500L, 22L, null),
                PROCESS_HANDOVER_REJECT_REASON_REQUIRED);

        verifyNoInteractions(projectProcessHandoverReviewMapper, projectProcessTaskMapper,
                projectProcessProgressService, projectOperationLogService);
    }

    @Test
    void testReject_longReasonFailsBeforeLookupOrSideEffects() {
        String reason = "  " + emojiText(501) + "  ";

        assertServiceException(() -> projectProcessHandoverService.reject(500L, 22L, reason),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verifyNoInteractions(projectProcessHandoverReviewMapper, projectProcessTaskMapper,
                projectProcessProgressService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testReject_nonSingleReviewUpdateFailsBeforeTaskUpdateAndLog(int affectedRows) {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectProcessHandoverReviewMapper.selectByIdForUpdate(eq(review.getId()))).thenReturn(review);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessHandoverReviewMapper.updateById(any(ProjectProcessHandoverReviewDO.class)))
                .thenReturn(affectedRows);

        assertPersistenceWriteFailure("reject.updateReview", affectedRows,
                () -> projectProcessHandoverService.reject(review.getId(), 22L, "不符合"));

        verify(projectProcessTaskMapper, never()).updateForHandoverReview(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessProgressService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testReject_nonSinglePreviousTaskUpdateFailsBeforeLog(int affectedRows) {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectProcessHandoverReviewMapper.selectByIdForUpdate(eq(review.getId()))).thenReturn(review);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessHandoverReviewMapper.updateById(any(ProjectProcessHandoverReviewDO.class))).thenReturn(1);
        when(projectProcessTaskMapper.updateForHandoverReview(any(ProjectProcessTaskDO.class))).thenReturn(affectedRows);

        assertPersistenceWriteFailure("reject.updatePreviousTask", affectedRows,
                () -> projectProcessHandoverService.reject(review.getId(), 22L, "不符合"));

        verifyNoInteractions(projectProcessProgressService, projectOperationLogService);
    }

    @Test
    void testReject_returnsPreviousTaskToInProgress() {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        String reason = emojiText(500);
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectProcessHandoverReviewMapper.selectByIdForUpdate(eq(review.getId()))).thenReturn(review);
        when(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()))).thenReturn(previousTask);
        when(projectProcessHandoverReviewMapper.updateById(any(ProjectProcessHandoverReviewDO.class))).thenReturn(1);
        when(projectProcessTaskMapper.updateForHandoverReview(any(ProjectProcessTaskDO.class))).thenReturn(1);

        projectProcessHandoverService.reject(review.getId(), 22L, "  " + reason + "  ");

        ArgumentCaptor<ProjectProcessHandoverReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(ProjectProcessHandoverReviewDO.class);
        verify(projectProcessHandoverReviewMapper).updateById(reviewCaptor.capture());
        assertEquals(review.getId(), reviewCaptor.getValue().getId());
        assertEquals(ProjectProcessHandoverStatusEnum.REJECTED.getStatus(), reviewCaptor.getValue().getStatus());
        assertEquals(reason, reviewCaptor.getValue().getRejectReason());
        assertNotNull(reviewCaptor.getValue().getReviewedAt());
        ArgumentCaptor<ProjectProcessTaskDO> taskCaptor = ArgumentCaptor.forClass(ProjectProcessTaskDO.class);
        verify(projectProcessTaskMapper).updateForHandoverReview(taskCaptor.capture());
        assertEquals(previousTask.getId(), taskCaptor.getValue().getId());
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), taskCaptor.getValue().getStatus());
        assertEquals("22", taskCaptor.getValue().getUpdater());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectProcessHandoverReviewMapper, projectBaseMapper, projectProcessTaskMapper,
                projectOperationLogService);
        order.verify(projectProcessHandoverReviewMapper).selectById(eq(review.getId()));
        order.verify(projectBaseMapper).selectByIdForHandoverReviewForUpdate(eq(review.getProjectId()));
        order.verify(projectProcessTaskMapper).selectByIdForHandoverReviewForUpdate(eq(previousTask.getId()));
        order.verify(projectProcessHandoverReviewMapper).selectByIdForUpdate(eq(review.getId()));
        order.verify(projectProcessHandoverReviewMapper).updateById(any(ProjectProcessHandoverReviewDO.class));
        order.verify(projectProcessTaskMapper).updateForHandoverReview(any(ProjectProcessTaskDO.class));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertHandoverLog(logCaptor.getValue(), review, previousTask, reviewCaptor.getValue(),
                taskCaptor.getValue(), "handover_reject", "工序交接驳回", 22L, reason, null);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"cancelled", "voided", "completed", "dispatched",
            "pending_acceptance", "unexpected_status"})
    void testReject_rejectsProjectOutsideProducingBeforeTaskLock(String projectStatus) {
        ProjectProcessHandoverReviewDO review = pendingReview();
        ProjectProcessTaskDO previousTask = previousTask()
                .setStatus(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus());
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);
        when(projectBaseMapper.selectByIdForHandoverReviewForUpdate(eq(previousTask.getProjectId())))
                .thenReturn(ProjectBaseDO.builder().id(previousTask.getProjectId()).status(projectStatus).build());

        assertServiceException(() -> projectProcessHandoverService.reject(review.getId(), 22L, "不符合"),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectProcessTaskMapper, never()).selectByIdForHandoverReviewForUpdate(any());
        verify(projectProcessHandoverReviewMapper, never()).updateById(any(ProjectProcessHandoverReviewDO.class));
        verify(projectProcessTaskMapper, never()).updateForHandoverReview(any(ProjectProcessTaskDO.class));
        verifyNoInteractions(projectProcessProgressService, projectOperationLogService);
    }

    @Test
    void testValidatePreviousTaskApproved_rejectsPendingReview() {
        when(projectProcessHandoverReviewMapper.selectLatestByTaskPairForProcessFlow(eq(100L), eq(101L)))
                .thenReturn(pendingReview());

        assertPreviousTaskNotApproved();
    }

    @Test
    void testValidatePreviousTaskApproved_rejectsMissingReview() {
        assertPreviousTaskNotApproved();
    }

    @Test
    void testValidatePreviousTaskApproved_rejectsRejectedReview() {
        when(projectProcessHandoverReviewMapper.selectLatestByTaskPairForProcessFlow(eq(100L), eq(101L)))
                .thenReturn(pendingReview().setStatus(ProjectProcessHandoverStatusEnum.REJECTED.getStatus()));
        assertPreviousTaskNotApproved();
    }

    private void assertPreviousTaskNotApproved() {
        cn.iocoder.yudao.framework.common.exception.ServiceException error = assertThrows(
                cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectProcessHandoverService.validatePreviousTaskApproved(100L, 101L));
        assertEquals(PROCESS_HANDOVER_STATUS_INVALID.getCode(), error.getCode());
        assertEquals("上一工序未审核通过", error.getMessage());
        verifyNoInteractions(projectProcessTaskMapper, projectOperationLogService);
    }

    @Test
    void testValidatePreviousTaskApproved_allowsApprovedReview() {
        when(projectProcessHandoverReviewMapper.selectLatestByTaskPairForProcessFlow(eq(100L), eq(101L)))
                .thenReturn(pendingReview().setStatus(ProjectProcessHandoverStatusEnum.APPROVED.getStatus()));

        projectProcessHandoverService.validatePreviousTaskApproved(100L, 101L);

        verify(projectProcessHandoverReviewMapper).selectLatestByTaskPairForProcessFlow(eq(100L), eq(101L));
    }

    @Test
    void testGetHandoverReview_pendingRequiresSnapshotReviewer() {
        ProjectProcessHandoverReviewDO review = pendingReview();
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);

        assertServiceException(() -> projectProcessHandoverService.getHandoverReview(review.getId(), 33L),
                PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED);
    }

    @Test
    void testGetHandoverReview_approvedHistoryAllowsVisibleProjectUser() {
        ProjectProcessHandoverReviewDO review = pendingReview()
                .setStatus(ProjectProcessHandoverStatusEnum.APPROVED.getStatus());
        when(projectProcessHandoverReviewMapper.selectById(eq(review.getId()))).thenReturn(review);

        ProjectProcessHandoverReviewDO result = projectProcessHandoverService.getHandoverReview(review.getId(), 33L);

        assertSame(review, result);
    }

    @Test
    void testGetHandoverReviewPage_passesLoginUserToScopedMapper() {
        ProjectProcessHandoverPageReqVO pageReqVO = new ProjectProcessHandoverPageReqVO();
        pageReqVO.setProjectId(10L);
        PageResult<ProjectProcessHandoverReviewDO> pageResult =
                new PageResult<>(Collections.singletonList(pendingReview()), 1L);
        when(projectProcessHandoverReviewMapper.selectScopedPage(eq(22L), eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectProcessHandoverReviewDO> result =
                projectProcessHandoverService.getHandoverReviewPage(22L, pageReqVO);

        assertSame(pageResult, result);
    }

    private ProjectProcessTaskDO previousTask() {
        return ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .sortNo(1)
                .ownerUserId(11L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build();
    }

    private ProjectProcessTaskDO nextTask() {
        return ProjectProcessTaskDO.builder()
                .id(101L)
                .projectId(10L)
                .sortNo(2)
                .ownerUserId(22L)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .build();
    }

    private ProjectProcessHandoverReviewDO pendingReview() {
        return ProjectProcessHandoverReviewDO.builder()
                .id(500L)
                .projectId(10L)
                .previousTaskId(100L)
                .nextTaskId(101L)
                .reviewRound(1)
                .status(ProjectProcessHandoverStatusEnum.PENDING.getStatus())
                .submittedBy(11L)
                .reviewerUserId(22L)
                .remark("提交备注")
                .build();
    }

    private String emojiText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

    private void assertPersistenceWriteFailure(String operation, int actualRows, Runnable action) {
        IllegalStateException failure = assertThrows(IllegalStateException.class, action::run);
        assertEquals("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=1", failure.getMessage());
    }

    private void assertHandoverLog(ProjectOperationLogCreateReqDTO log,
            ProjectProcessHandoverReviewDO review, ProjectProcessTaskDO previousTask,
            ProjectProcessHandoverReviewDO reviewUpdate, ProjectProcessTaskDO taskUpdate,
            String actionType, String actionName, Long operatorUserId, String reason, String remark) {
        assertEquals("project_process_handover_review", log.getObjectCode());
        assertEquals(review.getId(), log.getBizId());
        assertEquals(review.getProjectId(), log.getProjectId());
        assertEquals(actionType, log.getActionType());
        assertEquals(actionName, log.getActionName());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertEquals(reason, log.getReason());
        assertEquals(remark, log.getRemark());

        Map<String, Object> beforeSnapshot = log.getBeforeSnapshot();
        assertHandoverSnapshotIdentity(beforeSnapshot, review, previousTask);
        assertEquals(review.getStatus(), beforeSnapshot.get("status"));
        assertEquals(review.getReviewedAt(), beforeSnapshot.get("reviewedAt"));
        assertEquals(review.getRejectReason(), beforeSnapshot.get("rejectReason"));
        assertEquals(review.getRemark(), beforeSnapshot.get("remark"));
        assertEquals(review.getReviewRemark(), beforeSnapshot.get("reviewRemark"));
        assertEquals(previousTask.getStatus(), beforeSnapshot.get("previousTaskStatus"));
        assertEquals(previousTask.getProgressPercent(), beforeSnapshot.get("previousTaskProgressPercent"));
        assertEquals(previousTask.getFinishTime(), beforeSnapshot.get("previousTaskFinishTime"));

        Map<String, Object> afterSnapshot = log.getAfterSnapshot();
        assertHandoverSnapshotIdentity(afterSnapshot, review, previousTask);
        assertEquals(reviewUpdate.getStatus(), afterSnapshot.get("status"));
        assertEquals(reviewUpdate.getReviewedAt(), afterSnapshot.get("reviewedAt"));
        assertEquals(reason, afterSnapshot.get("rejectReason"));
        assertEquals(review.getRemark(), afterSnapshot.get("remark"));
        assertEquals(remark, afterSnapshot.get("reviewRemark"));
        assertEquals(taskUpdate.getStatus(), afterSnapshot.get("previousTaskStatus"));
        assertEquals(taskUpdate.getProgressPercent(), afterSnapshot.get("previousTaskProgressPercent"));
        assertEquals(taskUpdate.getFinishTime(), afterSnapshot.get("previousTaskFinishTime"));
    }

    private void assertHandoverSnapshotIdentity(Map<String, Object> snapshot,
            ProjectProcessHandoverReviewDO review, ProjectProcessTaskDO previousTask) {
        assertEquals(review.getId(), snapshot.get("id"));
        assertEquals(review.getProjectId(), snapshot.get("projectId"));
        assertEquals(review.getPreviousTaskId(), snapshot.get("previousTaskId"));
        assertEquals(review.getNextTaskId(), snapshot.get("nextTaskId"));
        assertEquals(review.getReviewRound(), snapshot.get("reviewRound"));
        assertEquals(review.getSubmittedBy(), snapshot.get("submittedBy"));
        assertEquals(review.getSubmittedAt(), snapshot.get("submittedAt"));
        assertEquals(review.getReviewerUserId(), snapshot.get("reviewerUserId"));
        assertEquals(review.getAttachmentUrls(), snapshot.get("attachmentUrls"));
        assertEquals(previousTask.getOwnerDeptId(), snapshot.get("previousTaskOwnerDeptId"));
        assertEquals(previousTask.getOwnerUserId(), snapshot.get("previousTaskOwnerUserId"));
    }

}
