package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService.Summary;

import java.util.*;

final class ProjectDashboardCapacityAssembler {
    ProjectDashboardCapacityRespVO buildCapacity(List<ProjectProcessTaskDO> tasks,
            List<ProjectWorkReportDO> reports, Map<Long, Summary> summaries, Map<Long, ProjectBaseDO> projects) {
        Map<Long, ProjectProcessTaskDO> taskMap = ProjectDashboardQuantityProjection.taskMap(tasks);
        Map<Long, List<ProjectWorkReportDO>> contributions = new HashMap<>();
        for (ProjectWorkReportDO report : ProjectDashboardQuantityProjection.normalReports(reports)) {
            // 工序统计仍只展示原工序查询范围内任务，不以报工扩大工序列表权限。
            ProjectProcessTaskDO task = taskMap.get(report.getProcessTaskId());
            if (task == null) continue;
            ProjectDashboardQuantityProjection.requireAssociation(report, task);
            contributions.computeIfAbsent(task.getId(), ignored -> new ArrayList<>()).add(report);
        }
        List<ProjectDashboardCapacityRespVO.ProcessCapacityRespVO> rows = new ArrayList<>();
        tasks.stream().sorted(ProjectDashboardQuantityProjection.TASK_ORDER).forEach(task -> {
            ProjectDashboardCapacityRespVO.ProcessCapacityRespVO row =
                    new ProjectDashboardCapacityRespVO.ProcessCapacityRespVO().setTaskCount(1L)
                            .setFinishedTaskCount(ProjectProcessStatusEnum.FINISHED.getStatus()
                                    .equals(task.getStatus()) ? 1L : 0L);
            rows.add(ProjectDashboardQuantityProjection.fill(row, task, summaries.get(task.getId()),
                    contributions.getOrDefault(task.getId(), Collections.emptyList()), projects));
        });
        return new ProjectDashboardCapacityRespVO().setTaskCount((long) rows.size())
                .setFinishedTaskCount(rows.stream().mapToLong(row -> row.getFinishedTaskCount()).sum())
                .setReportCount(rows.stream().mapToLong(row -> row.getReportCount()).sum()).setProcessList(rows);
    }
}
