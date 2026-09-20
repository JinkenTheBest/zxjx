package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.project.service.project.ProjectProfitCalculator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;

/**
 * Pure deterministic calculator for the project operating summary.
 */
@Component
public final class ProjectAiBusinessSummaryAnalyzer {

    public static final String SUMMARY_GENERATION_FAILED = "SUMMARY_GENERATION_FAILED";

    private static final int PROGRESS_SCALE = 4;

    public SummaryResult analyze(List<ProjectBaseDO> visibleProjects, List<ProjectWorkReportDO> workReports,
            LocalDate asOfDate, ProjectAiBusinessSummaryTextGenerator textGenerator) {
        Objects.requireNonNull(asOfDate, "asOfDate cannot be null");
        List<ProjectBaseDO> projects = visibleProjects == null ? Collections.emptyList() : visibleProjects;
        List<ProjectWorkReportDO> reports = workReports == null ? Collections.emptyList() : workReports;
        Map<Long, BigDecimal> workHoursByProject = sumNormalWorkHours(reports);

        long inProgressCount = 0;
        long completedCount = 0;
        long overdueCount = 0;
        long projectsWithoutPlanDate = 0;
        long lateCompletedCount = 0;
        long totalPlanVarianceDays = 0;
        BigDecimal totalProgress = BigDecimal.ZERO;
        BigDecimal totalContractAmount = BigDecimal.ZERO;
        BigDecimal totalReceivedAmount = BigDecimal.ZERO;
        BigDecimal totalCostAmount = BigDecimal.ZERO;
        BigDecimal totalProfitAmount = BigDecimal.ZERO;
        BigDecimal totalWorkHours = BigDecimal.ZERO;
        List<ProjectAiBusinessSummaryFacts.ProjectSource> sources = new ArrayList<>();

        for (ProjectBaseDO project : projects) {
            Objects.requireNonNull(project, "visibleProjects cannot contain null");
            boolean finished = ProjectMainStatusEnum.COMPLETED.getStatus().equals(project.getStatus());
            boolean canceled = ProjectMainStatusEnum.CANCELLED.getStatus().equals(project.getStatus())
                    || ProjectMainStatusEnum.VOIDED.getStatus().equals(project.getStatus());
            if (ProjectMainStatusEnum.PRODUCING.getStatus().equals(project.getStatus())) {
                inProgressCount++;
            }
            if (finished) {
                completedCount++;
            }
            if (isOverdue(project, asOfDate)) {
                overdueCount++;
            }

            BigDecimal progress = defaultDecimal(project.getProgressPercent());
            BigDecimal contractAmount = defaultDecimal(project.getContractAmount());
            BigDecimal receivedAmount = defaultDecimal(project.getReceivedAmount());
            BigDecimal costAmount = defaultDecimal(project.getTotalCostAmount());
            BigDecimal profitAmount = ProjectProfitCalculator.amount(receivedAmount, costAmount);
            BigDecimal workHours = project.getId() == null
                    ? BigDecimal.ZERO : workHoursByProject.getOrDefault(project.getId(), BigDecimal.ZERO);
            LocalDate referenceDate = finished ? project.getFinishDate() : asOfDate;
            Long planVarianceDays = calculatePlanVarianceDays(project, referenceDate, canceled);
            ProjectAiBusinessSummaryFacts.PlanVarianceStatus planVarianceStatus = planVarianceDays == null
                    ? ProjectAiBusinessSummaryFacts.PlanVarianceStatus.UNKNOWN
                    : ProjectAiBusinessSummaryFacts.PlanVarianceStatus.KNOWN;
            if (project.getPlanFinishDate() == null) {
                projectsWithoutPlanDate++;
            } else if (planVarianceDays != null) {
                totalPlanVarianceDays += planVarianceDays;
                if (finished && planVarianceDays > 0) {
                    lateCompletedCount++;
                }
            }

            totalProgress = totalProgress.add(progress);
            totalContractAmount = totalContractAmount.add(contractAmount);
            totalReceivedAmount = totalReceivedAmount.add(receivedAmount);
            totalCostAmount = totalCostAmount.add(costAmount);
            totalProfitAmount = totalProfitAmount.add(profitAmount);
            totalWorkHours = totalWorkHours.add(workHours);
            sources.add(new ProjectAiBusinessSummaryFacts.ProjectSource(project.getId(), project.getProjectCode(),
                    project.getProjectName(), project.getStatus(), progress, project.getPlanFinishDate(),
                    project.getFinishDate(), referenceDate, planVarianceStatus, planVarianceDays, contractAmount,
                    receivedAmount, costAmount,
                    profitAmount, workHours));
        }

        BigDecimal averageProgress = projects.isEmpty() ? BigDecimal.ZERO.setScale(PROGRESS_SCALE)
                : totalProgress.divide(BigDecimal.valueOf(projects.size()), PROGRESS_SCALE, RoundingMode.HALF_UP);
        ProjectAiBusinessSummaryFacts facts = new ProjectAiBusinessSummaryFacts(asOfDate, projects.size(),
                inProgressCount, completedCount, overdueCount, projectsWithoutPlanDate, lateCompletedCount,
                totalPlanVarianceDays, averageProgress, totalContractAmount, totalReceivedAmount, totalCostAmount,
                totalProfitAmount, totalWorkHours, sources);
        return summarize(facts, textGenerator);
    }

    private SummaryResult summarize(ProjectAiBusinessSummaryFacts facts,
            ProjectAiBusinessSummaryTextGenerator textGenerator) {
        String fallbackSummary = facts.toFallbackSummary();
        if (textGenerator == null) {
            return new SummaryResult(facts, fallbackSummary, "fact", null);
        }
        try {
            String generatedSummary = textGenerator.generate(facts);
            if (generatedSummary == null || generatedSummary.trim().isEmpty()) {
                throw new IllegalStateException("summary generator returned empty text");
            }
            return new SummaryResult(facts, generatedSummary.trim(), "qwen", null);
        } catch (RuntimeException ex) {
            return new SummaryResult(facts, fallbackSummary, "fact", SUMMARY_GENERATION_FAILED);
        }
    }

    private Map<Long, BigDecimal> sumNormalWorkHours(List<ProjectWorkReportDO> reports) {
        Map<Long, BigDecimal> workHoursByProject = new HashMap<>();
        for (ProjectWorkReportDO report : reports) {
            Objects.requireNonNull(report, "workReports cannot contain null");
            if (!ProjectWorkReportStatusEnum.NORMAL.getStatus().equals(report.getStatus())
                    || report.getProjectId() == null) {
                continue;
            }
            BigDecimal hours = defaultDecimal(report.getWorkHours());
            workHoursByProject.merge(report.getProjectId(), hours, BigDecimal::add);
        }
        return workHoursByProject;
    }

    private Long calculatePlanVarianceDays(ProjectBaseDO project, LocalDate referenceDate, boolean canceled) {
        if (project.getPlanFinishDate() == null) {
            return null;
        }
        if (!canceled) {
            if (referenceDate == null) {
                return null;
            }
            return Math.max(0L, ChronoUnit.DAYS.between(project.getPlanFinishDate(), referenceDate));
        }
        return 0L;
    }

    private boolean isOverdue(ProjectBaseDO project, LocalDate asOfDate) {
        return project.getPlanFinishDate() != null && project.getPlanFinishDate().isBefore(asOfDate)
                && !ProjectMainStatusEnum.COMPLETED.getStatus().equals(project.getStatus())
                && !ProjectMainStatusEnum.CANCELLED.getStatus().equals(project.getStatus())
                && !ProjectMainStatusEnum.VOIDED.getStatus().equals(project.getStatus());
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public static final class SummaryResult {

        private final ProjectAiBusinessSummaryFacts facts;
        private final String summary;
        private final String summaryStatus;
        private final String summaryFailureReason;

        private SummaryResult(ProjectAiBusinessSummaryFacts facts, String summary, String summaryStatus,
                String summaryFailureReason) {
            this.facts = facts;
            this.summary = summary;
            this.summaryStatus = summaryStatus;
            this.summaryFailureReason = summaryFailureReason;
        }

        public ProjectAiBusinessSummaryFacts getFacts() {
            return facts;
        }

        public String getSummary() {
            return summary;
        }

        public String getSummaryStatus() {
            return summaryStatus;
        }

        public String getSummaryFailureReason() {
            return summaryFailureReason;
        }
    }
}
