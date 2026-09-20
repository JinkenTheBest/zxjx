package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;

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

    ProjectDashboardMonthlyCutoffRespVO buildMonthlyCutoff(List<ProjectBaseDO> projects,
                                                            List<ProjectReceiptRecordDO> receipts,
                                                            LocalDate asOfDate) {
        Objects.requireNonNull(asOfDate, "asOfDate must not be null");
        LocalDate periodStart = asOfDate.minusMonths(1).withDayOfMonth(PERIOD_START_DAY_OF_MONTH);
        List<ProjectBaseDO> safeProjects = projects == null ? Collections.emptyList() : projects;
        List<ProjectReceiptRecordDO> safeReceipts = receipts == null ? Collections.emptyList() : receipts;

        long orderProjectCount = safeProjects.stream()
                .filter(Objects::nonNull)
                .filter(project -> isInPeriod(resolveOrderDate(project), periodStart, asOfDate))
                .count();
        BigDecimal orderAmount = safeProjects.stream()
                .filter(Objects::nonNull)
                .filter(project -> isInPeriod(resolveOrderDate(project), periodStart, asOfDate))
                .map(ProjectBaseDO::getContractAmount)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long approvedReceiptCount = safeReceipts.stream()
                .filter(Objects::nonNull)
                .filter(receipt -> ProjectApprovalStatusEnum.APPROVED.getStatus().equals(receipt.getApprovalStatus()))
                .filter(receipt -> isInPeriod(receipt.getReceiptDate(), periodStart, asOfDate))
                .count();
        BigDecimal approvedReceiptAmount = safeReceipts.stream()
                .filter(Objects::nonNull)
                .filter(receipt -> ProjectApprovalStatusEnum.APPROVED.getStatus().equals(receipt.getApprovalStatus()))
                .filter(receipt -> isInPeriod(receipt.getReceiptDate(), periodStart, asOfDate))
                .map(ProjectReceiptRecordDO::getReceiptAmount)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new ProjectDashboardMonthlyCutoffRespVO()
                .setAsOfDate(asOfDate)
                .setPeriodStart(periodStart)
                .setPeriodEnd(asOfDate)
                .setReconstructionMode(RECONSTRUCTION_MODE)
                .setOrderProjectCount(orderProjectCount)
                .setOrderAmount(orderAmount)
                .setApprovedReceiptCount(approvedReceiptCount)
                .setApprovedReceiptAmount(approvedReceiptAmount);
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
