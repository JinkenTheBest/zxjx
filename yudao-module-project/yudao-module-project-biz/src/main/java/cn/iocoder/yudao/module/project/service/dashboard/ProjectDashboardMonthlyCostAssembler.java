package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

/** 自然月项目成本按当前有效金额与项目当前客户归属汇总。 */
final class ProjectDashboardMonthlyCostAssembler {
    ProjectDashboardMonthlyCutoffRespVO append(ProjectDashboardMonthlyCutoffRespVO result,
            List<ProjectBaseDO> projects, List<ProjectCostLedgerDO> ledgers) {
        YearMonth month = YearMonth.from(result.getAsOfDate());
        LocalDate first = month.atDay(1), last = month.atEndOfMonth();
        Map<Long, ProjectBaseDO> visible = projects.stream().collect(Collectors.toMap(
                ProjectBaseDO::getId, row -> row, (left, right) -> left));
        Map<Long, BigDecimal> totals = new HashMap<>();
        for (ProjectCostLedgerDO row : ledgers) {
            if (!ProjectDashboardExpenseCostAssembler.includes(row) || !visible.containsKey(row.getProjectId())) continue;
            if (row.getOccurDate() == null) throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                    .invalidParamException("月度成本查询失败：成本流水日期缺失，请核对原单");
            if (row.getOccurDate().isBefore(first) || row.getOccurDate().isAfter(last)) continue;
            if (row.getAmount() == null) throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                    .invalidParamException("月度成本查询失败：成本流水金额缺失，请核对原单");
            totals.merge(row.getProjectId(), row.getAmount(), BigDecimal::add);
        }
        List<ProjectDashboardMonthlyCutoffRespVO.MonthlyProjectCost> projectRows = new ArrayList<>();
        Map<Long, ProjectDashboardMonthlyCutoffRespVO.MonthlyCustomerCost> customerRows = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Long id : new TreeSet<>(totals.keySet())) {
            ProjectBaseDO project = visible.get(id); BigDecimal amount = totals.get(id);
            total = total.add(amount);
            projectRows.add(new ProjectDashboardMonthlyCutoffRespVO.MonthlyProjectCost()
                    .setProjectId(id).setProjectCode(project.getProjectCode()).setProjectName(project.getProjectName())
                    .setCustomerId(project.getCustomerId()).setCustomerName(project.getCustomerName()).setAmount(amount));
            ProjectDashboardMonthlyCutoffRespVO.MonthlyCustomerCost customer = customerRows.computeIfAbsent(project.getCustomerId(),
                    ignored -> new ProjectDashboardMonthlyCutoffRespVO.MonthlyCustomerCost().setCustomerId(project.getCustomerId())
                            .setCustomerName(project.getCustomerName()).setAmount(BigDecimal.ZERO));
            customer.setAmount(customer.getAmount().add(amount));
        }
        return result.setCostPeriodStart(first).setCostPeriodEnd(last).setMonthlyProjectCostAmount(total)
                .setMonthlyProjectCosts(projectRows).setMonthlyCustomerCosts(new ArrayList<>(customerRows.values()));
    }
}
