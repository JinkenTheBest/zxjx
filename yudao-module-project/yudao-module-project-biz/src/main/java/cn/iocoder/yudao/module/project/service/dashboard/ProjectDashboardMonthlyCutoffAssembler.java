package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

final class ProjectDashboardMonthlyCutoffAssembler {

    private static final int PERIOD_START_DAY_OF_MONTH = 26;
    private static final String RECONSTRUCTION_MODE = "current_state_approximation";

    LocalDate resolveDefaultAsOfDate(LocalDate today) {
        Objects.requireNonNull(today, "today must not be null");
        return today;
    }

    ProjectDashboardMonthlyCutoffRespVO buildMonthlyCutoff(List<ProjectBaseDO> projects, LocalDate asOfDate) {
        Objects.requireNonNull(asOfDate, "asOfDate must not be null");
        LocalDate periodStart = asOfDate.minusMonths(1).withDayOfMonth(PERIOD_START_DAY_OF_MONTH);
        List<ProjectBaseDO> safeProjects = projects == null ? Collections.emptyList() : projects;

        long orderProjectCount = safeProjects.stream()
                .filter(Objects::nonNull)
                .filter(project -> isInPeriod(resolveOrderDate(project), periodStart, asOfDate))
                .count();
        BigDecimal orderAmount = safeProjects.stream()
                .filter(Objects::nonNull)
                .filter(project -> isInPeriod(resolveOrderDate(project), periodStart, asOfDate))
                .map(ProjectBaseDO::getEffectiveContractAmount)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new ProjectDashboardMonthlyCutoffRespVO()
                .setAsOfDate(asOfDate)
                .setPeriodStart(periodStart)
                .setPeriodEnd(asOfDate)
                .setReconstructionMode(RECONSTRUCTION_MODE)
                .setOrderProjectCount(orderProjectCount)
                .setOrderAmount(orderAmount);
    }

    private LocalDate resolveOrderDate(ProjectBaseDO project) {
        if (project.getOrderDate() != null) {
            return project.getOrderDate();
        }
        return project.getCreateTime() == null ? null : project.getCreateTime().toLocalDate();
    }

    private boolean isInPeriod(LocalDate date, LocalDate periodStart, LocalDate periodEnd) {
        return date != null && !date.isBefore(periodStart) && !date.isAfter(periodEnd);
    }

}
