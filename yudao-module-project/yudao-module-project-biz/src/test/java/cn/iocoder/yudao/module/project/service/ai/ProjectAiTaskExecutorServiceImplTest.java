package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiTaskExecutorServiceImplTest extends BaseMockitoUnitTest {

    private static final String BIZ_TYPE_INVENTORY = "inventory";

    @InjectMocks
    private ProjectAiTaskExecutorServiceImpl projectAiTaskExecutorService;

    @Mock
    private ProjectAiAnalysisTaskMapper projectAiAnalysisTaskMapper;
    @Mock
    private ProjectAiAnalysisService projectAiAnalysisService;

    @Test
    void testExecutePendingTasks_dispatchesSupportedTasksAndRecordsCounts() {
        ProjectAiAnalysisTaskDO projectTask = buildTask(1L, ProjectBizTypeConstants.PROJECT, 100L,
                "project_summary_manual");
        ProjectAiAnalysisTaskDO costTask = buildTask(2L, ProjectBizTypeConstants.COST_APPLY, 200L,
                "cost_apply_review");
        ProjectAiAnalysisTaskDO requisitionTask = buildTask(3L, ProjectBizTypeConstants.MATERIAL_REQUISITION, 300L,
                "material_requisition_review");
        ProjectAiAnalysisTaskDO inventoryTask = buildTask(4L, BIZ_TYPE_INVENTORY, 400L,
                "inventory_warning");
        ProjectAiAnalysisTaskDO reportTask = buildTask(5L, ProjectBizTypeConstants.REPORT, 4L,
                "report_summary_expense_manual");
        ProjectAiAnalysisTaskDO attachmentReportTask = buildTask(6L, ProjectBizTypeConstants.REPORT, 11L,
                "report_summary_warning_list_monthly");
        when(projectAiAnalysisTaskMapper.selectPendingList(eq(10)))
                .thenReturn(Arrays.asList(projectTask, costTask, requisitionTask, inventoryTask, reportTask,
                        attachmentReportTask));
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(1L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(2L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(3L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(4L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(5L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(6L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        when(projectAiAnalysisService.analyzeProject(eq(100L), eq("manual")))
                .thenReturn(new ProjectAiResultRespVO().setId(11L));
        when(projectAiAnalysisService.analyzeCostApply(eq(200L)))
                .thenReturn(new ProjectAiResultRespVO().setId(12L));
        when(projectAiAnalysisService.analyzeMaterialRequisition(eq(300L)))
                .thenReturn(new ProjectAiResultRespVO().setId(13L));
        when(projectAiAnalysisService.analyzeInventory(eq(400L)))
                .thenReturn(new ProjectAiResultRespVO().setId(14L));
        when(projectAiAnalysisService.analyzeReport(eq("expense"), eq("manual")))
                .thenReturn(new ProjectAiResultRespVO().setId(15L));
        when(projectAiAnalysisService.analyzeReport(eq("warning_list"), eq("monthly")))
                .thenReturn(new ProjectAiResultRespVO().setId(16L));

        ProjectAiTaskExecuteResult result = projectAiTaskExecutorService.executePendingTasks(10);

        assertEquals(6, result.getSelectedCount());
        assertEquals(6, result.getSuccessCount());
        assertEquals(0, result.getFailedCount());
        assertEquals(0, result.getSkippedCount());
        verify(projectAiAnalysisService).analyzeProject(eq(100L), eq("manual"));
        verify(projectAiAnalysisService).analyzeCostApply(eq(200L));
        verify(projectAiAnalysisService).analyzeMaterialRequisition(eq(300L));
        verify(projectAiAnalysisService).analyzeInventory(eq(400L));
        verify(projectAiAnalysisService).analyzeReport(eq("expense"), eq("manual"));
        verify(projectAiAnalysisService).analyzeReport(eq("warning_list"), eq("monthly"));
    }

    @Test
    void testExecutePendingTasks_marksQueuedReceiptTrendFailedWithoutAnalysis() {
        ProjectAiAnalysisTaskDO task = buildTask(6L, ProjectBizTypeConstants.REPORT, 10L,
                "report_summary_receipt_trend_monthly");
        when(projectAiAnalysisTaskMapper.selectPendingList(10)).thenReturn(Collections.singletonList(task));
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(6L,
                ProjectAiTaskStatusEnum.PENDING.getStatus(), ProjectAiTaskStatusEnum.RUNNING.getStatus()))
                .thenReturn(1);

        ProjectAiTaskExecuteResult result = projectAiTaskExecutorService.executePendingTasks(10);

        assertEquals(1, result.getSelectedCount());
        assertEquals(0, result.getSuccessCount());
        assertEquals(1, result.getFailedCount());
        assertEquals(Collections.singletonList("AI回款趋势分析已停用"), result.getFailureMessages());
        verify(projectAiAnalysisService, never()).analyzeReport(any(), any());
        verify(projectAiAnalysisService).markTaskFailed(6L, "AI回款趋势分析已停用");
    }

    @Test
    void testExecutePendingTasks_marksFailedAndContinues() {
        ProjectAiAnalysisTaskDO unsupportedTask = buildTask(5L, ProjectBizTypeConstants.RECEIPT_RECORD, 500L,
                "receipt_risk_review");
        ProjectAiAnalysisTaskDO costTask = buildTask(6L, ProjectBizTypeConstants.COST_APPLY, 600L,
                "cost_apply_review");
        when(projectAiAnalysisTaskMapper.selectPendingList(eq(10)))
                .thenReturn(Arrays.asList(unsupportedTask, costTask));
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(5L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(6L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        when(projectAiAnalysisService.analyzeCostApply(eq(600L)))
                .thenReturn(new ProjectAiResultRespVO().setId(16L));

        ProjectAiTaskExecuteResult result = projectAiTaskExecutorService.executePendingTasks(10);

        assertEquals(2, result.getSelectedCount());
        assertEquals(1, result.getSuccessCount());
        assertEquals(1, result.getFailedCount());
        assertEquals(0, result.getSkippedCount());
        assertEquals(1, result.getFailureMessages().size());
        verify(projectAiAnalysisService).markTaskFailed(eq(5L), eq("AI_TASK_EXECUTION_FAILED"));
        verify(projectAiAnalysisService).analyzeCostApply(eq(600L));
    }

    @Test
    void testExecutePendingTasks_skipsWhenTaskAlreadyClaimed() {
        ProjectAiAnalysisTaskDO costTask = buildTask(7L, ProjectBizTypeConstants.COST_APPLY, 700L,
                "cost_apply_review");
        when(projectAiAnalysisTaskMapper.selectPendingList(eq(10))).thenReturn(Collections.singletonList(costTask));
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(7L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(0);

        ProjectAiTaskExecuteResult result = projectAiTaskExecutorService.executePendingTasks(10);

        assertEquals(1, result.getSelectedCount());
        assertEquals(0, result.getSuccessCount());
        assertEquals(0, result.getFailedCount());
        assertEquals(1, result.getSkippedCount());
        verify(projectAiAnalysisService, never()).analyzeCostApply(eq(700L));
    }

    @Test
    void executePendingTasks_usesFixedFailureIdentifierWithoutUpstreamMessage() {
        ProjectAiAnalysisTaskDO task = ProjectAiAnalysisTaskDO.builder()
                .id(10L)
                .taskNo("AI-project-100-project_summary")
                .bizType("project")
                .bizId(100L)
                .triggerType("project_summary")
                .build();
        when(projectAiAnalysisTaskMapper.selectPendingList(eq(20))).thenReturn(Collections.singletonList(task));
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(any(), any(), any())).thenReturn(1);
        doThrow(new IllegalStateException("UPSTREAM_SECRET_OR_RAW_RESPONSE"))
                .when(projectAiAnalysisService).analyzeProject(100L, null);

        ProjectAiTaskExecuteResult result = projectAiTaskExecutorService.executePendingTasks(null);

        assertEquals(1, result.getFailedCount());
        assertEquals(Collections.singletonList("AI_TASK_EXECUTION_FAILED"), result.getFailureMessages());
        assertFalse(result.getFailureMessages().toString().contains("UPSTREAM_SECRET_OR_RAW_RESPONSE"));
        verify(projectAiAnalysisService).markTaskFailed(10L, "AI_TASK_EXECUTION_FAILED");
    }

    private ProjectAiAnalysisTaskDO buildTask(Long id, String bizType, Long bizId, String triggerType) {
        return ProjectAiAnalysisTaskDO.builder()
                .id(id)
                .taskNo("AI-" + bizType + "-" + bizId + "-" + triggerType)
                .bizType(bizType)
                .bizId(bizId)
                .triggerType(triggerType)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build();
    }

}
