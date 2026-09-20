package cn.iocoder.yudao.module.project.job.ai;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotApplicationService;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiTaskExecuteResult;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiTaskExecutorService;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotExecutorService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDate;

@Component
@Slf4j
public class ProjectAiAnalysisJob implements JobHandler {

    private static final int DEFAULT_LIMIT = 20;

    @Resource
    private ProjectAiTaskExecutorService projectAiTaskExecutorService;
    @Resource
    private ProjectAiSnapshotApplicationService projectAiSnapshotApplicationService;
    @Resource
    private ProjectAiSnapshotExecutorService projectAiSnapshotExecutorService;

    @Override
    @TenantJob
    public String execute(String param) {
        if ("snapshot".equalsIgnoreCase(StrUtil.trim(param))) {
            try {
                int count = projectAiSnapshotApplicationService.enqueueDailySnapshots(LocalDate.now());
                ProjectAiTaskExecuteResult result = projectAiSnapshotExecutorService.executeAllPendingSnapshots();
                return String.format("AI daily snapshots enqueued=%s, selected=%s, success=%s, failed=%s, skipped=%s",
                        count, result.getSelectedCount(), result.getSuccessCount(), result.getFailedCount(),
                        result.getSkippedCount());
            } catch (RuntimeException ex) {
                log.error("[execute][AI daily snapshot failed, errorCode={}]",
                        ProjectAiSnapshotApplicationService.SNAPSHOT_EXECUTION_FAILED, ex);
                throw new IllegalStateException(ProjectAiSnapshotApplicationService.SNAPSHOT_EXECUTION_FAILED);
            }
        }
        ProjectAiTaskExecuteResult result = projectAiTaskExecutorService.executePendingTasks(parseLimit(param));
        String summary = String.format("AI pending tasks selected=%s, success=%s, failed=%s, skipped=%s",
                result.getSelectedCount(), result.getSuccessCount(), result.getFailedCount(), result.getSkippedCount());
        log.info("[execute][{}]", summary);
        if (result.getFailedCount() > 0) {
            log.warn("[execute][AI pending task failures: {}]", result.getFailureMessages());
        }
        return summary;
    }

    private Integer parseLimit(String param) {
        if (StrUtil.isBlank(param)) {
            return DEFAULT_LIMIT;
        }
        return Integer.parseInt(param);
    }

}
