package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotApplicationService.SNAPSHOT_EXECUTION_FAILED;

/**
 * Claims and executes queued dashboard snapshots without changing business data.
 */
@Service
@Validated
@RequiredArgsConstructor
@Slf4j
public class ProjectAiSnapshotExecutorService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private final ProjectAiAnalysisTaskMapper taskMapper;
    private final ProjectAiSnapshotLockService lockService;
    private final ProjectAiSnapshotApplicationService snapshotApplicationService;
    private final ProjectAiSnapshotAnalysisOrchestrator analysisOrchestrator;

    public ProjectAiTaskExecuteResult executePendingSnapshots(Integer limit) {
        List<ProjectAiAnalysisTaskDO> tasks = taskMapper.selectPendingSnapshotList(normalizeLimit(limit));
        ProjectAiTaskExecuteResult result = new ProjectAiTaskExecuteResult().setSelectedCount(tasks.size());
        for (ProjectAiAnalysisTaskDO task : tasks) {
            ProjectAiAnalysisTaskDO completed = executeSnapshot(task);
            if (completed == null) {
                result.incrementSkippedCount();
            } else if (ProjectAiTaskStatusEnum.SUCCESS.getStatus().equals(completed.getStatus())
                    || ProjectAiTaskStatusEnum.PARTIAL.getStatus().equals(completed.getStatus())) {
                result.incrementSuccessCount();
            } else if (ProjectAiTaskStatusEnum.FAILED.getStatus().equals(completed.getStatus())) {
                result.incrementFailedCount();
                result.addFailureMessage(completed.getErrorMessage());
            } else {
                result.incrementSkippedCount();
            }
        }
        return result;
    }

    public ProjectAiTaskExecuteResult executeAllPendingSnapshots() {
        ProjectAiTaskExecuteResult total = new ProjectAiTaskExecuteResult();
        ProjectAiTaskExecuteResult batch;
        do {
            batch = executePendingSnapshots(MAX_LIMIT);
            total.setSelectedCount(total.getSelectedCount() + batch.getSelectedCount())
                    .setSuccessCount(total.getSuccessCount() + batch.getSuccessCount())
                    .setFailedCount(total.getFailedCount() + batch.getFailedCount())
                    .setSkippedCount(total.getSkippedCount() + batch.getSkippedCount());
            total.getFailureMessages().addAll(batch.getFailureMessages());
        } while (batch.getSelectedCount() > 0);
        return total;
    }

    public ProjectAiAnalysisTaskDO executeSnapshot(ProjectAiAnalysisTaskDO pendingTask) {
        if (pendingTask == null) {
            throw new IllegalArgumentException("AI snapshot task is required");
        }
        if (ProjectAiTaskStatusEnum.RUNNING.getStatus().equals(pendingTask.getStatus())
                || ProjectAiTaskStatusEnum.SUCCESS.getStatus().equals(pendingTask.getStatus())
                || ProjectAiTaskStatusEnum.PARTIAL.getStatus().equals(pendingTask.getStatus())) {
            return pendingTask;
        }
        ProjectAiAnalysisTaskDO runningTask = lockService.claimPending(pendingTask);
        if (runningTask == null) {
            return reloadTask(pendingTask);
        }
        if (!ProjectAiTaskStatusEnum.RUNNING.getStatus().equals(runningTask.getStatus())) {
            return runningTask;
        }
        SecurityContext previousContext = SecurityContextHolder.getContext();
        boolean scopeContextInstalled = installScopeUserContext(runningTask);
        try {
            ProjectAiSnapshotAnalysisRegistry.Analysis analysis = analysisOrchestrator.analyze(runningTask);
            if (analysis.getStatus() == ProjectAiSnapshotAnalysisRegistry.Status.FAILED) {
                String failureMessage = analysis.getFailures().isEmpty()
                        ? SNAPSHOT_EXECUTION_FAILED : String.join("; ", analysis.getFailures());
                if (!snapshotApplicationService.failSnapshot(runningTask, failureMessage)) {
                    return reloadTask(runningTask);
                }
            } else if (!snapshotApplicationService.completeSnapshot(runningTask,
                    toTaskStatus(analysis.getStatus()), analysis.getSummary(), analysis.getResultJson(),
                    analysis.getEvidenceJson())) {
                return reloadTask(runningTask);
            }
        } catch (Exception ex) {
            log.error("[executeSnapshot][AI snapshot execution failed, taskId={}, taskNo={}, errorCode={}]",
                    runningTask.getId(), runningTask.getTaskNo(), SNAPSHOT_EXECUTION_FAILED, ex);
            if (!snapshotApplicationService.failSnapshot(runningTask, SNAPSHOT_EXECUTION_FAILED)) {
                return reloadTask(runningTask);
            }
        } finally {
            if (scopeContextInstalled) {
                SecurityContextHolder.setContext(previousContext);
            }
        }
        return reloadTask(runningTask);
    }

    private ProjectAiTaskStatusEnum toTaskStatus(ProjectAiSnapshotAnalysisRegistry.Status status) {
        return status == ProjectAiSnapshotAnalysisRegistry.Status.SUCCESS
                ? ProjectAiTaskStatusEnum.SUCCESS : ProjectAiTaskStatusEnum.PARTIAL;
    }

    private ProjectAiAnalysisTaskDO reloadTask(ProjectAiAnalysisTaskDO task) {
        ProjectAiAnalysisTaskDO current = taskMapper.selectById(task.getId());
        if (current == null) {
            throw new IllegalStateException("AI snapshot task disappeared during execution");
        }
        return current;
    }

    private boolean installScopeUserContext(ProjectAiAnalysisTaskDO task) {
        Long scopeUserId = task.getScopeUserId();
        if (scopeUserId == null) {
            throw new IllegalStateException(SNAPSHOT_EXECUTION_FAILED);
        }
        LoginUser currentUser = SecurityFrameworkUtils.getLoginUser();
        if (currentUser != null && scopeUserId.equals(currentUser.getId())) {
            return false;
        }
        LoginUser scopeUser = new LoginUser();
        scopeUser.setId(scopeUserId);
        scopeUser.setUserType(UserTypeEnum.ADMIN.getValue());
        scopeUser.setTenantId(TenantContextHolder.getRequiredTenantId());
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(scopeUser, null, Collections.emptyList());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        return true;
    }

    private Integer normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        return Math.max(1, Math.min(limit, MAX_LIMIT));
    }

}
