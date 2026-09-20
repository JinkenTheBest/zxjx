package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectAiSnapshotExecutorServiceTest extends BaseMockitoUnitTest {

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @InjectMocks
    private ProjectAiSnapshotExecutorService executorService;
    @Mock
    private ProjectAiAnalysisTaskMapper taskMapper;
    @Mock
    private ProjectAiSnapshotLockService lockService;
    @Mock
    private ProjectAiSnapshotApplicationService snapshotApplicationService;
    @Mock
    private ProjectAiSnapshotAnalysisOrchestrator analysisOrchestrator;

    @Test
    void executesQueuedSnapshotThroughStructuredReportsAndCompletesOnce() {
        ProjectAiAnalysisTaskDO pending = task(ProjectAiTaskStatusEnum.PENDING);
        ProjectAiAnalysisTaskDO running = task(ProjectAiTaskStatusEnum.RUNNING).setExecutionToken("token-1");
        ProjectAiAnalysisTaskDO completed = task(ProjectAiTaskStatusEnum.SUCCESS);
        when(taskMapper.selectPendingSnapshotList(eq(1))).thenReturn(Collections.singletonList(pending));
        when(lockService.claimPending(pending)).thenReturn(running);
        when(analysisOrchestrator.analyze(any())).thenReturn(analysis(ProjectAiSnapshotAnalysisRegistry.Status.SUCCESS));
        when(snapshotApplicationService.completeSnapshot(eq(running), eq(ProjectAiTaskStatusEnum.SUCCESS),
                anyString(), anyMap(), anyMap())).thenReturn(true);
        when(taskMapper.selectById(1L)).thenReturn(completed);

        ProjectAiTaskExecuteResult result = executorService.executePendingSnapshots(1);

        assertEquals(1, result.getSelectedCount());
        assertEquals(1, result.getSuccessCount());
        verify(analysisOrchestrator).analyze(running);
        verify(snapshotApplicationService).completeSnapshot(eq(running), eq(ProjectAiTaskStatusEnum.SUCCESS),
                anyString(), anyMap(), anyMap());
    }

    @Test
    void partialSnapshotPersistsOnlyFixedFailureMarkerAndReportCode() {
        ProjectAiAnalysisTaskDO pending = task(ProjectAiTaskStatusEnum.PENDING);
        ProjectAiAnalysisTaskDO running = task(ProjectAiTaskStatusEnum.RUNNING).setExecutionToken("token-2");
        ProjectAiAnalysisTaskDO completed = task(ProjectAiTaskStatusEnum.PARTIAL);
        when(lockService.claimPending(pending)).thenReturn(running);
        when(analysisOrchestrator.analyze(any())).thenReturn(analysis(ProjectAiSnapshotAnalysisRegistry.Status.PARTIAL));
        when(snapshotApplicationService.completeSnapshot(eq(running), eq(ProjectAiTaskStatusEnum.PARTIAL),
                anyString(), anyMap(), anyMap())).thenReturn(true);
        when(taskMapper.selectById(1L)).thenReturn(completed);

        executorService.executeSnapshot(pending);

        org.mockito.ArgumentCaptor<String> summaryCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<Map<String, Object>> resultCaptor = org.mockito.ArgumentCaptor.forClass(Map.class);
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<Map<String, Object>> evidenceCaptor = org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(snapshotApplicationService).completeSnapshot(eq(running), eq(ProjectAiTaskStatusEnum.PARTIAL),
                summaryCaptor.capture(), resultCaptor.capture(), evidenceCaptor.capture());

        String persisted = summaryCaptor.getValue() + " " + resultCaptor.getValue() + " " + evidenceCaptor.getValue();
        assertTrue(persisted.contains("failedSections"));
    }

    @Test
    void scheduledSnapshotRunsUnderPersistedScopeUserAndRestoresContext() {
        TenantContextHolder.setTenantId(1001L);
        ProjectAiAnalysisTaskDO pending = task(ProjectAiTaskStatusEnum.PENDING).setScopeUserId(11L);
        ProjectAiAnalysisTaskDO running = task(ProjectAiTaskStatusEnum.RUNNING)
                .setScopeUserId(11L).setExecutionToken("token-scope");
        ProjectAiAnalysisTaskDO completed = task(ProjectAiTaskStatusEnum.SUCCESS).setScopeUserId(11L);
        when(lockService.claimPending(pending)).thenReturn(running);
        when(analysisOrchestrator.analyze(any())).thenAnswer(invocation -> {
            assertEquals(11L, cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
            return analysis(ProjectAiSnapshotAnalysisRegistry.Status.SUCCESS);
        });
        when(snapshotApplicationService.completeSnapshot(eq(running), eq(ProjectAiTaskStatusEnum.SUCCESS),
                anyString(), anyMap(), anyMap())).thenReturn(true);
        when(taskMapper.selectById(1L)).thenReturn(completed);

        executorService.executeSnapshot(pending);

        assertNull(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUser());
    }

    @Test
    void allStructuredAnalysisFailuresPersistOnlyFixedTerminalMarker() {
        ProjectAiAnalysisTaskDO pending = task(ProjectAiTaskStatusEnum.PENDING);
        ProjectAiAnalysisTaskDO running = task(ProjectAiTaskStatusEnum.RUNNING)
                .setTriggerType(ProjectAiSnapshotApplicationService.MANUAL_TRIGGER)
                .setExecutionToken("token-3");
        ProjectAiAnalysisTaskDO failed = task(ProjectAiTaskStatusEnum.FAILED)
                .setErrorMessage("SNAPSHOT_EXECUTION_FAILED");
        when(taskMapper.selectPendingSnapshotList(eq(1))).thenReturn(Collections.singletonList(pending));
        when(lockService.claimPending(pending)).thenReturn(running);
        when(analysisOrchestrator.analyze(any())).thenThrow(new IllegalStateException("secret-value-from-provider"));
        when(snapshotApplicationService.failSnapshot(eq(running), eq("SNAPSHOT_EXECUTION_FAILED"))).thenReturn(true);
        when(taskMapper.selectById(1L)).thenReturn(failed);

        ProjectAiAnalysisTaskDO finalTask = executorService.executeSnapshot(pending
                .setTriggerType(ProjectAiSnapshotApplicationService.MANUAL_TRIGGER));

        assertEquals(ProjectAiTaskStatusEnum.FAILED.getStatus(), finalTask.getStatus());
        assertEquals("SNAPSHOT_EXECUTION_FAILED", finalTask.getErrorMessage());
        assertFalse(finalTask.getErrorMessage().contains("secret-value-from-provider"));
        verify(snapshotApplicationService).failSnapshot(eq(running), eq("SNAPSHOT_EXECUTION_FAILED"));
    }

    @Test
    void runningOrTerminalSnapshotIsNotReprocessed() {
        ProjectAiAnalysisTaskDO running = task(ProjectAiTaskStatusEnum.RUNNING);
        ProjectAiAnalysisTaskDO terminal = task(ProjectAiTaskStatusEnum.SUCCESS);
        ProjectAiAnalysisTaskDO partial = task(ProjectAiTaskStatusEnum.PARTIAL);

        assertSame(running, executorService.executeSnapshot(running));
        assertSame(terminal, executorService.executeSnapshot(terminal));
        assertSame(partial, executorService.executeSnapshot(partial));

        verifyNoInteractions(taskMapper, lockService, snapshotApplicationService, analysisOrchestrator);
    }

    @Test
    void failedAnalysisTransitionsToFailedWithoutCompletingSnapshot() {
        ProjectAiAnalysisTaskDO pending = task(ProjectAiTaskStatusEnum.PENDING);
        ProjectAiAnalysisTaskDO running = task(ProjectAiTaskStatusEnum.RUNNING).setExecutionToken("token-failed");
        ProjectAiAnalysisTaskDO failed = task(ProjectAiTaskStatusEnum.FAILED)
                .setErrorMessage("SNAPSHOT_EXECUTION_FAILED");
        when(lockService.claimPending(pending)).thenReturn(running);
        when(analysisOrchestrator.analyze(any())).thenReturn(analysis(ProjectAiSnapshotAnalysisRegistry.Status.FAILED));
        when(snapshotApplicationService.failSnapshot(eq(running), eq("SNAPSHOT_EXECUTION_FAILED"))).thenReturn(true);
        when(taskMapper.selectById(1L)).thenReturn(failed);

        ProjectAiAnalysisTaskDO result = executorService.executeSnapshot(pending);

        assertSame(failed, result);
        verify(snapshotApplicationService).failSnapshot(eq(running), eq("SNAPSHOT_EXECUTION_FAILED"));
        verify(snapshotApplicationService, never()).completeSnapshot(any(), any(), anyString(), anyMap(), anyMap());
    }

    private ProjectAiAnalysisTaskDO task(ProjectAiTaskStatusEnum status) {
        return ProjectAiAnalysisTaskDO.builder().id(1L).taskNo("snapshot-1")
                .scopeKey("scope-1").scopeUserId(11L).snapshotDate(LocalDate.of(2026, 8, 24))
                .triggerType(ProjectAiSnapshotApplicationService.DAILY_TRIGGER)
                .status(status.getStatus()).build();
    }

    private ProjectAiSnapshotAnalysisRegistry.Analysis analysis(ProjectAiSnapshotAnalysisRegistry.Status status) {
        return new ProjectAiSnapshotAnalysisRegistry.Analysis(status, "snapshot", new java.util.LinkedHashMap<>(),
                new java.util.LinkedHashMap<>(), Collections.emptyList(), new java.util.LinkedHashMap<>());
    }

}
