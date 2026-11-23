package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

final class ProjectDashboardReworkAssembler {

    private static final int RATE_SCALE = 4;

    private static final Set<String> ACTIVE_STATUSES = new HashSet<>();
    private static final Set<String> COMPLETED_STATUSES = new HashSet<>();
    private static final Map<String, Integer> STATUS_RANKS = new HashMap<>();

    static {
        ACTIVE_STATUSES.add(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus());
        ACTIVE_STATUSES.add(ProjectReworkStatusEnum.RECTIFYING.getStatus());
        ACTIVE_STATUSES.add(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus());
        COMPLETED_STATUSES.add(ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus());
        COMPLETED_STATUSES.add(ProjectReworkStatusEnum.RECHECK_UNQUALIFIED.getStatus());
        ProjectReworkStatusEnum[] statuses = ProjectReworkStatusEnum.values();
        for (int i = 0; i < statuses.length; i++) {
            STATUS_RANKS.put(statuses[i].getStatus(), i);
        }
    }

    ProjectDashboardReworkRespVO buildReworkStats(List<ProjectAcceptanceRecordDO> acceptances,
                                                   List<ProjectReworkRecordDO> reworks,
                                                   List<ProjectBaseDO> projects) {
        List<ProjectBaseDO> visibleProjects = ProjectDashboardCommon.emptyIfNull(projects).stream()
                .filter(project -> project != null && project.getId() != null)
                .collect(Collectors.toList());
        Set<Long> visibleProjectIds = visibleProjects.stream()
                .map(ProjectBaseDO::getId)
                .collect(Collectors.toSet());
        List<ProjectAcceptanceRecordDO> initialAcceptances = ProjectDashboardCommon.emptyIfNull(acceptances)
                .stream()
                .filter(this::isEffectiveInitialAcceptance)
                .filter(acceptance -> visibleProjectIds.contains(acceptance.getProjectId()))
                .collect(Collectors.toList());
        List<ProjectReworkRecordDO> effectiveReworks = ProjectDashboardCommon.emptyIfNull(reworks).stream()
                .filter(this::isEffectiveRework)
                .filter(rework -> visibleProjectIds.contains(rework.getProjectId()))
                .collect(Collectors.toList());

        Set<Long> acceptedProjectIds = collectProjectIds(initialAcceptances, ProjectAcceptanceRecordDO::getProjectId);
        Set<Long> reworkedProjectIds = collectProjectIds(effectiveReworks, ProjectReworkRecordDO::getProjectId);
        BigDecimal batchQty = sumAcceptanceQuantity(initialAcceptances, ProjectAcceptanceRecordDO::getBatchQty);
        BigDecimal qualifiedQty = sumAcceptanceQuantity(initialAcceptances,
                ProjectAcceptanceRecordDO::getQualifiedQty);
        BigDecimal unqualifiedQty = sumAcceptanceQuantity(initialAcceptances,
                ProjectAcceptanceRecordDO::getUnqualifiedQty);

        return new ProjectDashboardReworkRespVO()
                .setAcceptedProjectCount((long) acceptedProjectIds.size())
                .setReworkedProjectCount((long) reworkedProjectIds.size())
                .setReworkRate(calculateRate(BigDecimal.valueOf(reworkedProjectIds.size()),
                        BigDecimal.valueOf(acceptedProjectIds.size())))
                .setInitialAcceptanceCount((long) initialAcceptances.size())
                .setInitialBatchQty(batchQty)
                .setQualifiedQty(qualifiedQty)
                .setUnqualifiedQty(unqualifiedQty)
                .setUnqualifiedQtyRate(calculateRate(unqualifiedQty, batchQty))
                .setReworkRecordCount((long) effectiveReworks.size())
                .setActiveReworkRecordCount(countByStatuses(effectiveReworks, ACTIVE_STATUSES))
                .setCompletedReworkCount(countByStatuses(effectiveReworks, COMPLETED_STATUSES))
                .setMaxRoundNo(maxRoundNo(effectiveReworks))
                .setReworkCostAmount(sumReworkCost(effectiveReworks))
                .setProjectReworkList(buildProjectReworkList(initialAcceptances, effectiveReworks, visibleProjects))
                .setStatusList(buildStatusList(effectiveReworks));
    }

    private boolean isEffectiveInitialAcceptance(ProjectAcceptanceRecordDO acceptance) {
        return acceptance != null
                && ProjectAcceptanceTypeEnum.INITIAL.getType().equals(acceptance.getAcceptanceType())
                && !ProjectAcceptanceStatusEnum.VOIDED.getStatus().equals(acceptance.getStatus());
    }

    private boolean isEffectiveRework(ProjectReworkRecordDO rework) {
        return rework != null && !ProjectReworkStatusEnum.VOIDED.getStatus().equals(rework.getStatus());
    }

    private <T> Set<Long> collectProjectIds(List<T> facts, Function<T, Long> projectIdGetter) {
        return facts.stream()
                .map(projectIdGetter)
                .filter(projectId -> projectId != null)
                .collect(Collectors.toSet());
    }

    private BigDecimal sumAcceptanceQuantity(List<ProjectAcceptanceRecordDO> acceptances,
            Function<ProjectAcceptanceRecordDO, BigDecimal> quantityGetter) {
        return acceptances.stream()
                .map(quantityGetter)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private long countByStatuses(List<ProjectReworkRecordDO> reworks, Set<String> statuses) {
        return reworks.stream().filter(rework -> statuses.contains(rework.getStatus())).count();
    }

    private Integer maxRoundNo(List<ProjectReworkRecordDO> reworks) {
        return reworks.stream()
                .map(ProjectReworkRecordDO::getRoundNo)
                .filter(roundNo -> roundNo != null)
                .max(Integer::compareTo)
                .orElse(0);
    }

    private BigDecimal sumReworkCost(List<ProjectReworkRecordDO> reworks) {
        return reworks.stream()
                .map(ProjectReworkRecordDO::getEffectiveCostAmount)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calculateRate(BigDecimal numerator, BigDecimal denominator) {
        if (denominator.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO.setScale(RATE_SCALE, RoundingMode.HALF_UP);
        }
        return numerator.divide(denominator, RATE_SCALE, RoundingMode.HALF_UP);
    }

    private List<ProjectDashboardReworkRespVO.ProjectReworkRespVO> buildProjectReworkList(
            List<ProjectAcceptanceRecordDO> acceptances, List<ProjectReworkRecordDO> reworks,
            List<ProjectBaseDO> projects) {
        Map<Long, ProjectAggregate> aggregateMap = new HashMap<>();
        acceptances.forEach(acceptance -> {
            if (acceptance.getProjectId() != null) {
                aggregateMap.computeIfAbsent(acceptance.getProjectId(), ignored -> new ProjectAggregate())
                        .addAcceptance(ProjectDashboardCommon.defaultDecimal(acceptance.getUnqualifiedQty()));
            }
        });
        reworks.forEach(rework -> {
            if (rework.getProjectId() != null) {
                aggregateMap.computeIfAbsent(rework.getProjectId(), ignored -> new ProjectAggregate())
                        .addRework(rework);
            }
        });
        Map<Long, ProjectBaseDO> projectMap = ProjectDashboardCommon.emptyIfNull(projects).stream()
                .filter(project -> project != null && project.getId() != null)
                .collect(Collectors.toMap(ProjectBaseDO::getId, Function.identity(), (first, second) -> first));

        return aggregateMap.entrySet().stream()
                .filter(entry -> entry.getValue().getReworkRecordCount() > 0)
                .sorted(projectEntryComparator())
                .map(entry -> buildProjectItem(entry.getKey(), entry.getValue(), projectMap.get(entry.getKey())))
                .collect(Collectors.toList());
    }

    private Comparator<Map.Entry<Long, ProjectAggregate>> projectEntryComparator() {
        return Comparator.<Map.Entry<Long, ProjectAggregate>, Long>comparing(
                        entry -> entry.getValue().getReworkRecordCount())
                .reversed()
                .thenComparing(entry -> entry.getValue().getReworkCostAmount(), Comparator.reverseOrder())
                .thenComparing(Map.Entry::getKey);
    }

    private ProjectDashboardReworkRespVO.ProjectReworkRespVO buildProjectItem(
            Long projectId, ProjectAggregate aggregate, ProjectBaseDO project) {
        return new ProjectDashboardReworkRespVO.ProjectReworkRespVO()
                .setProjectId(projectId)
                .setProjectCode(project == null ? null : project.getProjectCode())
                .setProjectName(project == null ? null : project.getProjectName())
                .setInitialAcceptanceCount(aggregate.getInitialAcceptanceCount())
                .setReworkRecordCount(aggregate.getReworkRecordCount())
                .setMaxRoundNo(aggregate.getMaxRoundNo())
                .setInitialUnqualifiedQty(aggregate.getInitialUnqualifiedQty())
                .setReworkCostAmount(aggregate.getReworkCostAmount())
                .setLatestStatus(aggregate.getLatestStatus());
    }

    private List<ProjectDashboardReworkRespVO.StatusRespVO> buildStatusList(
            List<ProjectReworkRecordDO> reworks) {
        if (reworks.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, StatusAggregate> aggregateMap = new HashMap<>();
        reworks.forEach(rework -> aggregateMap.computeIfAbsent(rework.getStatus(), ignored -> new StatusAggregate())
                .add(ProjectDashboardCommon.defaultDecimal(rework.getEffectiveCostAmount())));
        List<Map.Entry<String, StatusAggregate>> entries = new ArrayList<>(aggregateMap.entrySet());
        entries.sort(Comparator.<Map.Entry<String, StatusAggregate>>comparingInt(
                        entry -> STATUS_RANKS.getOrDefault(entry.getKey(), Integer.MAX_VALUE))
                .thenComparing(Map.Entry::getKey, Comparator.nullsLast(String::compareTo)));
        return entries.stream()
                .map(entry -> new ProjectDashboardReworkRespVO.StatusRespVO()
                        .setStatus(entry.getKey())
                        .setReworkRecordCount(entry.getValue().getReworkRecordCount())
                        .setReworkCostAmount(entry.getValue().getReworkCostAmount()))
                .collect(Collectors.toList());
    }

    private static class ProjectAggregate {

        private long initialAcceptanceCount;
        private long reworkRecordCount;
        private int maxRoundNo;
        private BigDecimal initialUnqualifiedQty = BigDecimal.ZERO;
        private BigDecimal reworkCostAmount = BigDecimal.ZERO;
        private ProjectReworkRecordDO latestRework;

        void addAcceptance(BigDecimal unqualifiedQty) {
            initialAcceptanceCount++;
            initialUnqualifiedQty = initialUnqualifiedQty.add(unqualifiedQty);
        }

        void addRework(ProjectReworkRecordDO rework) {
            reworkRecordCount++;
            maxRoundNo = Math.max(maxRoundNo, rework.getRoundNo() == null ? 0 : rework.getRoundNo());
            reworkCostAmount = reworkCostAmount.add(ProjectDashboardCommon.defaultDecimal(rework.getEffectiveCostAmount()));
            if (latestRework == null || compareSequence(rework, latestRework) > 0) {
                latestRework = rework;
            }
        }

        private int compareSequence(ProjectReworkRecordDO left, ProjectReworkRecordDO right) {
            int roundComparison = Integer.compare(left.getRoundNo() == null ? 0 : left.getRoundNo(),
                    right.getRoundNo() == null ? 0 : right.getRoundNo());
            if (roundComparison != 0) {
                return roundComparison;
            }
            return Long.compare(left.getId() == null ? 0L : left.getId(), right.getId() == null ? 0L : right.getId());
        }

        Long getInitialAcceptanceCount() {
            return initialAcceptanceCount;
        }

        Long getReworkRecordCount() {
            return reworkRecordCount;
        }

        Integer getMaxRoundNo() {
            return maxRoundNo;
        }

        BigDecimal getInitialUnqualifiedQty() {
            return initialUnqualifiedQty;
        }

        BigDecimal getReworkCostAmount() {
            return reworkCostAmount;
        }

        String getLatestStatus() {
            return latestRework == null ? null : latestRework.getStatus();
        }

    }

    private static class StatusAggregate {

        private long reworkRecordCount;
        private BigDecimal reworkCostAmount = BigDecimal.ZERO;

        void add(BigDecimal costAmount) {
            reworkRecordCount++;
            reworkCostAmount = reworkCostAmount.add(costAmount);
        }

        Long getReworkRecordCount() {
            return reworkRecordCount;
        }

        BigDecimal getReworkCostAmount() {
            return reworkCostAmount;
        }

    }

}
