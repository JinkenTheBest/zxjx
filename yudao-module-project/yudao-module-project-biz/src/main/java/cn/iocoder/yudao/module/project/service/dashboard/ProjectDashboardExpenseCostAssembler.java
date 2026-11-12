package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.domain.cost.ProjectActualCostPolicy;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/** 按有效项目成本流水统计费用；费用申请数只统计实际申请。 */
final class ProjectDashboardExpenseCostAssembler {
    static boolean includes(ProjectCostLedgerDO row) {
        return ProjectActualCostPolicy.includes(row.getSourceType(), row.getCostType());
    }

    static String costType(ProjectCostLedgerDO row) {
        return ProjectDashboardCommon.defaultText(ProjectActualCostPolicy.costType(row.getSourceType(), row.getCostType()), "unknown");
    }

    ProjectDashboardExpenseRespVO build(List<ProjectCostLedgerDO> rows, Map<Long, ProjectBaseDO> projects) {
        Map<Long, Aggregate> byProject = new TreeMap<>();
        Map<String, Aggregate> byType = new TreeMap<>();
        Aggregate total = new Aggregate();
        for (ProjectCostLedgerDO row : rows) {
            if (!includes(row)) continue;
            BigDecimal amount = ProjectDashboardCommon.defaultDecimal(row.getAmount());
            boolean apply = "cost_apply".equals(row.getSourceType());
            total.add(amount, apply);
            if (row.getProjectId() != null) byProject.computeIfAbsent(row.getProjectId(), k -> new Aggregate()).add(amount, apply);
            byType.computeIfAbsent(costType(row), k -> new Aggregate()).add(amount, apply);
        }
        List<ProjectDashboardExpenseRespVO.ProjectExpenseRespVO> projectRows = byProject.entrySet().stream()
            .sorted(Comparator.<Map.Entry<Long, Aggregate>, BigDecimal>comparing(e -> e.getValue().amount).reversed()
                .thenComparing(Map.Entry::getKey))
            .map(entry -> {
                ProjectBaseDO project = projects.get(entry.getKey());
                return new ProjectDashboardExpenseRespVO.ProjectExpenseRespVO().setProjectId(entry.getKey())
                    .setProjectCode(project == null ? null : project.getProjectCode())
                    .setProjectName(project == null ? null : project.getProjectName())
                    .setAmount(entry.getValue().amount).setApplyCount(entry.getValue().count);
            }).collect(Collectors.toList());
        List<ProjectDashboardExpenseRespVO.CostTypeExpenseRespVO> typeRows = byType.entrySet().stream()
            .sorted(Comparator.<Map.Entry<String, Aggregate>, BigDecimal>comparing(e -> e.getValue().amount).reversed()
                .thenComparing(Map.Entry::getKey))
            .map(entry -> new ProjectDashboardExpenseRespVO.CostTypeExpenseRespVO().setCostType(entry.getKey())
                .setAmount(entry.getValue().amount).setApplyCount(entry.getValue().count)).collect(Collectors.toList());
        return new ProjectDashboardExpenseRespVO().setTotalAmount(total.amount).setApplyCount(total.count)
                .setProjectExpenseList(projectRows).setCostTypeExpenseList(typeRows);
    }

    private static final class Aggregate {
        private BigDecimal amount = BigDecimal.ZERO;
        private long count;
        void add(BigDecimal value, boolean apply) { amount = amount.add(value); if (apply) count++; }
    }
}
