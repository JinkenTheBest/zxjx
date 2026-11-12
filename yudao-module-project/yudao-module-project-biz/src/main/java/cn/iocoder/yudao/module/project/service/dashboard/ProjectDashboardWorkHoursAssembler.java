package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService.Summary;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

final class ProjectDashboardWorkHoursAssembler {
    List<Long> collectProjectIds(List<ProjectWorkReportDO> reports) {
        return reports.stream().map(ProjectWorkReportDO::getProjectId).filter(Objects::nonNull)
                .distinct().sorted().collect(Collectors.toList());
    }

    ProjectDashboardWorkHoursRespVO buildWorkHours(List<ProjectWorkReportDO> reports,
            List<ProjectProcessTaskDO> tasks, Map<Long, Summary> summaries, Map<Long, ProjectBaseDO> projects) {
        List<ProjectWorkReportDO> normal = ProjectDashboardQuantityProjection.normalReports(reports);
        Map<Long, ProjectProcessTaskDO> taskMap = ProjectDashboardQuantityProjection.taskMap(tasks);
        normal.forEach(report -> ProjectDashboardQuantityProjection.requireAssociation(report,
                taskMap.get(report.getProcessTaskId())));
        return new ProjectDashboardWorkHoursRespVO().setReportCount((long) normal.size())
                .setProjectWorkHoursList(group(normal, ProjectWorkReportDO::getProjectId,
                        ProjectWorkHoursRespVO::new, taskMap, summaries, projects))
                .setDeptWorkHoursList(group(normal, ProjectWorkReportDO::getReportDeptId,
                        DeptWorkHoursRespVO::new, taskMap, summaries, projects))
                .setUserWorkHoursList(group(normal, ProjectWorkReportDO::getReportUserId,
                        UserWorkHoursRespVO::new, taskMap, summaries, projects));
    }

    private <T extends TaskQuantityRespVO> List<T> group(List<ProjectWorkReportDO> reports,
            Function<ProjectWorkReportDO, Long> key, Supplier<T> factory,
            Map<Long, ProjectProcessTaskDO> tasks, Map<Long, Summary> summaries,
            Map<Long, ProjectBaseDO> projects) {
        Map<Long, Map<Long, List<ProjectWorkReportDO>>> groups = new TreeMap<>();
        for (ProjectWorkReportDO report : reports) {
            // 与原报表一致：没有历史部门/人员归属的行不臆造归属。
            Long groupId = key.apply(report);
            if (groupId == null) continue;
            groups.computeIfAbsent(groupId, ignored -> new HashMap<>())
                    .computeIfAbsent(report.getProcessTaskId(), ignored -> new ArrayList<>()).add(report);
        }
        List<T> result = new ArrayList<>();
        groups.forEach((groupId, contributions) -> contributions.keySet().stream().map(tasks::get)
                .sorted(ProjectDashboardQuantityProjection.TASK_ORDER).forEach(task -> {
                    T row = factory.get();
                    if (row instanceof DeptWorkHoursRespVO) ((DeptWorkHoursRespVO) row).setDeptId(groupId);
                    if (row instanceof UserWorkHoursRespVO) ((UserWorkHoursRespVO) row).setUserId(groupId);
                    result.add(ProjectDashboardQuantityProjection.fill(row, task, summaries.get(task.getId()),
                            contributions.get(task.getId()), projects));
                }));
        return result;
    }
}
