package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Database-backed single-flight lease for AI dashboard snapshots.
 */
@Component
@RequiredArgsConstructor
public class ProjectAiSnapshotLockService {

    private final ProjectAiAnalysisTaskMapper taskMapper;

    public ProjectAiAnalysisTaskDO acquire(ProjectAiSnapshotApplicationService.SnapshotScope scope,
                                            LocalDate snapshotDate, String triggerType) {
        ProjectAiAnalysisTaskDO current = taskMapper.selectBySnapshotKey(
                scope.getScopeKey(), snapshotDate);
        if (current == null) {
            return createPendingTask(scope, snapshotDate, triggerType, 1L);
        }
        if (ProjectAiSnapshotApplicationService.DAILY_TRIGGER.equals(triggerType)
                || !isTerminalRefresh(current.getStatus())) {
            return current;
        }
        Long currentVersion = current.getSnapshotVersion() == null ? 1L : current.getSnapshotVersion();
        return createPendingTask(scope, snapshotDate, triggerType, currentVersion + 1L);
    }

    public ProjectAiAnalysisTaskDO claimPending(ProjectAiAnalysisTaskDO task) {
        String status = task.getStatus();
        if (ProjectAiTaskStatusEnum.SUCCESS.getStatus().equals(status)
                || ProjectAiTaskStatusEnum.PARTIAL.getStatus().equals(status)
                || ProjectAiTaskStatusEnum.RUNNING.getStatus().equals(status)) {
            return task;
        }
        if (!ProjectAiTaskStatusEnum.PENDING.getStatus().equals(status)
                && !ProjectAiTaskStatusEnum.FAILED.getStatus().equals(status)) {
            throw new IllegalStateException("AI snapshot task cannot be claimed from status: " + status);
        }
        String token = UUID.randomUUID().toString();
        if (taskMapper.updateSnapshotToRunning(task.getId(), status, token) == 0) {
            return null;
        }
        task.setStatus(ProjectAiTaskStatusEnum.RUNNING.getStatus());
        task.setExecutionToken(token);
        return task;
    }

    public boolean transitionToTerminal(ProjectAiAnalysisTaskDO task,
                                        ProjectAiTaskStatusEnum status, String errorMessage) {
        return taskMapper.updateSnapshotStatus(task.getId(), task.getExecutionToken(),
                ProjectAiTaskStatusEnum.RUNNING.getStatus(), status.getStatus(), errorMessage) > 0;
    }

    private ProjectAiAnalysisTaskDO createPendingTask(ProjectAiSnapshotApplicationService.SnapshotScope scope,
                                                       LocalDate snapshotDate, String triggerType,
                                                       Long snapshotVersion) {
        ProjectAiAnalysisTaskDO task = ProjectAiAnalysisTaskDO.builder()
                .taskNo(buildTaskNo(scope, snapshotDate, snapshotVersion))
                .bizType(ProjectBizTypeConstants.AI_ANALYSIS)
                .bizId(0L)
                .triggerType(triggerType)
                .scopeKey(scope.getScopeKey())
                .scopeUserId(scope.getUserId())
                .snapshotDate(snapshotDate)
                .snapshotVersion(snapshotVersion)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build();
        try {
            taskMapper.insert(task);
            return task;
        } catch (DuplicateKeyException ex) {
            ProjectAiAnalysisTaskDO existing = taskMapper.selectBySnapshotKey(
                    scope.getScopeKey(), snapshotDate);
            if (existing == null) {
                throw new IllegalStateException("AI snapshot lock conflict could not be resolved", ex);
            }
            return existing;
        }
    }

    private boolean isTerminalRefresh(String status) {
        return ProjectAiTaskStatusEnum.SUCCESS.getStatus().equals(status)
                || ProjectAiTaskStatusEnum.PARTIAL.getStatus().equals(status);
    }

    private String buildTaskNo(ProjectAiSnapshotApplicationService.SnapshotScope scope,
                               LocalDate snapshotDate, Long snapshotVersion) {
        return "AI-SNAPSHOT-" + snapshotDate + "-" + shortSha256(scope.getScopeKey())
                + "-v" + snapshotVersion;
    }

    private String shortSha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(20);
            for (int i = 0; i < 10; i++) {
                result.append(String.format("%02x", digest[i] & 0xff));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable for AI snapshot task", ex);
        }
    }

}
