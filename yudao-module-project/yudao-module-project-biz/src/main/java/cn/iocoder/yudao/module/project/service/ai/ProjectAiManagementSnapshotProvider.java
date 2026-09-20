package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.management.ProjectAiManagementSuggestionService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Bridges bounded deterministic snapshot facts to the existing management suggestion service. */
@Component
public class ProjectAiManagementSnapshotProvider implements ProjectAiSnapshotAnalysisProvider {

    private final ProjectAiManagementSuggestionService suggestionService;

    public ProjectAiManagementSnapshotProvider(ProjectAiManagementSuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    @Override
    public String sectionKey() {
        return ProjectAiSnapshotAnalysisRegistry.MANAGEMENT_ADVICE;
    }

    @Override
    public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
            ProjectAiSnapshotAnalysisRegistry.Context context,
            Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
        ProjectAiManagementSuggestionService.Result result = suggestionService.generate(
                new ProjectAiManagementSuggestionService.Request(ProjectBizTypeConstants.AI_ANALYSIS,
                        buildFacts(previous)));
        if (result == null) {
            throw new IllegalStateException("management suggestion result is unavailable");
        }
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("status", result.getStatus().name());
        report.put("modelName", result.getModelName());
        report.put("failureCode", result.getFailureCode());
        List<Map<String, Object>> suggestions = new ArrayList<>();
        if (result.getSuggestions() != null) {
            for (ProjectAiManagementSuggestionService.Suggestion suggestion : result.getSuggestions()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("actionCode", suggestion.getActionCode());
                item.put("priority", suggestion.getPriority());
                item.put("text", suggestion.getText());
                suggestions.add(item);
            }
        }
        report.put("suggestions", suggestions);
        return new ProjectAiSnapshotAnalysisRegistry.SectionResult(report, Collections.emptyMap());
    }

    private Map<String, Object> buildFacts(
            Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
        BigNumberCounts counts = new BigNumberCounts();
        List<Map<String, Object>> findings = new ArrayList<>();
        for (ProjectAiSnapshotAnalysisRegistry.SectionResult section : new LinkedHashSet<>(previous.values())) {
            collectReports(section.getResultJson().get("reports"), counts, findings);
            collectReport(section.getResultJson(), counts, findings);
        }
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("rowCount", counts.rowCount);
        metrics.put("numericMetricCount", counts.numericMetricCount);
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("metrics", metrics);
        facts.put("findings", findings);
        facts.put("appliedRules", Collections.emptyList());
        return facts;
    }

    @SuppressWarnings("unchecked")
    private void collectReports(Object value, BigNumberCounts counts, List<Map<String, Object>> findings) {
        if (!(value instanceof Map)) {
            return;
        }
        for (Object report : new LinkedHashSet<>(((Map<String, Object>) value).values())) {
            collectReport(report, counts, findings);
        }
    }

    @SuppressWarnings("unchecked")
    private void collectReport(Object value, BigNumberCounts counts, List<Map<String, Object>> findings) {
        if (!(value instanceof Map)) {
            return;
        }
        Map<String, Object> report = (Map<String, Object>) value;
        // Supply actual business facts, not just the number of metric fields.
        Object summary = report.get("summary");
        if (summary instanceof String && !((String) summary).trim().isEmpty()) {
            Map<String, Object> fact = new LinkedHashMap<>();
            fact.put("type", "snapshot_summary");
            fact.put("title", "本次分析事实");
            fact.put("description", summary);
            findings.add(fact);
        }
        Object metricsValue = report.get("metrics");
        if (metricsValue instanceof Map) {
            counts.rowCount += ((Map<?, ?>) metricsValue).size();
            for (Object metric : ((Map<?, ?>) metricsValue).values()) {
                if (metric instanceof Number) {
                    counts.numericMetricCount++;
                }
            }
        }
        Object findingsValue = report.get("findings");
        if (findingsValue instanceof List) {
            for (Object findingValue : (List<?>) findingsValue) {
                if (!(findingValue instanceof Map)) {
                    continue;
                }
                Map<String, Object> source = (Map<String, Object>) findingValue;
                Map<String, Object> finding = new LinkedHashMap<>();
                copyScalar(source, finding, "type");
                copyScalar(source, finding, "riskLevel");
                copyScalar(source, finding, "title");
                copyScalar(source, finding, "description");
                findings.add(finding);
            }
        }
    }

    private void copyScalar(Map<String, Object> source, Map<String, Object> target, String key) {
        Object value = source.get(key);
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            target.put(key, value);
        }
    }

    private static final class BigNumberCounts {
        private int rowCount;
        private int numericMetricCount;
    }
}
