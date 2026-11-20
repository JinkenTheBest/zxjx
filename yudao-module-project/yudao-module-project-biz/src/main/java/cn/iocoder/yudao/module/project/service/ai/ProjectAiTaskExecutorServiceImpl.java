package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.List;

@Service
@Validated
@Slf4j
public class ProjectAiTaskExecutorServiceImpl implements ProjectAiTaskExecutorService {

    private static final String FAILURE_CODE = "AI_TASK_EXECUTION_FAILED";
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;
    private static final String PROJECT_SUMMARY_TRIGGER_PREFIX = "project_summary";
    private static final String REPORT_SUMMARY_TRIGGER_PREFIX = "report_summary";
    private static final String COST_APPLY_REVIEW_TRIGGER_TYPE = "cost_apply_review";
    private static final String MATERIAL_REQUISITION_REVIEW_TRIGGER_TYPE = "material_requisition_review";
    private static final String BIZ_TYPE_INVENTORY = "inventory";
    private static final String INVENTORY_WARNING_TRIGGER_TYPE = "inventory_warning";
    private static final String[] REPORT_CODES = {
            "overdue_projects", "project_progress", "project_status", "project_rank", "profit_rank",
            "work_hours", "material", "expense", "cost_structure", "warning_list"
    };

    @Resource
    private ProjectAiAnalysisTaskMapper projectAiAnalysisTaskMapper;
    @Resource
    private ProjectAiAnalysisService projectAiAnalysisService;

    @Override
    public ProjectAiTaskExecuteResult executePendingTasks(Integer limit) {
        List<ProjectAiAnalysisTaskDO> tasks = projectAiAnalysisTaskMapper.selectPendingList(normalizeLimit(limit));
        ProjectAiTaskExecuteResult result = new ProjectAiTaskExecuteResult().setSelectedCount(tasks.size());
        for (ProjectAiAnalysisTaskDO task : tasks) {
            if (!claimTask(task)) {
                result.incrementSkippedCount();
                continue;
            }
            if (ProjectAiReceiptTrendClosure.matchesTask(task.getBizType(), task.getBizId(), task.getTriggerType())) {
                failTask(result, task, ProjectAiReceiptTrendClosure.MESSAGE);
                continue;
            }
            try {
                executeTask(task);
                result.incrementSuccessCount();
            } catch (Exception ignored) {
                failTask(result, task, FAILURE_CODE);
            }
        }
        return result;
    }

    private void failTask(ProjectAiTaskExecuteResult result, ProjectAiAnalysisTaskDO task, String failureMessage) {
        result.incrementFailedCount();
        result.addFailureMessage(failureMessage);
        log.error("[executePendingTasks][AI任务执行失败，任务ID={}，任务编号={}，原因={}]",
                task.getId(), task.getTaskNo(), failureMessage);
        projectAiAnalysisService.markTaskFailed(task.getId(), failureMessage);
    }

    private boolean claimTask(ProjectAiAnalysisTaskDO task) {
        return projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(task.getId(),
                ProjectAiTaskStatusEnum.PENDING.getStatus(), ProjectAiTaskStatusEnum.RUNNING.getStatus()) > 0;
    }

    private void executeTask(ProjectAiAnalysisTaskDO task) {
        if (ProjectBizTypeConstants.PROJECT.equals(task.getBizType())
                && isProjectSummaryTrigger(task.getTriggerType())) {
            projectAiAnalysisService.analyzeProject(task.getBizId(), resolveProjectTriggerReason(task.getTriggerType()));
            return;
        }
        if (ProjectBizTypeConstants.COST_APPLY.equals(task.getBizType())
                && COST_APPLY_REVIEW_TRIGGER_TYPE.equals(task.getTriggerType())) {
            projectAiAnalysisService.analyzeCostApply(task.getBizId());
            return;
        }
        if (ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(task.getBizType())
                && MATERIAL_REQUISITION_REVIEW_TRIGGER_TYPE.equals(task.getTriggerType())) {
            projectAiAnalysisService.analyzeMaterialRequisition(task.getBizId());
            return;
        }
        if (BIZ_TYPE_INVENTORY.equals(task.getBizType())
                && INVENTORY_WARNING_TRIGGER_TYPE.equals(task.getTriggerType())) {
            projectAiAnalysisService.analyzeInventory(task.getBizId());
            return;
        }
        if (ProjectBizTypeConstants.REPORT.equals(task.getBizType())
                && isReportSummaryTrigger(task.getTriggerType())) {
            String[] reportTrigger = resolveReportTrigger(task.getTriggerType());
            projectAiAnalysisService.analyzeReport(reportTrigger[0], reportTrigger[1]);
            return;
        }
        throw new IllegalArgumentException("Unsupported AI task, bizType=" + task.getBizType()
                + ", triggerType=" + task.getTriggerType());
    }

    private boolean isProjectSummaryTrigger(String triggerType) {
        return PROJECT_SUMMARY_TRIGGER_PREFIX.equals(triggerType)
                || (triggerType != null && triggerType.startsWith(PROJECT_SUMMARY_TRIGGER_PREFIX + "_"));
    }

    private String resolveProjectTriggerReason(String triggerType) {
        if (PROJECT_SUMMARY_TRIGGER_PREFIX.equals(triggerType)) {
            return null;
        }
        return triggerType.substring((PROJECT_SUMMARY_TRIGGER_PREFIX + "_").length());
    }

    private boolean isReportSummaryTrigger(String triggerType) {
        return triggerType != null && triggerType.startsWith(REPORT_SUMMARY_TRIGGER_PREFIX + "_");
    }

    private String[] resolveReportTrigger(String triggerType) {
        String payload = triggerType.substring((REPORT_SUMMARY_TRIGGER_PREFIX + "_").length());
        for (String reportCode : REPORT_CODES) {
            if (payload.equals(reportCode)) {
                return new String[]{reportCode, null};
            }
            if (payload.startsWith(reportCode + "_")) {
                return new String[]{reportCode, payload.substring((reportCode + "_").length())};
            }
        }
        throw new IllegalArgumentException("Unsupported report AI trigger, triggerType=" + triggerType);
    }

    private Integer normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        return Math.max(1, Math.min(limit, MAX_LIMIT));
    }

}
