package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.service.project.ProjectProfitCalculator;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardOverdueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProfitRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProgressRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectStatusRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

final class ProjectDashboardProjectAssembler {

    static final int RATE_SCALE = 4;
    static final int PROGRESS_SCALE = 4;

    ProjectDashboardProgressRespVO buildProjectProgress(List<ProjectBaseDO> projects) {
        return new ProjectDashboardProgressRespVO()
                .setProgressBuckets(buildProgressBuckets(projects))
                .setStatusDistribution(buildStatusDistribution(projects))
                .setProjectProgressList(buildProjectProgressList(projects));
    }

    ProjectDashboardProjectStatusRespVO buildProjectStatus(List<ProjectBaseDO> projects) {
        return new ProjectDashboardProjectStatusRespVO()
                .setTotalProjectCount((long) projects.size())
                .setStatusDistributionList(buildProjectStatusDistribution(projects));
    }

    ProjectDashboardProjectRankRespVO buildProjectRank(List<ProjectBaseDO> projects) {
        return new ProjectDashboardProjectRankRespVO()
                .setRankList(buildProjectRankList(projects));
    }

    ProjectDashboardProfitRankRespVO buildProfitRank(List<ProjectBaseDO> projects) {
        return new ProjectDashboardProfitRankRespVO()
                .setRankList(buildProfitRankList(projects));
    }

    ProjectDashboardOverdueRespVO buildOverdueProjects(List<ProjectBaseDO> projects, LocalDate today) {
        List<ProjectBaseDO> overdueProjects = projects.stream()
                .filter(project -> isOverdue(project, today))
                .sorted(Comparator.comparing(ProjectBaseDO::getPlanFinishDate)
                        .thenComparing(ProjectBaseDO::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
        return new ProjectDashboardOverdueRespVO()
                .setOverdueCount((long) overdueProjects.size())
                .setOverdueProjectList(buildOverdueProjectList(overdueProjects, today));
    }

    long countProjectsByStatus(List<ProjectBaseDO> projects, String status) {
        return projects.stream()
                .filter(project -> status.equals(project.getStatus()))
                .count();
    }

    long countOverdueProjects(List<ProjectBaseDO> projects, LocalDate today) {
        return projects.stream()
                .filter(project -> isOverdue(project, today))
                .count();
    }

    long countProcessTasksByStatus(List<ProjectProcessTaskDO> processTasks, String status) {
        return processTasks.stream()
                .filter(processTask -> status.equals(processTask.getStatus()))
                .count();
    }

    BigDecimal sumProjectAmount(List<ProjectBaseDO> projects, Function<ProjectBaseDO, BigDecimal> getter) {
        return projects.stream()
                .map(getter)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    BigDecimal averageProjectAmount(List<ProjectBaseDO> projects, Function<ProjectBaseDO, BigDecimal> getter,
                                    int scale) {
        if (projects.isEmpty()) {
            return BigDecimal.ZERO.setScale(scale);
        }
        BigDecimal total = sumProjectAmount(projects, getter);
        return total.divide(new BigDecimal(projects.size()), scale, RoundingMode.HALF_UP);
    }

    private boolean isOverdue(ProjectBaseDO project, LocalDate today) {
        if (project.getPlanFinishDate() == null || !project.getPlanFinishDate().isBefore(today)) {
            return false;
        }
        String status = project.getStatus();
        return !ProjectMainStatusEnum.COMPLETED.getStatus().equals(status)
                && !ProjectMainStatusEnum.CANCELLED.getStatus().equals(status)
                && !ProjectMainStatusEnum.VOIDED.getStatus().equals(status)
                && !ProjectProcessStatusEnum.FINISHED.getStatus().equals(status)
                && !ProjectProcessStatusEnum.CANCELED.getStatus().equals(status);
    }

    private List<ProjectDashboardProgressRespVO.ProgressBucketRespVO> buildProgressBuckets(
            List<ProjectBaseDO> projects) {
        if (projects.isEmpty()) {
            return Collections.emptyList();
        }
        long zeroToTwentyFive = countByProgressRange(projects, BigDecimal.ZERO, new BigDecimal("25"), false);
        long twentyFiveToFifty = countByProgressRange(projects, new BigDecimal("25"), new BigDecimal("50"), false);
        long fiftyToSeventyFive = countByProgressRange(projects, new BigDecimal("50"), new BigDecimal("75"), false);
        long seventyFiveToHundred = countByProgressRange(projects, new BigDecimal("75"), new BigDecimal("100"), false);
        long finished = projects.stream()
                .filter(project -> ProjectDashboardCommon.defaultDecimal(project.getProgressPercent())
                        .compareTo(new BigDecimal("100")) >= 0)
                .count();
        List<ProjectDashboardProgressRespVO.ProgressBucketRespVO> buckets = new ArrayList<>();
        buckets.add(progressBucket("0-25", zeroToTwentyFive));
        buckets.add(progressBucket("25-50", twentyFiveToFifty));
        buckets.add(progressBucket("50-75", fiftyToSeventyFive));
        buckets.add(progressBucket("75-100", seventyFiveToHundred));
        buckets.add(progressBucket("100", finished));
        return buckets;
    }

    private long countByProgressRange(List<ProjectBaseDO> projects, BigDecimal min, BigDecimal max,
                                      boolean includeMax) {
        return projects.stream()
                .filter(project -> {
                    BigDecimal progress = ProjectDashboardCommon.defaultDecimal(project.getProgressPercent());
                    boolean lowerMatched = progress.compareTo(min) >= 0;
                    boolean upperMatched = includeMax ? progress.compareTo(max) <= 0 : progress.compareTo(max) < 0;
                    return lowerMatched && upperMatched;
                })
                .count();
    }

    private ProjectDashboardProgressRespVO.ProgressBucketRespVO progressBucket(String label, long count) {
        return new ProjectDashboardProgressRespVO.ProgressBucketRespVO()
                .setLabel(label)
                .setCount(count);
    }

    private List<ProjectDashboardProgressRespVO.StatusDistributionRespVO> buildStatusDistribution(
            List<ProjectBaseDO> projects) {
        if (projects.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Long> statusCountMap = projects.stream()
                .collect(Collectors.groupingBy(project ->
                                ProjectDashboardCommon.defaultText(project.getStatus(), "unknown"),
                        java.util.TreeMap::new, Collectors.counting()));
        return statusCountMap.entrySet().stream()
                .map(entry -> new ProjectDashboardProgressRespVO.StatusDistributionRespVO()
                        .setStatus(entry.getKey())
                        .setCount(entry.getValue()))
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardProjectStatusRespVO.StatusDistributionRespVO> buildProjectStatusDistribution(
            List<ProjectBaseDO> projects) {
        if (projects.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Long> statusCountMap = projects.stream()
                .collect(Collectors.groupingBy(project ->
                                ProjectDashboardCommon.defaultText(project.getStatus(), "unknown"),
                        java.util.TreeMap::new, Collectors.counting()));
        return statusCountMap.entrySet().stream()
                .map(entry -> new ProjectDashboardProjectStatusRespVO.StatusDistributionRespVO()
                        .setStatus(entry.getKey())
                        .setCount(entry.getValue()))
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardProgressRespVO.ProjectProgressItemRespVO> buildProjectProgressList(
            List<ProjectBaseDO> projects) {
        if (projects.isEmpty()) {
            return Collections.emptyList();
        }
        return projects.stream()
                .sorted(Comparator.comparing((ProjectBaseDO project) ->
                                ProjectDashboardCommon.defaultDecimal(project.getProgressPercent()))
                        .reversed()
                        .thenComparing(ProjectBaseDO::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(project -> new ProjectDashboardProgressRespVO.ProjectProgressItemRespVO()
                        .setProjectId(project.getId())
                        .setProjectCode(project.getProjectCode())
                        .setProjectName(project.getProjectName())
                        .setStatus(project.getStatus())
                        .setProgressPercent(ProjectDashboardCommon.defaultDecimal(project.getProgressPercent()))
                        .setPlanFinishDate(project.getPlanFinishDate()))
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardProjectRankRespVO.ProjectRankItemRespVO> buildProjectRankList(
            List<ProjectBaseDO> projects) {
        if (projects.isEmpty()) {
            return Collections.emptyList();
        }
        return projects.stream()
                .sorted(Comparator.comparing((ProjectBaseDO project) ->
                                ProjectDashboardCommon.defaultDecimal(project.getProgressPercent()))
                        .reversed()
                        .thenComparing(ProjectBaseDO::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(project -> new ProjectDashboardProjectRankRespVO.ProjectRankItemRespVO()
                        .setProjectId(project.getId())
                        .setProjectCode(project.getProjectCode())
                        .setProjectName(project.getProjectName())
                        .setStatus(project.getStatus())
                        .setProgressPercent(ProjectDashboardCommon.defaultDecimal(project.getProgressPercent()))
                        .setPlanFinishDate(project.getPlanFinishDate()))
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardProfitRankRespVO.ProfitRankItemRespVO> buildProfitRankList(
            List<ProjectBaseDO> projects) {
        projects.forEach(ProjectProfitCalculator::refresh);
        if (projects.isEmpty()) {
            return Collections.emptyList();
        }
        return projects.stream()
                .sorted(Comparator.comparing((ProjectBaseDO project) ->
                                ProjectDashboardCommon.defaultDecimal(project.getProfitAmount()))
                        .reversed()
                        .thenComparing(ProjectBaseDO::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(project -> new ProjectDashboardProfitRankRespVO.ProfitRankItemRespVO()
                        .setProjectId(project.getId())
                        .setProjectCode(project.getProjectCode())
                        .setProjectName(project.getProjectName())
                        .setContractAmount(ProjectDashboardCommon.defaultDecimal(project.getContractAmount()))
                        .setReceivedAmount(ProjectDashboardCommon.defaultDecimal(project.getReceivedAmount()))
                        .setTotalCostAmount(ProjectDashboardCommon.defaultDecimal(project.getTotalCostAmount()))
                        .setProfitAmount(ProjectDashboardCommon.defaultDecimal(project.getProfitAmount()))
                        .setProfitRate(ProjectDashboardCommon.defaultDecimal(project.getProfitRate())))
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardOverdueRespVO.OverdueProjectRespVO> buildOverdueProjectList(
            List<ProjectBaseDO> projects, LocalDate today) {
        if (projects.isEmpty()) {
            return Collections.emptyList();
        }
        return projects.stream()
                .map(project -> new ProjectDashboardOverdueRespVO.OverdueProjectRespVO()
                        .setProjectId(project.getId())
                        .setProjectCode(project.getProjectCode())
                        .setProjectName(project.getProjectName())
                        .setStatus(project.getStatus())
                        .setProgressPercent(ProjectDashboardCommon.defaultDecimal(project.getProgressPercent()))
                        .setPlanFinishDate(project.getPlanFinishDate())
                        .setOverdueDays(ChronoUnit.DAYS.between(project.getPlanFinishDate(), today)))
                .collect(Collectors.toList());
    }

}
