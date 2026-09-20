package cn.iocoder.yudao.module.project.service.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/** Bridges the existing scope-filtered business summary into snapshot report JSON. */
@Component
public class ProjectAiBusinessSummarySnapshotProvider implements ProjectAiSnapshotAnalysisProvider {

    private final ProjectAiBusinessSummaryService summaryService;

    public ProjectAiBusinessSummarySnapshotProvider(ProjectAiBusinessSummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @Override
    public String sectionKey() {
        return ProjectAiSnapshotAnalysisRegistry.PROJECT_SUMMARY;
    }

    @Override
    public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
            ProjectAiSnapshotAnalysisRegistry.Context context,
            Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
        ProjectAiBusinessSummaryAnalyzer.SummaryResult result = summaryService.analyze(context.getSnapshotDate());
        if (result == null || result.getFacts() == null) {
            throw new IllegalStateException("summary facts are unavailable");
        }
        ProjectAiBusinessSummaryFacts facts = result.getFacts();
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("visibleProjectCount", facts.getVisibleProjectCount());
        metrics.put("inProgressProjectCount", facts.getInProgressProjectCount());
        metrics.put("completedProjectCount", facts.getCompletedProjectCount());
        metrics.put("overdueProjectCount", facts.getOverdueProjectCount());
        metrics.put("averageProgressPercent", facts.getAverageProgressPercent());
        metrics.put("totalContractAmount", facts.getTotalContractAmount());
        metrics.put("totalReceivedAmount", facts.getTotalReceivedAmount());
        metrics.put("totalCostAmount", facts.getTotalCostAmount());
        metrics.put("totalProfitAmount", facts.getTotalProfitAmount());
        metrics.put("totalWorkHours", facts.getTotalWorkHours());

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("summary", result.getSummary());
        report.put("metrics", metrics);
        report.put("findings", Collections.emptyList());
        report.put("appliedRules", Collections.emptyList());
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("rows", sourceRows(facts));

        Map<String, Object> reports = new LinkedHashMap<>();
        reports.put("project_progress", report);
        Map<String, Object> evidenceReports = new LinkedHashMap<>();
        evidenceReports.put("project_progress", evidence);
        return new ProjectAiSnapshotAnalysisRegistry.SectionResult(
                Collections.singletonMap("reports", reports),
                Collections.singletonMap("reports", evidenceReports));
    }

    private List<Map<String, Object>> sourceRows(ProjectAiBusinessSummaryFacts facts) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ProjectAiBusinessSummaryFacts.ProjectSource source : facts.getSources()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("projectId", source.getProjectId());
            row.put("projectCode", source.getProjectCode());
            row.put("projectName", source.getProjectName());
            row.put("status", source.getStatus());
            row.put("progressPercent", source.getProgressPercent());
            row.put("workHours", source.getWorkHours());
            rows.add(row);
        }
        return rows;
    }
}
