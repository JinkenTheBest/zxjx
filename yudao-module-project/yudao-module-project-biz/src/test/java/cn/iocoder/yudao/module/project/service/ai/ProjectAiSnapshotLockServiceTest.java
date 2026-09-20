package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotApplicationService.SnapshotScope;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiSnapshotLockServiceTest extends cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiSnapshotLockService lockService;
    @Mock
    private ProjectAiAnalysisTaskMapper taskMapper;

    @Test
    void dailyAndManualRequestsForSameScopeDateShareOneRunningTask() {
        LocalDate snapshotDate = LocalDate.of(2026, 8, 24);
        ProjectAiAnalysisTaskDO daily = task(34L, ProjectAiTaskStatusEnum.RUNNING, "daily-token");
        daily.setTriggerType(ProjectAiSnapshotApplicationService.DAILY_TRIGGER);
        when(taskMapper.selectBySnapshotKey("scope-c", snapshotDate)).thenReturn(daily);

        ProjectAiAnalysisTaskDO dailyClaim = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-c"), snapshotDate, ProjectAiSnapshotApplicationService.DAILY_TRIGGER);
        ProjectAiAnalysisTaskDO manualClaim = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-c"), snapshotDate, ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);

        assertEquals(dailyClaim.getId(), manualClaim.getId());
        assertEquals(dailyClaim.getTriggerType(), manualClaim.getTriggerType());
        verify(taskMapper, never()).updateSnapshotToRunning(any(), any(), any());
    }

    @Test
    void concurrentManualRequestsShareOneRunningTask() {
        LocalDate snapshotDate = LocalDate.of(2026, 8, 24);
        ProjectAiAnalysisTaskDO running = task(35L, ProjectAiTaskStatusEnum.RUNNING, "manual-token");
        running.setTriggerType(ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);
        when(taskMapper.selectBySnapshotKey("scope-manual", snapshotDate)).thenReturn(running);

        ProjectAiAnalysisTaskDO first = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-manual"), snapshotDate,
                ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);
        ProjectAiAnalysisTaskDO second = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-manual"), snapshotDate,
                ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);

        assertEquals(first.getId(), second.getId());
        verify(taskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void manualRefreshAfterTerminalSnapshotCreatesNewVersionAndKeepsOldTask() {
        LocalDate snapshotDate = LocalDate.of(2026, 8, 24);
        ProjectAiAnalysisTaskDO success = task(40L, ProjectAiTaskStatusEnum.SUCCESS, null);
        success.setSnapshotVersion(1L);
        success.setTriggerType(ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);
        when(taskMapper.selectBySnapshotKey("scope-terminal", snapshotDate)).thenReturn(success);
        when(taskMapper.insert(any(ProjectAiAnalysisTaskDO.class))).thenAnswer(invocation -> {
            ProjectAiAnalysisTaskDO inserted = invocation.getArgument(0);
            inserted.setId(41L);
            return 1;
        });

        ProjectAiAnalysisTaskDO refreshed = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-terminal"), snapshotDate,
                ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);

        assertNotEquals(success.getId(), refreshed.getId());
        assertEquals(2L, refreshed.getSnapshotVersion());
        assertTrue(refreshed.getTaskNo().length() <= 64);
        assertEquals(ProjectAiTaskStatusEnum.SUCCESS.getStatus(), success.getStatus());
        verify(taskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void dailyRefreshAfterTerminalSnapshotDoesNotCreateDuplicate() {
        LocalDate snapshotDate = LocalDate.of(2026, 8, 24);
        ProjectAiAnalysisTaskDO success = task(42L, ProjectAiTaskStatusEnum.SUCCESS, null);
        success.setSnapshotVersion(3L);
        success.setTriggerType(ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);
        when(taskMapper.selectBySnapshotKey("scope-daily-terminal", snapshotDate)).thenReturn(success);

        ProjectAiAnalysisTaskDO daily = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-daily-terminal"), snapshotDate,
                ProjectAiSnapshotApplicationService.DAILY_TRIGGER);

        assertEquals(success.getId(), daily.getId());
        assertEquals(3L, daily.getSnapshotVersion());
        verify(taskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void concurrentTerminalManualRefreshReturnsTheWinningVersionAfterUniqueConflict() {
        LocalDate snapshotDate = LocalDate.of(2026, 8, 24);
        ProjectAiAnalysisTaskDO success = task(43L, ProjectAiTaskStatusEnum.SUCCESS, null);
        success.setSnapshotVersion(1L);
        ProjectAiAnalysisTaskDO winner = task(44L, ProjectAiTaskStatusEnum.PENDING, null);
        winner.setSnapshotVersion(2L);
        when(taskMapper.selectBySnapshotKey("scope-race", snapshotDate)).thenReturn(success, winner);
        when(taskMapper.insert(any(ProjectAiAnalysisTaskDO.class)))
                .thenThrow(new DuplicateKeyException("snapshot version already exists"));

        ProjectAiAnalysisTaskDO refreshed = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-race"), snapshotDate,
                ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);

        assertEquals(winner.getId(), refreshed.getId());
        assertEquals(2L, refreshed.getSnapshotVersion());
    }

    @Test
    void acquireLeavesPendingTaskForTheDedicatedExecutor() {
        ProjectAiAnalysisTaskDO pending = task(32L, ProjectAiTaskStatusEnum.PENDING, null);
        when(taskMapper.selectBySnapshotKey("scope-b", LocalDate.of(2026, 8, 24)))
                .thenReturn(pending);
        when(taskMapper.updateSnapshotToRunning(eq(32L), eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), any()))
                .thenReturn(1);

        ProjectAiAnalysisTaskDO enqueued = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-b"), LocalDate.of(2026, 8, 24),
                ProjectAiSnapshotApplicationService.DAILY_TRIGGER);

        assertEquals(ProjectAiTaskStatusEnum.PENDING.getStatus(), enqueued.getStatus());
        assertNull(enqueued.getExecutionToken());
        verify(taskMapper, never()).updateSnapshotToRunning(any(), any(), any());

        ProjectAiAnalysisTaskDO claimed = lockService.claimPending(enqueued);
        assertEquals(ProjectAiTaskStatusEnum.RUNNING.getStatus(), claimed.getStatus());
        assertNotNull(claimed.getExecutionToken());
    }

    @Test
    void failedTaskCanBeRetriedWithFreshExecutionToken() {
        ProjectAiAnalysisTaskDO failed = task(36L, ProjectAiTaskStatusEnum.FAILED, "old-token");
        when(taskMapper.selectBySnapshotKey("scope-d", LocalDate.of(2026, 8, 24)))
                .thenReturn(failed);
        when(taskMapper.updateSnapshotToRunning(eq(36L), eq(ProjectAiTaskStatusEnum.FAILED.getStatus()), any()))
                .thenReturn(1);

        ProjectAiAnalysisTaskDO enqueued = lockService.acquire(
                new SnapshotScope(7L, 11L, "scope-d"), LocalDate.of(2026, 8, 24),
                ProjectAiSnapshotApplicationService.MANUAL_TRIGGER);

        ProjectAiAnalysisTaskDO retried = lockService.claimPending(enqueued);
        assertEquals(ProjectAiTaskStatusEnum.RUNNING.getStatus(), retried.getStatus());
        assertNotNull(retried.getExecutionToken());
        assertNotEquals("old-token", retried.getExecutionToken());
    }

    @Test
    void staleExecutionTokenCannotCompleteTask() {
        ProjectAiAnalysisTaskDO running = task(33L, ProjectAiTaskStatusEnum.RUNNING, "old-token");
        when(taskMapper.updateSnapshotStatus(33L, "old-token", ProjectAiTaskStatusEnum.RUNNING.getStatus(),
                ProjectAiTaskStatusEnum.SUCCESS.getStatus(), null)).thenReturn(0);

        assertFalse(lockService.transitionToTerminal(running, ProjectAiTaskStatusEnum.SUCCESS, null));
    }

    private ProjectAiAnalysisTaskDO task(Long id, ProjectAiTaskStatusEnum status, String token) {
        return ProjectAiAnalysisTaskDO.builder().id(id).status(status.getStatus()).executionToken(token).build();
    }

}
