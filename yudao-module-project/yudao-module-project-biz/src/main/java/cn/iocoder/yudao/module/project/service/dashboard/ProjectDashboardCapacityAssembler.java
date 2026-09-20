package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

final class ProjectDashboardCapacityAssembler {

    private static final Comparator<ProcessKey> PROCESS_KEY_COMPARATOR =
            Comparator.comparing(ProcessKey::getProcessCode,
                            Comparator.nullsLast(String::compareTo))
                    .thenComparing(ProcessKey::getProcessName,
                            Comparator.nullsLast(String::compareTo));

    ProjectDashboardCapacityRespVO buildCapacity(List<ProjectProcessTaskDO> tasks,
                                                  List<ProjectWorkReportDO> workReports) {
        List<ProjectProcessTaskDO> safeTasks = tasks == null ? Collections.emptyList() : tasks;
        List<ProjectWorkReportDO> safeWorkReports = workReports == null ? Collections.emptyList() : workReports;
        Map<ProcessKey, CapacityAggregate> aggregateMap = new TreeMap<>(PROCESS_KEY_COMPARATOR);
        Map<Long, CapacityAggregate> taskAggregateMap = new HashMap<>();

        safeTasks.stream().filter(Objects::nonNull).forEach(task -> {
            ProcessKey key = new ProcessKey(task.getProcessCode(), task.getProcessName());
            CapacityAggregate aggregate = aggregateMap.computeIfAbsent(key, ignored -> new CapacityAggregate());
            aggregate.addTask(ProjectProcessStatusEnum.FINISHED.getStatus().equals(task.getStatus()));
            if (task.getId() != null) {
                taskAggregateMap.put(task.getId(), aggregate);
            }
        });

        safeWorkReports.stream()
                .filter(Objects::nonNull)
                .filter(report -> ProjectWorkReportStatusEnum.NORMAL.getStatus().equals(report.getStatus()))
                .forEach(report -> {
                    CapacityAggregate aggregate = taskAggregateMap.get(report.getProcessTaskId());
                    if (aggregate != null) {
                        aggregate.addReport(ProjectDashboardCommon.defaultDecimal(report.getWorkHours()));
                    }
                });

        List<ProjectDashboardCapacityRespVO.ProcessCapacityRespVO> processList = aggregateMap.entrySet().stream()
                .map(entry -> entry.getValue().toRespVO(entry.getKey()))
                .collect(Collectors.toList());
        CapacityAggregate total = aggregateMap.values().stream()
                .reduce(new CapacityAggregate(), CapacityAggregate::merge);
        return new ProjectDashboardCapacityRespVO()
                .setTaskCount(total.getTaskCount())
                .setFinishedTaskCount(total.getFinishedTaskCount())
                .setReportCount(total.getReportCount())
                .setWorkHours(total.getWorkHours())
                .setProcessList(new ArrayList<>(processList));
    }

    private static final class ProcessKey {

        private final String processCode;
        private final String processName;

        private ProcessKey(String processCode, String processName) {
            this.processCode = processCode;
            this.processName = processName;
        }

        String getProcessCode() {
            return processCode;
        }

        String getProcessName() {
            return processName;
        }

    }

    private static final class CapacityAggregate {

        private long taskCount;
        private long finishedTaskCount;
        private long reportCount;
        private BigDecimal workHours = BigDecimal.ZERO;

        void addTask(boolean finished) {
            taskCount++;
            if (finished) {
                finishedTaskCount++;
            }
        }

        void addReport(BigDecimal hours) {
            reportCount++;
            workHours = workHours.add(hours);
        }

        CapacityAggregate merge(CapacityAggregate other) {
            taskCount += other.taskCount;
            finishedTaskCount += other.finishedTaskCount;
            reportCount += other.reportCount;
            workHours = workHours.add(other.workHours);
            return this;
        }

        Long getTaskCount() {
            return taskCount;
        }

        Long getFinishedTaskCount() {
            return finishedTaskCount;
        }

        Long getReportCount() {
            return reportCount;
        }

        BigDecimal getWorkHours() {
            return workHours;
        }

        ProjectDashboardCapacityRespVO.ProcessCapacityRespVO toRespVO(ProcessKey key) {
            return new ProjectDashboardCapacityRespVO.ProcessCapacityRespVO()
                    .setProcessCode(key.getProcessCode())
                    .setProcessName(key.getProcessName())
                    .setTaskCount(getTaskCount())
                    .setFinishedTaskCount(getFinishedTaskCount())
                    .setReportCount(getReportCount())
                    .setWorkHours(getWorkHours());
        }

    }

}
