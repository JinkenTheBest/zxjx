package cn.iocoder.yudao.module.project.service.ai;

import java.util.Map;
import java.util.Collections;
import java.util.List;

/**
 * Scope-bound analysis provider used by the snapshot application orchestration.
 */
public interface ProjectAiSnapshotAnalysisProvider {

    String sectionKey();

    default List<String> sectionKeys() {
        return Collections.singletonList(sectionKey());
    }

    ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
            ProjectAiSnapshotAnalysisRegistry.Context context,
            Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous);

}
