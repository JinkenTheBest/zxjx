package cn.iocoder.yudao.module.project.service.ai;

import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic, source-cited facts used by the project operating summary.
 */
@Getter
public final class ProjectAiBusinessSummaryFacts {

    private final LocalDate asOfDate;
    private final Long visibleProjectCount;
    private final Long inProgressProjectCount;
    private final Long completedProjectCount;
    private final Long overdueProjectCount;
    private final Long projectsWithoutPlanDate;
    private final Long lateCompletedProjectCount;
    private final Long totalPlanVarianceDays;
    private final BigDecimal averageProgressPercent;
    private final BigDecimal totalContractAmount;
    private final BigDecimal totalReceivedAmount;
    private final BigDecimal totalCostAmount;
    private final BigDecimal totalProfitAmount;
    private final BigDecimal totalWorkHours;
    private final List<ProjectSource> sources;

    ProjectAiBusinessSummaryFacts(LocalDate asOfDate, long visibleProjectCount, long inProgressProjectCount,
            long completedProjectCount, long overdueProjectCount, long projectsWithoutPlanDate,
            long lateCompletedProjectCount, long totalPlanVarianceDays, BigDecimal averageProgressPercent,
            BigDecimal totalContractAmount, BigDecimal totalReceivedAmount, BigDecimal totalCostAmount,
            BigDecimal totalProfitAmount, BigDecimal totalWorkHours, List<ProjectSource> sources) {
        this.asOfDate = asOfDate;
        this.visibleProjectCount = visibleProjectCount;
        this.inProgressProjectCount = inProgressProjectCount;
        this.completedProjectCount = completedProjectCount;
        this.overdueProjectCount = overdueProjectCount;
        this.projectsWithoutPlanDate = projectsWithoutPlanDate;
        this.lateCompletedProjectCount = lateCompletedProjectCount;
        this.totalPlanVarianceDays = totalPlanVarianceDays;
        this.averageProgressPercent = averageProgressPercent;
        this.totalContractAmount = totalContractAmount;
        this.totalReceivedAmount = totalReceivedAmount;
        this.totalCostAmount = totalCostAmount;
        this.totalProfitAmount = totalProfitAmount;
        this.totalWorkHours = totalWorkHours;
        this.sources = Collections.unmodifiableList(new ArrayList<>(sources));
    }

    String toFallbackSummary() {
        return "当前权限范围内共 " + visibleProjectCount + " 个项目，平均进度 "
                + averageProgressPercent.stripTrailingZeros().toPlainString() + "%；逾期 "
                + overdueProjectCount + " 个，已完成 " + completedProjectCount + " 个。计划偏差累计 "
                + totalPlanVarianceDays + " 天，项目金额合计 " + totalContractAmount.toPlainString()
                + " 元，累计工时 " + totalWorkHours.stripTrailingZeros().toPlainString() + " 小时。";
    }

    @Getter
    public static final class ProjectSource {

        private final Long projectId;
        private final String projectCode;
        private final String projectName;
        private final String status;
        private final BigDecimal progressPercent;
        private final LocalDate planFinishDate;
        private final LocalDate finishDate;
        private final LocalDate referenceDate;
        private final PlanVarianceStatus planVarianceStatus;
        private final Long planVarianceDays;
        private final BigDecimal contractAmount;
        private final BigDecimal receivedAmount;
        private final BigDecimal totalCostAmount;
        private final BigDecimal profitAmount;
        private final BigDecimal workHours;

        ProjectSource(Long projectId, String projectCode, String projectName, String status,
                BigDecimal progressPercent, LocalDate planFinishDate, LocalDate finishDate,
                LocalDate referenceDate, PlanVarianceStatus planVarianceStatus, Long planVarianceDays,
                BigDecimal contractAmount, BigDecimal receivedAmount,
                BigDecimal totalCostAmount, BigDecimal profitAmount, BigDecimal workHours) {
            this.projectId = projectId;
            this.projectCode = projectCode;
            this.projectName = projectName;
            this.status = status;
            this.progressPercent = progressPercent;
            this.planFinishDate = planFinishDate;
            this.finishDate = finishDate;
            this.referenceDate = referenceDate;
            this.planVarianceStatus = planVarianceStatus;
            this.planVarianceDays = planVarianceDays;
            this.contractAmount = contractAmount;
            this.receivedAmount = receivedAmount;
            this.totalCostAmount = totalCostAmount;
            this.profitAmount = profitAmount;
            this.workHours = workHours;
        }
    }

    public enum PlanVarianceStatus {
        KNOWN,
        UNKNOWN
    }
}
