package cn.iocoder.yudao.module.project.service.ai;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Deterministic registry for the fixed AI dashboard sections.
 *
 * <p>The registry deliberately does not discover data or write business objects. Providers receive
 * the already-installed scope context and are responsible for querying only scope-visible inputs.</p>
 */
@Component
@Slf4j
public class ProjectAiSnapshotAnalysisRegistry {

    public static final String PROJECT_SUMMARY = "project-summary";
    public static final String COST_RISK = "cost-risk";
    public static final String INVENTORY_WARNING = "inventory-warning";
    public static final String EXPENSE_ANOMALY = "expense-anomaly";
    public static final String MANAGEMENT_ADVICE = "management-advice";
    public static final String ANALYZER_UNAVAILABLE = "ANALYZER_UNAVAILABLE";
    public static final String ANALYZER_FAILED = "ANALYZER_FAILED";
    public static final List<String> SECTION_KEYS = Collections.unmodifiableList(Arrays.asList(
            PROJECT_SUMMARY, COST_RISK, INVENTORY_WARNING, EXPENSE_ANOMALY, MANAGEMENT_ADVICE));

    private final Map<String, ProjectAiSnapshotAnalysisProvider> providers;

    public ProjectAiSnapshotAnalysisRegistry(List<ProjectAiSnapshotAnalysisProvider> providers) {
        Map<String, ProjectAiSnapshotAnalysisProvider> registered = new LinkedHashMap<>();
        if (providers != null) {
            for (ProjectAiSnapshotAnalysisProvider provider : providers) {
                if (provider == null || provider.sectionKeys() == null || provider.sectionKeys().isEmpty()) {
                    continue;
                }
                for (String sectionKey : provider.sectionKeys()) {
                    if (sectionKey == null || !SECTION_KEYS.contains(sectionKey)) {
                        continue;
                    }
                    if (registered.put(sectionKey, provider) != null) {
                        throw new IllegalArgumentException("Duplicate AI snapshot provider: " + sectionKey);
                    }
                }
            }
        }
        this.providers = Collections.unmodifiableMap(registered);
    }

    public Analysis execute(Context context) {
        if (context == null || context.getSnapshotDate() == null
                || context.getScopeKey() == null || context.getTriggerType() == null) {
            throw new IllegalArgumentException("AI snapshot analysis context is required");
        }
        Map<String, SectionResult> sections = new LinkedHashMap<>();
        Map<ProjectAiSnapshotAnalysisProvider, SectionResult> executed = new java.util.IdentityHashMap<>();
        List<String> failures = new ArrayList<>();
        for (String sectionKey : SECTION_KEYS) {
            ProjectAiSnapshotAnalysisProvider provider = providers.get(sectionKey);
            if (provider == null) {
                failures.add(sectionKey + ": " + ANALYZER_UNAVAILABLE);
                continue;
            }
            try {
                SectionResult result = executed.get(provider);
                if (result == null && !executed.containsKey(provider)) {
                    result = provider.analyze(context, Collections.unmodifiableMap(sections));
                    executed.put(provider, result);
                }
                if (result == null || result.getResultJson() == null || result.getEvidenceJson() == null) {
                    failures.add(sectionKey + ": " + ANALYZER_FAILED);
                    continue;
                }
                sections.put(sectionKey, result);
            } catch (RuntimeException ex) {
                log.error("[execute][AI snapshot analyzer failed, sectionKey={}, provider={}]",
                        sectionKey, provider.getClass().getSimpleName(), ex);
                failures.add(sectionKey + ": " + ANALYZER_FAILED);
            }
        }
        Status status = sections.isEmpty() ? Status.FAILED
                : (failures.isEmpty() ? Status.SUCCESS : Status.PARTIAL);
        Map<String, Object> resultJson = new LinkedHashMap<>();
        Map<String, Object> evidenceJson = new LinkedHashMap<>();
        Map<String, Object> reports = new LinkedHashMap<>();
        Map<String, Object> evidence = new LinkedHashMap<>();
        for (Map.Entry<String, SectionResult> entry : sections.entrySet()) {
            appendReports(reports, entry.getKey(), entry.getValue().getResultJson());
            appendReports(evidence, entry.getKey(), entry.getValue().getEvidenceJson());
        }
        resultJson.put("snapshotDate", context.getSnapshotDate());
        resultJson.put("scopeKey", context.getScopeKey());
        resultJson.put("reports", reports);
        resultJson.put("failedSections", failures);
        resultJson.put("failedReports", failures);
        evidenceJson.put("snapshotDate", context.getSnapshotDate());
        evidenceJson.put("scopeKey", context.getScopeKey());
        evidenceJson.put("reports", evidence);
        evidenceJson.put("failedSections", failures);
        evidenceJson.put("failedReports", failures);
        String summary = "AI snapshot sections success=" + sections.size()
                + ", failed=" + failures.size()
                + (failures.isEmpty() ? "" : ", failures=" + failures);
        return new Analysis(status, summary, resultJson, evidenceJson, failures, sections);
    }

    @SuppressWarnings("unchecked")
    private void appendReports(Map<String, Object> target, String sectionKey, Map<String, Object> value) {
        Object nested = value.get("reports");
        if (nested instanceof Map) {
            target.putAll((Map<String, Object>) nested);
        } else {
            target.put(sectionKey, value);
        }
    }

    public enum Status {
        SUCCESS,
        PARTIAL,
        FAILED
    }

    public static final class Context {

        private final LocalDate snapshotDate;
        private final String scopeKey;
        private final String triggerType;

        public Context(LocalDate snapshotDate, String scopeKey, String triggerType) {
            this.snapshotDate = snapshotDate;
            this.scopeKey = scopeKey;
            this.triggerType = triggerType;
        }

        public LocalDate getSnapshotDate() {
            return snapshotDate;
        }

        public String getScopeKey() {
            return scopeKey;
        }

        public String getTriggerType() {
            return triggerType;
        }
    }

    public static final class SectionResult {

        private final Map<String, Object> resultJson;
        private final Map<String, Object> evidenceJson;

        public SectionResult(Map<String, Object> resultJson, Map<String, Object> evidenceJson) {
            this.resultJson = resultJson;
            this.evidenceJson = evidenceJson;
        }

        public Map<String, Object> getResultJson() {
            return resultJson;
        }

        public Map<String, Object> getEvidenceJson() {
            return evidenceJson;
        }
    }

    public static final class Analysis {

        private final Status status;
        private final String summary;
        private final Map<String, Object> resultJson;
        private final Map<String, Object> evidenceJson;
        private final List<String> failures;
        private final Map<String, SectionResult> reports;

        Analysis(Status status, String summary, Map<String, Object> resultJson,
                Map<String, Object> evidenceJson, List<String> failures,
                Map<String, SectionResult> reports) {
            this.status = status;
            this.summary = summary;
            this.resultJson = resultJson;
            this.evidenceJson = evidenceJson;
            this.failures = Collections.unmodifiableList(new ArrayList<>(failures));
            this.reports = Collections.unmodifiableMap(new LinkedHashMap<>(reports));
        }

        public Status getStatus() {
            return status;
        }

        public String getSummary() {
            return summary;
        }

        public Map<String, Object> getResultJson() {
            return resultJson;
        }

        public Map<String, Object> getEvidenceJson() {
            return evidenceJson;
        }

        public List<String> getFailures() {
            return failures;
        }

        public Map<String, SectionResult> getReports() {
            return reports;
        }
    }
}
