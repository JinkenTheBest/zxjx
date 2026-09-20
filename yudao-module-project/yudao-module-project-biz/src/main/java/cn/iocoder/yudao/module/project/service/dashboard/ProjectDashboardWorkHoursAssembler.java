package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

final class ProjectDashboardWorkHoursAssembler {

    List<Long> collectProjectIds(List<ProjectWorkReportDO> workReports) {
        return new ArrayList<>(aggregateWorkHours(workReports, ProjectWorkReportDO::getProjectId).keySet());
    }

    ProjectDashboardWorkHoursRespVO buildWorkHours(List<ProjectWorkReportDO> workReports,
                                                   Map<Long, ProjectBaseDO> projectMap) {
        return new ProjectDashboardWorkHoursRespVO()
                .setTotalWorkHours(sumWorkHours(workReports))
                .setReportCount((long) workReports.size())
                .setProjectWorkHoursList(buildProjectWorkHoursList(workReports, projectMap))
                .setDeptWorkHoursList(buildDeptWorkHoursList(workReports))
                .setUserWorkHoursList(buildUserWorkHoursList(workReports));
    }

    private List<ProjectDashboardWorkHoursRespVO.ProjectWorkHoursRespVO> buildProjectWorkHoursList(
            List<ProjectWorkReportDO> workReports, Map<Long, ProjectBaseDO> projectMap) {
        Map<Long, WorkHoursAggregate> aggregateMap = aggregateWorkHours(workReports,
                ProjectWorkReportDO::getProjectId);
        if (aggregateMap.isEmpty()) {
            return Collections.emptyList();
        }
        return aggregateMap.entrySet().stream()
                .sorted(workHoursEntryComparator())
                .map(entry -> {
                    ProjectBaseDO project = projectMap.get(entry.getKey());
                    return new ProjectDashboardWorkHoursRespVO.ProjectWorkHoursRespVO()
                            .setProjectId(entry.getKey())
                            .setProjectCode(project == null ? null : project.getProjectCode())
                            .setProjectName(project == null ? null : project.getProjectName())
                            .setWorkHours(entry.getValue().getWorkHours())
                            .setReportCount(entry.getValue().getReportCount());
                })
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardWorkHoursRespVO.DeptWorkHoursRespVO> buildDeptWorkHoursList(
            List<ProjectWorkReportDO> workReports) {
        return aggregateWorkHours(workReports, ProjectWorkReportDO::getReportDeptId).entrySet().stream()
                .sorted(workHoursEntryComparator())
                .map(entry -> new ProjectDashboardWorkHoursRespVO.DeptWorkHoursRespVO()
                        .setDeptId(entry.getKey())
                        .setWorkHours(entry.getValue().getWorkHours())
                        .setReportCount(entry.getValue().getReportCount()))
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardWorkHoursRespVO.UserWorkHoursRespVO> buildUserWorkHoursList(
            List<ProjectWorkReportDO> workReports) {
        return aggregateWorkHours(workReports, ProjectWorkReportDO::getReportUserId).entrySet().stream()
                .sorted(workHoursEntryComparator())
                .map(entry -> new ProjectDashboardWorkHoursRespVO.UserWorkHoursRespVO()
                        .setUserId(entry.getKey())
                        .setWorkHours(entry.getValue().getWorkHours())
                        .setReportCount(entry.getValue().getReportCount()))
                .collect(Collectors.toList());
    }

    private Map<Long, WorkHoursAggregate> aggregateWorkHours(
            List<ProjectWorkReportDO> workReports, Function<ProjectWorkReportDO, Long> keyGetter) {
        Map<Long, WorkHoursAggregate> aggregateMap = new TreeMap<>();
        workReports.forEach(workReport -> {
            Long key = keyGetter.apply(workReport);
            if (key == null) {
                return;
            }
            aggregateMap.computeIfAbsent(key, ignored -> new WorkHoursAggregate())
                    .add(ProjectDashboardCommon.defaultDecimal(workReport.getWorkHours()));
        });
        return aggregateMap;
    }

    private Comparator<Map.Entry<Long, WorkHoursAggregate>> workHoursEntryComparator() {
        return Comparator.<Map.Entry<Long, WorkHoursAggregate>, BigDecimal>comparing(
                        entry -> entry.getValue().getWorkHours())
                .reversed()
                .thenComparing(Map.Entry::getKey);
    }

    private BigDecimal sumWorkHours(List<ProjectWorkReportDO> workReports) {
        return workReports.stream()
                .map(ProjectWorkReportDO::getWorkHours)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static class WorkHoursAggregate {

        private BigDecimal workHours = BigDecimal.ZERO;
        private long reportCount;

        void add(BigDecimal value) {
            workHours = workHours.add(value);
            reportCount++;
        }

        BigDecimal getWorkHours() {
            return workHours;
        }

        Long getReportCount() {
            return reportCount;
        }

    }

}
