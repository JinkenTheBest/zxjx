package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Application boundary between snapshot lifecycle and the fixed-section analysis registry.
 */
@Service
@RequiredArgsConstructor
public class ProjectAiSnapshotAnalysisOrchestrator {

    private final ProjectAiSnapshotAnalysisRegistry registry;

    public ProjectAiSnapshotAnalysisRegistry.Analysis analyze(ProjectAiAnalysisTaskDO task) {
        if (task == null || task.getSnapshotDate() == null || task.getScopeKey() == null
                || task.getTriggerType() == null) {
            throw new IllegalArgumentException("AI snapshot task scope is required");
        }
        return registry.execute(new ProjectAiSnapshotAnalysisRegistry.Context(
                task.getSnapshotDate(), task.getScopeKey(), task.getTriggerType()));
    }
}
