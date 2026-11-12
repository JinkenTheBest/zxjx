package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO.TaskQuantityRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService.Summary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 将已经授权的报工贡献与数量域的全工序事实并列投影，不推导个人目标。 */
final class ProjectDashboardQuantityProjection {
    static final Comparator<ProjectProcessTaskDO> TASK_ORDER = Comparator
            .comparing(ProjectProcessTaskDO::getProjectId)
            .thenComparing(ProjectProcessTaskDO::getSortNo, Comparator.nullsLast(Integer::compareTo))
            .thenComparing(ProjectProcessTaskDO::getId);

    static List<ProjectWorkReportDO> normalReports(List<ProjectWorkReportDO> reports) {
        return reports.stream().filter(Objects::nonNull)
                .filter(row -> ProjectWorkReportStatusEnum.NORMAL.getStatus().equals(row.getStatus()))
                .collect(Collectors.toList());
    }

    static Map<Long, ProjectProcessTaskDO> taskMap(List<ProjectProcessTaskDO> tasks) {
        Map<Long, ProjectProcessTaskDO> result = new HashMap<>();
        for (ProjectProcessTaskDO task : tasks) {
            if (task == null || task.getId() == null || task.getProjectId() == null
                    || result.put(task.getId(), task) != null) {
                throw invalidParamException("数量统计：工序关联事实缺失或重复，请联系管理员核对");
            }
        }
        return result;
    }

    static void requireAssociation(ProjectWorkReportDO report, ProjectProcessTaskDO task) {
        if (task == null || !Objects.equals(report.getProjectId(), task.getProjectId())) {
            throw invalidParamException("数量统计：报工关联工序或项目异常，请联系管理员核对");
        }
    }

    static <T extends TaskQuantityRespVO> T fill(T row, ProjectProcessTaskDO task, Summary summary,
            List<ProjectWorkReportDO> contributions, Map<Long, ProjectBaseDO> projects) {
        ProjectBaseDO project = projects.get(task.getProjectId());
        row.setProjectId(task.getProjectId()).setProjectCode(project == null ? null : project.getProjectCode())
                .setProjectName(project == null ? null : project.getProjectName()).setProcessTaskId(task.getId())
                .setProcessCode(task.getProcessCode()).setProcessName(task.getProcessName())
                .setReportCount((long) contributions.size());
        if (summary == null) throw invalidParamException("数量统计：工序数量事实读取未完成，请重试");
        BigDecimal contribution = BigDecimal.ZERO;
        String contributionError = null;
        for (ProjectWorkReportDO report : contributions) {
            requireAssociation(report, task);
            if (report.getCompletedQty() == null || report.getCompletedQty().signum() < 0) {
                contributionError = "本组有效历史报工数量缺失或无效，请先核实历史数据";
                contribution = null;
                break;
            }
            contribution = contribution.add(report.getCompletedQty());
        }
        row.setGroupReportedQty(contribution);
        BigDecimal target = task.getTargetQty();
        row.setTargetQty(target != null && target.signum() > 0 ? target : null);
        String error = summary.getError() != null ? summary.getError() : contributionError;
        if (error == null && (row.getTargetQty() == null || summary.getReportedQty() == null)) {
            error = "工序目标或累计数量缺失，请先核实历史数据";
        }
        if (error == null && contribution.compareTo(summary.getReportedQty()) > 0) {
            error = "本组报工数量超过工序累计数量，请先核实历史数据";
        }
        row.setQuantityError(error);
        if (error == null) {
            row.setTaskReportedQty(summary.getReportedQty()).setTaskProgressPercent(summary.getReportedQty()
                    .multiply(new BigDecimal("100")).divide(target, 4, RoundingMode.DOWN));
        }
        return row;
    }
}
