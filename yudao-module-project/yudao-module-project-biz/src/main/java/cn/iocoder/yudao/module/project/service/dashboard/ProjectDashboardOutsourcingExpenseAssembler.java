package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO.ProjectExpenseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO.CostTypeExpenseRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Adds posted outsourcing expenses without counting material transfers or duplicating expense applications. */
final class ProjectDashboardOutsourcingExpenseAssembler {

    List<ProjectCostLedgerDO> selectExpenses(List<ProjectCostLedgerDO> ledgers) {
        return ledgers.stream().filter(ledger ->
                ("outsourcing_reconciliation".equals(ledger.getSourceType())
                        || "outsourcing_reconciliation_reverse".equals(ledger.getSourceType()))
                        && typeName(ledger.getCostType()) != null).collect(Collectors.toList());
    }

    ProjectDashboardExpenseRespVO append(ProjectDashboardExpenseRespVO expense,
            List<ProjectCostLedgerDO> ledgers, Map<Long, ProjectBaseDO> projectMap) {
        Map<Long, ProjectExpenseRespVO> projects = new LinkedHashMap<>();
        expense.getProjectExpenseList().forEach(row -> projects.put(row.getProjectId(), row));
        Map<String, CostTypeExpenseRespVO> types = new LinkedHashMap<>();
        expense.getCostTypeExpenseList().forEach(row -> types.put(row.getCostType(), row));
        BigDecimal total = expense.getTotalAmount();
        for (ProjectCostLedgerDO ledger : ledgers) {
            BigDecimal amount = ProjectDashboardCommon.defaultDecimal(ledger.getAmount());
            total = total.add(amount); // Reversals and negative adjustments retain their recorded sign.
            if (ledger.getProjectId() != null) {
                ProjectExpenseRespVO row = projects.computeIfAbsent(ledger.getProjectId(), id -> {
                    ProjectBaseDO project = projectMap.get(id);
                    return new ProjectExpenseRespVO().setProjectId(id)
                            .setProjectCode(project == null ? null : project.getProjectCode())
                            .setProjectName(project == null ? null : project.getProjectName())
                            .setAmount(BigDecimal.ZERO).setApplyCount(0L);
                });
                row.setAmount(row.getAmount().add(amount));
            }
            String type = typeName(ledger.getCostType());
            CostTypeExpenseRespVO row = types.computeIfAbsent(type, key -> new CostTypeExpenseRespVO()
                    .setCostType(key).setAmount(BigDecimal.ZERO).setApplyCount(0L));
            row.setAmount(row.getAmount().add(amount));
        }
        List<ProjectExpenseRespVO> projectRows = new ArrayList<>(projects.values());
        projectRows.sort(Comparator.comparing(ProjectExpenseRespVO::getAmount).reversed()
                .thenComparing(ProjectExpenseRespVO::getProjectId));
        List<CostTypeExpenseRespVO> typeRows = new ArrayList<>(types.values());
        typeRows.sort(Comparator.comparing(CostTypeExpenseRespVO::getAmount).reversed()
                .thenComparing(CostTypeExpenseRespVO::getCostType));
        return expense.setTotalAmount(total).setProjectExpenseList(projectRows).setCostTypeExpenseList(typeRows);
    }

    private String typeName(String costType) {
        if ("outsourcing_service".equals(costType)) return "外协加工及维修服务费";
        if ("outsourcing_loss".equals(costType)) return "外协公司承担损耗";
        if ("outsourcing_adjustment".equals(costType)) return "外协费用调整";
        return null;
    }
}
