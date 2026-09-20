package cn.iocoder.yudao.module.project.service.ai;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectAiSnapshotAnalysisRegistryTest {

    @Test
    void executesRegisteredSectionsAndMarksMissingSectionPartial() {
        ProjectAiSnapshotAnalysisRegistry registry = new ProjectAiSnapshotAnalysisRegistry(Arrays.asList(
                provider("project-summary"), provider("cost-risk"), provider("expense-anomaly"),
                provider("management-advice")));

        ProjectAiSnapshotAnalysisRegistry.Analysis result = registry.execute(
                new ProjectAiSnapshotAnalysisRegistry.Context(LocalDate.of(2026, 8, 25), "scope-1", "daily"));

        assertEquals(ProjectAiSnapshotAnalysisRegistry.Status.PARTIAL, result.getStatus());
        assertEquals(Arrays.asList("project-summary", "cost-risk", "expense-anomaly", "management-advice"),
                result.getReports().keySet().stream().collect(Collectors.toList()));
        assertEquals(Collections.singletonList("inventory-warning: ANALYZER_UNAVAILABLE"),
                result.getFailures());
        assertTrue(result.getSummary().contains("ANALYZER_UNAVAILABLE"));
    }

    @Test
    void providerFailureUsesFixedCodeWithoutPersistingCause() {
        ProjectAiSnapshotAnalysisRegistry registry = new ProjectAiSnapshotAnalysisRegistry(Collections.singletonList(
                new ProjectAiSnapshotAnalysisProvider() {
                    @Override
                    public String sectionKey() {
                        return "project-summary";
                    }

                    @Override
                    public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
                            ProjectAiSnapshotAnalysisRegistry.Context context,
                            Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
                        throw new IllegalStateException("secret-provider-value");
                    }
                }));

        ProjectAiSnapshotAnalysisRegistry.Analysis result = registry.execute(
                new ProjectAiSnapshotAnalysisRegistry.Context(LocalDate.of(2026, 8, 25), "scope-1", "daily"));

        assertEquals(ProjectAiSnapshotAnalysisRegistry.Status.FAILED, result.getStatus());
        assertEquals(Collections.singletonList("project-summary: ANALYZER_FAILED"), result.getFailures());
        assertFalse(result.getSummary().contains("secret-provider-value"));
        assertFalse(result.getResultJson().toString().contains("secret-provider-value"));
    }

    @Test
    void fixedSectionsStayOrderedAndMultiSectionProviderRunsOnce() {
        int[] multiSectionCalls = {0};
        ProjectAiSnapshotAnalysisProvider multiSectionProvider = new ProjectAiSnapshotAnalysisProvider() {
            @Override
            public String sectionKey() {
                return ProjectAiSnapshotAnalysisRegistry.COST_RISK;
            }

            @Override
            public java.util.List<String> sectionKeys() {
                return Arrays.asList(ProjectAiSnapshotAnalysisRegistry.COST_RISK,
                        ProjectAiSnapshotAnalysisRegistry.EXPENSE_ANOMALY);
            }

            @Override
            public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
                    ProjectAiSnapshotAnalysisRegistry.Context context,
                    Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
                multiSectionCalls[0]++;
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("section", "cost-and-expense");
                return new ProjectAiSnapshotAnalysisRegistry.SectionResult(result, Collections.emptyMap());
            }
        };
        ProjectAiSnapshotAnalysisRegistry registry = new ProjectAiSnapshotAnalysisRegistry(Arrays.asList(
                provider(ProjectAiSnapshotAnalysisRegistry.MANAGEMENT_ADVICE), multiSectionProvider,
                provider(ProjectAiSnapshotAnalysisRegistry.PROJECT_SUMMARY),
                provider(ProjectAiSnapshotAnalysisRegistry.INVENTORY_WARNING)));

        ProjectAiSnapshotAnalysisRegistry.Analysis result = registry.execute(
                new ProjectAiSnapshotAnalysisRegistry.Context(LocalDate.of(2026, 8, 25), "scope-1", "daily"));

        assertEquals(ProjectAiSnapshotAnalysisRegistry.Status.SUCCESS, result.getStatus());
        assertEquals(Arrays.asList(ProjectAiSnapshotAnalysisRegistry.PROJECT_SUMMARY,
                        ProjectAiSnapshotAnalysisRegistry.COST_RISK,
                        ProjectAiSnapshotAnalysisRegistry.EXPENSE_ANOMALY,
                        ProjectAiSnapshotAnalysisRegistry.INVENTORY_WARNING,
                        ProjectAiSnapshotAnalysisRegistry.MANAGEMENT_ADVICE),
                new ArrayList<>(result.getReports().keySet()));
        assertEquals(1, multiSectionCalls[0]);
    }

    @Test
    void oneAnalyzerFailureDoesNotPreventLaterSectionsFromRunning() {
        int[] laterSectionCalls = {0};
        ProjectAiSnapshotAnalysisProvider failingProvider = new ProjectAiSnapshotAnalysisProvider() {
            @Override
            public String sectionKey() {
                return ProjectAiSnapshotAnalysisRegistry.PROJECT_SUMMARY;
            }

            @Override
            public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
                    ProjectAiSnapshotAnalysisRegistry.Context context,
                    Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
                throw new IllegalStateException("provider failure");
            }
        };
        ProjectAiSnapshotAnalysisProvider laterProvider = new ProjectAiSnapshotAnalysisProvider() {
            @Override
            public String sectionKey() {
                return ProjectAiSnapshotAnalysisRegistry.INVENTORY_WARNING;
            }

            @Override
            public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
                    ProjectAiSnapshotAnalysisRegistry.Context context,
                    Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
                laterSectionCalls[0]++;
                return new ProjectAiSnapshotAnalysisRegistry.SectionResult(
                        Collections.singletonMap("section", "inventory"), Collections.emptyMap());
            }
        };
        ProjectAiSnapshotAnalysisRegistry registry = new ProjectAiSnapshotAnalysisRegistry(
                Arrays.asList(failingProvider, laterProvider));

        ProjectAiSnapshotAnalysisRegistry.Analysis result = registry.execute(
                new ProjectAiSnapshotAnalysisRegistry.Context(LocalDate.of(2026, 8, 25), "scope-1", "daily"));

        assertEquals(ProjectAiSnapshotAnalysisRegistry.Status.PARTIAL, result.getStatus());
        assertEquals(1, laterSectionCalls[0]);
        assertEquals(Collections.singletonMap("section", "inventory"),
                result.getReports().get(ProjectAiSnapshotAnalysisRegistry.INVENTORY_WARNING).getResultJson());
        assertTrue(result.getFailures().contains(
                ProjectAiSnapshotAnalysisRegistry.PROJECT_SUMMARY + ": "
                        + ProjectAiSnapshotAnalysisRegistry.ANALYZER_FAILED));
    }

    private ProjectAiSnapshotAnalysisProvider provider(String key) {
        return new ProjectAiSnapshotAnalysisProvider() {
            @Override
            public String sectionKey() {
                return key;
            }

            @Override
            public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
                    ProjectAiSnapshotAnalysisRegistry.Context context,
                    Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("section", key);
                return new ProjectAiSnapshotAnalysisRegistry.SectionResult(result, Collections.emptyMap());
            }
        };
    }

}
