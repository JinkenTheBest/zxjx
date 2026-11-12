package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessHandoverStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleServiceImpl;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionPolicy;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportService;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportServiceImpl;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_OPERATOR_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_PROCESS_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;

@Import({ProjectProcessHandoverServiceImpl.class, ProjectProcessTaskServiceImpl.class,
        ProjectProcessProgressService.class,
        ProjectLifecycleServiceImpl.class, ProjectLifecycleTransitionPolicy.class,
        ProjectOperationLogServiceImpl.class, ProjectWorkReportServiceImpl.class})
class ProjectProcessHandoverMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 930080L;

    @Resource
    private ProjectProcessHandoverService projectProcessHandoverService;
    @Resource
    private ProjectProcessTaskService projectProcessTaskService;
    @Resource
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectOperationLogMapper projectOperationLogMapper;
    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private ProjectWorkReportService projectWorkReportService;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockBean
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean
    private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @MockBean
    private ProjectDispatchHistoryService projectDispatchHistoryService;
    @MockBean
    private ProjectAcceptanceApplicationService projectAcceptanceApplicationService;
    @SpyBean
    private ProjectOperationLogService projectOperationLogService;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        clearInvocations(projectTechnicalPrepareService, projectDispatchHistoryService);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void testSequentialApproveRejectAndRoundTwo() {
        TaskPair approvedPair = createTaskPair("approve", 11L, 22L);

        assertServiceCode(PROCESS_TASK_OPERATOR_UNAUTHORIZED, () -> projectProcessTaskService.finishProcessTask(
                approvedPair.previous.getId(), 99L, Collections.emptyList(), null));
        projectProcessTaskService.finishProcessTask(
                approvedPair.previous.getId(), 11L, Collections.singletonList("/handover/a.pdf"), "交接");
        assertEquals(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus(),
                projectProcessTaskMapper.selectById(approvedPair.previous.getId()).getStatus());
        ProjectProcessHandoverReviewDO pending = projectProcessHandoverReviewMapper.selectLatestByTaskPair(
                approvedPair.previous.getId(), approvedPair.next.getId());
        assertEquals(22L, pending.getReviewerUserId());
        assertEquals(1, pending.getReviewRound());
        assertServiceCode(PROCESS_HANDOVER_STATUS_INVALID,
                () -> projectProcessTaskService.startProcessTask(approvedPair.next.getId(), 22L));
        assertServiceCode(PROCESS_HANDOVER_STATUS_INVALID, () -> projectProcessTaskService.assignProcessTask(
                approvedPair.next.getId(), 20L, 33L, 40L, "审核中改派"));
        assertServiceCode(PROCESS_HANDOVER_DUPLICATE, () -> projectProcessHandoverService.submit(
                approvedPair.previous.getId(), 11L, Collections.emptyList(), null));
        assertServiceCode(PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED,
                () -> projectProcessHandoverService.approve(pending.getId(), 33L, null));

        projectProcessHandoverService.approve(pending.getId(), 22L, "通过");
        assertEquals(0, new BigDecimal("50.0000").compareTo(
                projectBaseMapper.selectById(approvedPair.previous.getProjectId()).getProgressPercent()));
        projectProcessTaskService.startProcessTask(approvedPair.next.getId(), 22L);
        assertEquals(ProjectProcessStatusEnum.FINISHED.getStatus(),
                projectProcessTaskMapper.selectById(approvedPair.previous.getId()).getStatus());
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                projectProcessTaskMapper.selectById(approvedPair.next.getId()).getStatus());

        TaskPair rejectedPair = createTaskPair("reject", 11L, 22L);
        projectProcessTaskService.finishProcessTask(
                rejectedPair.previous.getId(), 11L, Collections.emptyList(), "第一次");
        ProjectProcessHandoverReviewDO roundOne = projectProcessHandoverReviewMapper.selectLatestByTaskPair(
                rejectedPair.previous.getId(), rejectedPair.next.getId());
        projectProcessHandoverService.reject(roundOne.getId(), 22L, "尺寸不符");
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                projectProcessTaskMapper.selectById(rejectedPair.previous.getId()).getStatus());
        ProjectProcessHandoverReviewDO rejectedRoundOne =
                projectProcessHandoverReviewMapper.selectById(roundOne.getId());
        assertEquals(ProjectProcessHandoverStatusEnum.REJECTED.getStatus(), rejectedRoundOne.getStatus());
        assertEquals("尺寸不符", rejectedRoundOne.getRejectReason());
        assertNotNull(rejectedRoundOne.getReviewedAt());

        projectProcessTaskService.finishProcessTask(
                rejectedPair.previous.getId(), 11L, Collections.emptyList(), "第二次");
        ProjectProcessHandoverReviewDO roundTwo = projectProcessHandoverReviewMapper.selectLatestByTaskPair(
                rejectedPair.previous.getId(), rejectedPair.next.getId());
        ProjectProcessHandoverReviewDO storedRoundOne =
                projectProcessHandoverReviewMapper.selectById(roundOne.getId());
        assertEquals(2, roundTwo.getReviewRound());
        assertEquals(rejectedRoundOne.getStatus(), storedRoundOne.getStatus());
        assertEquals(rejectedRoundOne.getRejectReason(), storedRoundOne.getRejectReason());
        assertEquals(rejectedRoundOne.getReviewedAt(), storedRoundOne.getReviewedAt());
        assertEquals(rejectedRoundOne.getRemark(), storedRoundOne.getRemark());
        assertEquals(rejectedRoundOne.getReviewRound(), storedRoundOne.getReviewRound());
        assertEquals(ProjectProcessHandoverStatusEnum.PENDING.getStatus(), roundTwo.getStatus());
        assertEquals("第一次", storedRoundOne.getRemark());
        assertEquals("第二次", roundTwo.getRemark());
    }

    @Test
    void testSubmitVsNextReassignmentReviewerMatchesFinalOwner() throws Exception {
        TaskPair pair = createTaskPair("submit-reassign", 11L, 22L);

        List<Throwable> outcomes = runConcurrently(
                () -> projectProcessHandoverService.submit(
                        pair.previous.getId(), 11L, Collections.emptyList(), "并发交接"),
                () -> projectProcessTaskService.assignProcessTask(
                        pair.next.getId(), 20L, 33L, 40L, "并发改派"));

        assertNull(outcomes.get(0));
        if (outcomes.get(1) != null) {
            assertServiceCode(PROCESS_HANDOVER_STATUS_INVALID, outcomes.get(1));
        }
        ProjectProcessHandoverReviewDO review = projectProcessHandoverReviewMapper.selectLatestByTaskPair(
                pair.previous.getId(), pair.next.getId());
        ProjectProcessTaskDO finalNext = projectProcessTaskMapper.selectById(pair.next.getId());
        assertNotNull(review);
        assertEquals(finalNext.getOwnerUserId(), review.getReviewerUserId());
    }

    @Test
    void testOldOwnerStartVsReassignmentSerializes() throws Exception {
        ProjectBaseDO project = createProject("start-reassign");
        ProjectProcessTaskDO task = createTask(project.getId(), 1, 30L,
                ProjectProcessStatusEnum.PENDING.getStatus(), new BigDecimal("100.0000"));

        List<Throwable> outcomes = runConcurrently(
                () -> projectProcessTaskService.startProcessTask(task.getId(), 30L),
                () -> projectProcessTaskService.assignProcessTask(task.getId(), 20L, 31L, 40L, "并发改派"));

        assertNull(outcomes.get(1));
        if (outcomes.get(0) != null) {
            assertServiceCode(PROCESS_TASK_OPERATOR_UNAUTHORIZED, outcomes.get(0));
        }
        ProjectProcessTaskDO stored = projectProcessTaskMapper.selectById(task.getId());
        assertEquals(31L, stored.getOwnerUserId());
        assertTrue(Arrays.asList(ProjectProcessStatusEnum.PENDING.getStatus(),
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus()).contains(stored.getStatus()));
    }

    @Test
    void testSubmitVsNextStartUsesConsistentLockOrder() throws Exception {
        TaskPair pair = createTaskPair("submit-start", 11L, 22L);

        List<Throwable> outcomes = runConcurrentlyWithInitialTaskLocks(
                pair.previous.getId(), () -> projectProcessHandoverService.submit(
                        pair.previous.getId(), 11L, Collections.emptyList(), "并发交接"),
                pair.next.getId(), () -> projectProcessTaskService.startProcessTask(pair.next.getId(), 22L));

        assertNull(outcomes.get(0));
        assertServiceCode(PROCESS_HANDOVER_STATUS_INVALID, outcomes.get(1));
        ProjectProcessHandoverReviewDO review = projectProcessHandoverReviewMapper.selectLatestByTaskPair(
                pair.previous.getId(), pair.next.getId());
        assertNotNull(review);
        assertEquals(ProjectProcessHandoverStatusEnum.PENDING.getStatus(), review.getStatus());
    }

    @Test
    void testConcurrentApproveRejectOnlyOneCommits() throws Exception {
        TaskPair pair = createTaskPair("approve-reject", 11L, 22L);
        projectProcessTaskService.finishProcessTask(
                pair.previous.getId(), 11L, Collections.emptyList(), "待并发审核");
        ProjectProcessHandoverReviewDO pending = projectProcessHandoverReviewMapper.selectLatestByTaskPair(
                pair.previous.getId(), pair.next.getId());

        List<Throwable> outcomes = runConcurrently(
                () -> projectProcessHandoverService.approve(pending.getId(), 22L, "通过"),
                () -> projectProcessHandoverService.reject(pending.getId(), 22L, "驳回"));

        assertEquals(1L, outcomes.stream().filter(outcome -> outcome == null).count());
        Throwable failure = outcomes.stream().filter(outcome -> outcome != null).findFirst().orElse(null);
        assertNotNull(failure);
        assertServiceCode(PROCESS_HANDOVER_STATUS_INVALID, failure);
        ProjectProcessHandoverReviewDO storedReview = projectProcessHandoverReviewMapper.selectById(pending.getId());
        ProjectProcessTaskDO storedTask = projectProcessTaskMapper.selectById(pair.previous.getId());
        if (ProjectProcessHandoverStatusEnum.APPROVED.getStatus().equals(storedReview.getStatus())) {
            assertEquals(ProjectProcessStatusEnum.FINISHED.getStatus(), storedTask.getStatus());
        } else {
            assertEquals(ProjectProcessHandoverStatusEnum.REJECTED.getStatus(), storedReview.getStatus());
            assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), storedTask.getStatus());
            assertEquals("驳回", storedReview.getRejectReason());
        }
    }

    @Test
    void testApproveRollsBackReviewTaskAndProgressWhenOperationLogFails() {
        TaskPair pair = createTaskPair("approve-log-rollback", 11L, 22L);
        projectProcessTaskService.finishProcessTask(
                pair.previous.getId(), 11L, Collections.emptyList(), "待审核");
        ProjectProcessHandoverReviewDO pending = projectProcessHandoverReviewMapper.selectLatestByTaskPair(
                pair.previous.getId(), pair.next.getId());
        ProjectProcessTaskDO taskBefore = projectProcessTaskMapper.selectById(pair.previous.getId());
        ProjectBaseDO projectBefore = projectBaseMapper.selectById(pair.previous.getProjectId());
        doThrow(new IllegalStateException("handover-log-failure"))
                .when(projectOperationLogService).createOperationLog(any());

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessHandoverService.approve(pending.getId(), 22L, "通过"));

        assertEquals("handover-log-failure", failure.getMessage());
        ProjectProcessHandoverReviewDO reviewAfter = projectProcessHandoverReviewMapper.selectById(pending.getId());
        assertEquals(ProjectProcessHandoverStatusEnum.PENDING.getStatus(), reviewAfter.getStatus());
        assertNull(reviewAfter.getReviewedAt());
        assertNull(reviewAfter.getReviewRemark());
        ProjectProcessTaskDO taskAfter = projectProcessTaskMapper.selectById(pair.previous.getId());
        assertEquals(taskBefore.getStatus(), taskAfter.getStatus());
        assertEquals(taskBefore.getProgressPercent(), taskAfter.getProgressPercent());
        assertEquals(taskBefore.getFinishTime(), taskAfter.getFinishTime());
        assertEquals(projectBefore.getProgressPercent(),
                projectBaseMapper.selectById(pair.previous.getProjectId()).getProgressPercent());
        assertEquals(0, projectOperationLogMapper.selectList(
                new LambdaQueryWrapper<ProjectOperationLogDO>()
                        .eq(ProjectOperationLogDO::getBizId, pending.getId())
                        .eq(ProjectOperationLogDO::getActionType, "handover_approve")).size());
    }

    @Test
    void testWorkReportCannotBypassStartOrPendingReview() {
        TaskPair pair = createTaskPair("work-report-guard", 11L, 22L);

        assertServiceCode(WORK_REPORT_PROCESS_STATUS_INVALID, () -> projectWorkReportService.createMyWorkReport(
                22L, 20L, workReportReq(pair.next.getId())));
        assertEquals(ProjectProcessStatusEnum.PENDING.getStatus(),
                projectProcessTaskMapper.selectById(pair.next.getId()).getStatus());

        projectProcessTaskService.finishProcessTask(
                pair.previous.getId(), 11L, Collections.emptyList(), "待审核");
        assertServiceCode(WORK_REPORT_PROCESS_STATUS_INVALID, () -> projectWorkReportService.createMyWorkReport(
                11L, 20L, workReportReq(pair.previous.getId())));
        assertEquals(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus(),
                projectProcessTaskMapper.selectById(pair.previous.getId()).getStatus());
        assertNotNull(projectProcessHandoverReviewMapper.selectPendingByRelatedTaskId(pair.previous.getId()));
        assertEquals(0, projectWorkReportMapper.selectList(
                new LambdaQueryWrapper<ProjectWorkReportDO>()
                        .eq(ProjectWorkReportDO::getProjectId, pair.previous.getProjectId())).size());
    }

    @Test
    void testStartRejectsApprovalFromObsoletePreviousTaskPair() {
        ProjectBaseDO project = createProject("obsolete-pair");
        ProjectProcessTaskDO first = createTask(project.getId(), 1, 11L,
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), new BigDecimal("50.0000"));
        ProjectProcessTaskDO last = createTask(project.getId(), 3, 22L,
                ProjectProcessStatusEnum.PENDING.getStatus(), new BigDecimal("50.0000"));
        projectProcessTaskService.finishProcessTask(first.getId(), 11L, Collections.emptyList(), "原相邻交接");
        ProjectProcessHandoverReviewDO originalReview = projectProcessHandoverReviewMapper.selectLatestByTaskPair(
                first.getId(), last.getId());
        projectProcessHandoverService.approve(originalReview.getId(), 22L, "原相邻通过");
        ProjectProcessTaskDO insertedMiddle = createTask(project.getId(), 2, 33L,
                ProjectProcessStatusEnum.PENDING.getStatus(), BigDecimal.ZERO.setScale(4));

        assertServiceCode(PROCESS_HANDOVER_STATUS_INVALID,
                () -> projectProcessTaskService.startProcessTask(last.getId(), 22L));

        assertEquals(ProjectProcessStatusEnum.PENDING.getStatus(),
                projectProcessTaskMapper.selectById(last.getId()).getStatus());
        assertEquals(insertedMiddle.getId(), projectProcessTaskMapper.selectPreviousTask(last).getId());
    }

    @Test
    void testConcurrentFinalFinishTransitionsOnce() throws Exception {
        ProjectBaseDO project = createProject("final-finish");
        ProjectProcessTaskDO task = createTask(project.getId(), 1, 30L,
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), new BigDecimal("100.0000"));

        List<Throwable> outcomes = runConcurrently(
                () -> projectProcessTaskService.finishProcessTask(
                        task.getId(), 30L, Collections.emptyList(), "生产完成"),
                () -> projectProcessTaskService.finishProcessTask(
                        task.getId(), 30L, Collections.emptyList(), "生产完成"));

        assertEquals(1L, outcomes.stream().filter(outcome -> outcome == null).count());
        Throwable failure = outcomes.stream().filter(outcome -> outcome != null).findFirst().orElse(null);
        assertNotNull(failure);
        assertServiceCode(PROCESS_TASK_STATUS_INVALID, failure);
        assertEquals(ProjectProcessStatusEnum.FINISHED.getStatus(),
                projectProcessTaskMapper.selectById(task.getId()).getStatus());
        assertEquals(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(),
                projectBaseMapper.selectById(project.getId()).getStatus());
        List<ProjectOperationLogDO> logs = projectOperationLogMapper.selectList(
                new LambdaQueryWrapper<ProjectOperationLogDO>()
                        .eq(ProjectOperationLogDO::getProjectId, project.getId())
                        .eq(ProjectOperationLogDO::getActionType, "production_finished"));
        assertEquals(1, logs.size());
        assertEquals(30L, logs.get(0).getOperatorUserId());
        assertEquals(ProjectMainStatusEnum.PRODUCING.getStatus(), logs.get(0).getBeforeSnapshot().get("status"));
        assertEquals(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(),
                logs.get(0).getAfterSnapshot().get("status"));
    }

    private TaskPair createTaskPair(String suffix, Long previousOwner, Long nextOwner) {
        ProjectBaseDO project = createProject(suffix);
        ProjectProcessTaskDO previous = createTask(project.getId(), 1, previousOwner,
                ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), new BigDecimal("50.0000"));
        ProjectProcessTaskDO next = createTask(project.getId(), 2, nextOwner,
                ProjectProcessStatusEnum.PENDING.getStatus(), new BigDecimal("50.0000"));
        return new TaskPair(previous, next);
    }

    private ProjectBaseDO createProject(String suffix) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("HANDOVER-IT-" + suffix)
                .projectName("Handover IT " + suffix)
                .productQty(new BigDecimal("1.0000"))
                .ownerUserId(40L)
                .ownerDeptId(20L)
                .status(ProjectMainStatusEnum.PRODUCING.getStatus())
                .build();
        projectBaseMapper.insert(project);
        return project;
    }

    private ProjectProcessTaskDO createTask(Long projectId, int sortNo, Long ownerUserId,
            String status, BigDecimal weightPercent) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .projectId(projectId)
                .processCode("IT-" + sortNo)
                .processName("IT Process " + sortNo)
                .sortNo(sortNo)
                .weightPercent(weightPercent)
                .ownerDeptId(20L)
                .ownerUserId(ownerUserId)
                .status(status)
                .progressPercent(BigDecimal.ZERO.setScale(4))
                .build();
        projectProcessTaskMapper.insert(task);
        return task;
    }

    private ProjectWorkReportSaveReqVO workReportReq(Long taskId) {
        ProjectWorkReportSaveReqVO reqVO = new ProjectWorkReportSaveReqVO();
        reqVO.setProcessTaskId(taskId);
        reqVO.setReportUserId(999L);
        reqVO.setReportDeptId(999L);
        reqVO.setReportDate(LocalDate.of(2026, 7, 13));
        reqVO.setWorkHours(new BigDecimal("1.0000"));
        reqVO.setProgressPercent(new BigDecimal("10.0000"));
        reqVO.setReportContent("不应写入");
        return reqVO;
    }

    private List<Throwable> runConcurrently(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Throwable> firstFuture = executor.submit(() -> runAfterBarrier(first, ready, start));
            Future<Throwable> secondFuture = executor.submit(() -> runAfterBarrier(second, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return Arrays.asList(firstFuture.get(20, TimeUnit.SECONDS),
                    secondFuture.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private List<Throwable> runConcurrentlyWithInitialTaskLocks(Long firstTaskId, Runnable first,
            Long secondTaskId, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Throwable> firstFuture = executor.submit(
                    () -> runAfterInitialTaskLock(firstTaskId, first, ready, start));
            Future<Throwable> secondFuture = executor.submit(
                    () -> runAfterInitialTaskLock(secondTaskId, second, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return Arrays.asList(firstFuture.get(20, TimeUnit.SECONDS),
                    secondFuture.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Throwable runAfterInitialTaskLock(Long taskId, Runnable action,
            CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setTenantId(TENANT_ID);
        try {
            new TransactionTemplate(transactionManager).execute(status -> {
                assertNotNull(projectProcessTaskMapper.selectByIdForUpdate(taskId));
                ready.countDown();
                awaitBarrier(start);
                action.run();
                return null;
            });
            return null;
        } catch (Throwable throwable) {
            return throwable;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private Throwable runAfterBarrier(Runnable action, CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setTenantId(TENANT_ID);
        ready.countDown();
        try {
            awaitBarrier(start);
            action.run();
            return null;
        } catch (Throwable throwable) {
            return throwable;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void awaitBarrier(CountDownLatch start) {
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Concurrent start barrier timed out");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Concurrent start barrier interrupted", ex);
        }
    }

    private void assertServiceCode(ErrorCode errorCode, Runnable action) {
        ServiceException exception = assertThrows(ServiceException.class, action::run);
        assertEquals(errorCode.getCode(), exception.getCode());
    }

    private void assertServiceCode(ErrorCode errorCode, Throwable throwable) {
        assertTrue(throwable instanceof ServiceException, String.valueOf(throwable));
        assertEquals(errorCode.getCode(), ((ServiceException) throwable).getCode());
    }

    private static final class TaskPair {
        private final ProjectProcessTaskDO previous;
        private final ProjectProcessTaskDO next;

        private TaskPair(ProjectProcessTaskDO previous, ProjectProcessTaskDO next) {
            this.previous = previous;
            this.next = next;
        }
    }

}
