package cn.iocoder.yudao.module.project.job.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiTaskExecuteResult;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotApplicationService;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotExecutorService;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiTaskExecutorService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ProjectAiAnalysisJobTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiAnalysisJob projectAiAnalysisJob;

    @Mock
    private ProjectAiTaskExecutorService projectAiTaskExecutorService;
    @Mock
    private ProjectAiSnapshotApplicationService projectAiSnapshotApplicationService;
    @Mock
    private ProjectAiSnapshotExecutorService projectAiSnapshotExecutorService;

    @Test
    void testExecute_usesParamLimitAndReturnsSummary() throws Exception {
        when(projectAiTaskExecutorService.executePendingTasks(eq(25))).thenReturn(new ProjectAiTaskExecuteResult()
                .setSelectedCount(2)
                .setSuccessCount(1)
                .setFailedCount(1)
                .setSkippedCount(0));

        String result = projectAiAnalysisJob.execute("25");

        assertTrue(result.contains("selected=2"));
        assertTrue(result.contains("success=1"));
        assertTrue(result.contains("failed=1"));
        assertTrue(result.contains("skipped=0"));
    }

    @Test
    void testExecute_blankParamUsesDefaultLimit() throws Exception {
        when(projectAiTaskExecutorService.executePendingTasks(eq(20))).thenReturn(new ProjectAiTaskExecuteResult()
                .setSelectedCount(0)
                .setSuccessCount(0)
                .setFailedCount(0)
                .setSkippedCount(0));

        String result = projectAiAnalysisJob.execute("");

        assertTrue(result.contains("selected=0"));
    }

    @Test
    void testExecute_snapshotParamEnqueuesDailySnapshots() {
        when(projectAiSnapshotApplicationService.enqueueDailySnapshots(any())).thenReturn(3);
        when(projectAiSnapshotExecutorService.executeAllPendingSnapshots()).thenReturn(new ProjectAiTaskExecuteResult()
                .setSelectedCount(3)
                .setSuccessCount(2)
                .setFailedCount(1)
                .setSkippedCount(0));

        String result = projectAiAnalysisJob.execute("snapshot");

        assertTrue(result.contains("enqueued=3"));
        assertTrue(result.contains("selected=3"));
        assertTrue(result.contains("success=2"));
        assertTrue(result.contains("failed=1"));
    }

    @Test
    void testExecute_snapshotFailureExposesOnlyFixedMarker() {
        when(projectAiSnapshotApplicationService.enqueueDailySnapshots(any()))
                .thenThrow(new IllegalStateException("secret-value-from-provider"));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectAiAnalysisJob.execute("snapshot"));

        assertEquals(ProjectAiSnapshotApplicationService.SNAPSHOT_EXECUTION_FAILED, exception.getMessage());
        assertNull(exception.getCause());
    }

}
