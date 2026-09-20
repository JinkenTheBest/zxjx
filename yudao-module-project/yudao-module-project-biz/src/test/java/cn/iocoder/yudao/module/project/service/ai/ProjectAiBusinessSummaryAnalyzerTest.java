package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectAiBusinessSummaryAnalyzerTest {

    @Test
    void analyze_calculatesExactFactsAndCitesVisibleProjectSources() {
        LocalDate asOfDate = LocalDate.of(2026, 8, 24);
        ProjectBaseDO overdue = project(9007199254740993L, "P-OVERDUE", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                "40.00", asOfDate.minusDays(3), null, "1000.1234", "200.1000", "300.0001", "600.0233");
        ProjectBaseDO completedLate = project(42L, "P-DONE", ProjectProcessStatusEnum.FINISHED.getStatus(),
                "100.00", asOfDate.minusDays(3), asOfDate.minusDays(1), "2000.0000", "1000.0000", "500.0000", "500.0000");
        ProjectBaseDO canceled = project(43L, "P-CANCELED", ProjectProcessStatusEnum.CANCELED.getStatus(),
                "80.00", asOfDate.minusDays(2), null, "300.0000", "0.0000", "0.0000", "300.0000");
        ProjectBaseDO withoutPlan = project(44L, "P-NO-PLAN", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                null, null, null, null, null, null, null);
        ProjectBaseDO completedEarly = project(45L, "P-EARLY", ProjectProcessStatusEnum.FINISHED.getStatus(),
                "100.00", asOfDate, asOfDate.minusDays(1), "0.0000", "0.0000", "0.0000", "0.0000");
        List<ProjectWorkReportDO> reports = Arrays.asList(
                report(overdue.getId(), "1.2500", ProjectWorkReportStatusEnum.NORMAL.getStatus()),
                report(completedLate.getId(), "2.7500", ProjectWorkReportStatusEnum.NORMAL.getStatus()),
                report(overdue.getId(), "100.0000", ProjectWorkReportStatusEnum.REVOKED.getStatus()));

        ProjectAiBusinessSummaryAnalyzer.SummaryResult result = new ProjectAiBusinessSummaryAnalyzer()
                .analyze(Arrays.asList(overdue, completedLate, canceled, withoutPlan, completedEarly), reports,
                        asOfDate, null);
        ProjectAiBusinessSummaryFacts facts = result.getFacts();

        assertEquals(5L, facts.getVisibleProjectCount());
        assertEquals(2L, facts.getInProgressProjectCount());
        assertEquals(2L, facts.getCompletedProjectCount());
        assertEquals(1L, facts.getOverdueProjectCount());
        assertEquals(1L, facts.getProjectsWithoutPlanDate());
        assertEquals(1L, facts.getLateCompletedProjectCount());
        assertEquals(5L, facts.getTotalPlanVarianceDays());
        assertEquals(new BigDecimal("64.0000"), facts.getAverageProgressPercent());
        assertEquals(new BigDecimal("3300.1234"), facts.getTotalContractAmount());
        assertEquals(new BigDecimal("1200.1000"), facts.getTotalReceivedAmount());
        assertEquals(new BigDecimal("800.0001"), facts.getTotalCostAmount());
        assertEquals(new BigDecimal("1400.0233"), facts.getTotalProfitAmount());
        assertEquals(new BigDecimal("4.0000"), facts.getTotalWorkHours());
        assertEquals(5, facts.getSources().size());
        assertEquals(9007199254740993L, facts.getSources().get(0).getProjectId());
        assertEquals(new BigDecimal("1.2500"), facts.getSources().get(0).getWorkHours());
        assertEquals(asOfDate, facts.getSources().get(0).getReferenceDate());
        assertEquals(asOfDate.minusDays(1), facts.getSources().get(1).getReferenceDate());
        assertEquals(0L, facts.getSources().get(4).getPlanVarianceDays());
        assertEquals(ProjectAiBusinessSummaryFacts.PlanVarianceStatus.UNKNOWN,
                facts.getSources().get(3).getPlanVarianceStatus());
        assertEquals("fact", result.getSummaryStatus());
        assertTrue(result.getSummary().contains("5 visible projects"));
    }

    @Test
    void analyze_usesStructuredFactsForOptionalSummaryAndFallsBackLoudlyOnFailure() {
        ProjectBaseDO project = project(1L, "P-1", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                "25.00", LocalDate.of(2026, 8, 30), null, "1.00", "0.00", "0.00", "1.00");
        AtomicReference<ProjectAiBusinessSummaryFacts> receivedFacts = new AtomicReference<>();

        ProjectAiBusinessSummaryAnalyzer.SummaryResult generated = new ProjectAiBusinessSummaryAnalyzer().analyze(
                Collections.singletonList(project), Collections.emptyList(), LocalDate.of(2026, 8, 24),
                facts -> {
                    receivedFacts.set(facts);
                    return "Qwen summary";
                });
        assertSame(generated.getFacts(), receivedFacts.get());
        assertEquals("Qwen summary", generated.getSummary());
        assertEquals("qwen", generated.getSummaryStatus());
        assertEquals(1L, receivedFacts.get().getVisibleProjectCount());

        ProjectAiBusinessSummaryAnalyzer.SummaryResult fallback = new ProjectAiBusinessSummaryAnalyzer().analyze(
                Collections.singletonList(project), Collections.emptyList(), LocalDate.of(2026, 8, 24),
                facts -> { throw new IllegalStateException("qwen unavailable"); });
        assertEquals("fact", fallback.getSummaryStatus());
        assertTrue(fallback.getSummary().contains("1 visible projects"));
        assertEquals(ProjectAiBusinessSummaryAnalyzer.SUMMARY_GENERATION_FAILED,
                fallback.getSummaryFailureReason());
    }

    @Test
    void analyze_hidesRawGeneratorFailureAndKeepsFactSummary() {
        String rawFailure = "provider=qwen.internal response=upstream detail trace=raw-123";
        ProjectBaseDO project = project(2L, "P-2", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                "25.00", LocalDate.of(2026, 8, 30), null, "1.00", "0.00", "0.00", "1.00");

        ProjectAiBusinessSummaryAnalyzer.SummaryResult fallback = new ProjectAiBusinessSummaryAnalyzer().analyze(
                Collections.singletonList(project), Collections.emptyList(), LocalDate.of(2026, 8, 24),
                facts -> { throw new IllegalStateException(rawFailure); });

        assertEquals(ProjectAiBusinessSummaryAnalyzer.SUMMARY_GENERATION_FAILED,
                fallback.getSummaryFailureReason());
        assertTrue(fallback.getSummary().contains("1 visible projects"));
        assertFalse(fallback.getSummary().contains(rawFailure));
        assertFalse(fallback.getSummaryFailureReason().contains(rawFailure));
        assertEquals("fact", fallback.getSummaryStatus());
    }

    @Test
    void analyze_usesBusinessDateWhenFinishedDateIsMissingAndClampsEarlyCompletion() {
        LocalDate asOfDate = LocalDate.of(2026, 8, 24);
        ProjectBaseDO finishedWithoutActualDate = project(46L, "P-MISSING-FINISH", ProjectProcessStatusEnum.FINISHED.getStatus(),
                "100.00", asOfDate.minusDays(3), null, null, null, null, null);
        ProjectBaseDO finishedEarly = project(47L, "P-EARLY", ProjectProcessStatusEnum.FINISHED.getStatus(),
                "100.00", asOfDate.plusDays(3), asOfDate.minusDays(1), null, null, null, null);

        ProjectAiBusinessSummaryFacts facts = new ProjectAiBusinessSummaryAnalyzer().analyze(
                Arrays.asList(finishedWithoutActualDate, finishedEarly), Collections.emptyList(), asOfDate, null)
                .getFacts();

        assertEquals(asOfDate, facts.getSources().get(0).getReferenceDate());
        assertEquals(3L, facts.getSources().get(0).getPlanVarianceDays());
        assertEquals(0L, facts.getSources().get(1).getPlanVarianceDays());
        assertEquals(3L, facts.getTotalPlanVarianceDays());
    }

    @Test
    void analyze_emptyInputReturnsZeroFactsWithoutInventingSources() {
        ProjectAiBusinessSummaryFacts facts = new ProjectAiBusinessSummaryAnalyzer()
                .analyze(null, null, LocalDate.of(2026, 8, 24), null).getFacts();

        assertEquals(0L, facts.getVisibleProjectCount());
        assertEquals(new BigDecimal("0.0000"), facts.getAverageProgressPercent());
        assertEquals(new BigDecimal("0"), facts.getTotalContractAmount());
        assertEquals(Collections.emptyList(), facts.getSources());
    }

    @Test
    void analyze_requiresAnExplicitAsOfDate() {
        assertThrows(NullPointerException.class, () -> new ProjectAiBusinessSummaryAnalyzer()
                .analyze(Collections.emptyList(), Collections.emptyList(), null, null));
    }

    private static ProjectBaseDO project(Long id, String code, String status, String progress,
            LocalDate planFinishDate, LocalDate finishDate, String contract, String received,
            String cost, String profit) {
        return ProjectBaseDO.builder().id(id).projectCode(code).projectName(code).status(status)
                .progressPercent(progress == null ? null : new BigDecimal(progress))
                .planFinishDate(planFinishDate).finishDate(finishDate)
                .contractAmount(contract == null ? null : new BigDecimal(contract))
                .receivedAmount(received == null ? null : new BigDecimal(received))
                .totalCostAmount(cost == null ? null : new BigDecimal(cost))
                .profitAmount(profit == null ? null : new BigDecimal(profit)).build();
    }

    private static ProjectWorkReportDO report(Long projectId, String hours, String status) {
        return ProjectWorkReportDO.builder().id(projectId).projectId(projectId)
                .workHours(new BigDecimal(hours)).status(status).build();
    }

}
