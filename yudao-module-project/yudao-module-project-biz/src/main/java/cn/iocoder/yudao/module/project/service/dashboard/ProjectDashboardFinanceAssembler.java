package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCostStructureRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReceiptTrendRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

final class ProjectDashboardFinanceAssembler {

    ProjectDashboardCostStructureRespVO buildCostStructure(List<ProjectCostLedgerDO> ledgers) {
        ledgers = ledgers.stream().filter(ProjectDashboardExpenseCostAssembler::includes).collect(Collectors.toList());
        return new ProjectDashboardCostStructureRespVO()
                .setTotalCostAmount(sumCostLedgerAmount(ledgers))
                .setLedgerCount((long) ledgers.size())
                .setCostTypeStructureList(buildCostStructureList(ledgers, ProjectDashboardExpenseCostAssembler::costType))
                .setSourceTypeStructureList(buildCostStructureList(ledgers, ProjectCostLedgerDO::getSourceType));
    }

    ProjectDashboardReceiptTrendRespVO buildReceiptTrend(List<ProjectReceiptRecordDO> receipts) {
        List<ProjectReceiptRecordDO> datedReceipts = receipts.stream()
                .filter(receipt -> receipt.getReceiptDate() != null)
                .collect(Collectors.toList());
        return new ProjectDashboardReceiptTrendRespVO()
                .setTotalReceiptAmount(sumReceiptAmount(datedReceipts))
                .setTotalReceiptCount((long) datedReceipts.size())
                .setTrendList(buildReceiptTrendList(datedReceipts));
    }

    List<Long> collectExpenseProjectIds(List<ProjectCostApplyDO> costApplies) {
        return new ArrayList<>(aggregateProjectExpense(costApplies).keySet());
    }

    ProjectDashboardExpenseRespVO buildExpense(List<ProjectCostApplyDO> costApplies,
                                               Map<Long, ProjectBaseDO> projectMap) {
        return new ProjectDashboardExpenseRespVO()
                .setTotalAmount(sumExpenseAmount(costApplies))
                .setApplyCount((long) costApplies.size())
                .setProjectExpenseList(buildProjectExpenseList(costApplies, projectMap))
                .setCostTypeExpenseList(buildCostTypeExpenseList(costApplies));
    }

    private List<ProjectDashboardExpenseRespVO.ProjectExpenseRespVO> buildProjectExpenseList(
            List<ProjectCostApplyDO> costApplies, Map<Long, ProjectBaseDO> projectMap) {
        Map<Long, ExpenseAggregate> aggregateMap = aggregateProjectExpense(costApplies);
        if (aggregateMap.isEmpty()) {
            return Collections.emptyList();
        }
        return aggregateMap.entrySet().stream()
                .sorted(expenseLongEntryComparator())
                .map(entry -> {
                    ProjectBaseDO project = projectMap.get(entry.getKey());
                    return new ProjectDashboardExpenseRespVO.ProjectExpenseRespVO()
                            .setProjectId(entry.getKey())
                            .setProjectCode(project == null ? null : project.getProjectCode())
                            .setProjectName(project == null ? null : project.getProjectName())
                            .setAmount(entry.getValue().getAmount())
                            .setApplyCount(entry.getValue().getApplyCount());
                })
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardExpenseRespVO.CostTypeExpenseRespVO> buildCostTypeExpenseList(
            List<ProjectCostApplyDO> costApplies) {
        Map<String, ExpenseAggregate> aggregateMap = aggregateCostTypeExpense(costApplies);
        if (aggregateMap.isEmpty()) {
            return Collections.emptyList();
        }
        return aggregateMap.entrySet().stream()
                .sorted(expenseStringEntryComparator())
                .map(entry -> new ProjectDashboardExpenseRespVO.CostTypeExpenseRespVO()
                        .setCostType(entry.getKey())
                        .setAmount(entry.getValue().getAmount())
                        .setApplyCount(entry.getValue().getApplyCount()))
                .collect(Collectors.toList());
    }

    private Map<Long, ExpenseAggregate> aggregateProjectExpense(List<ProjectCostApplyDO> costApplies) {
        Map<Long, ExpenseAggregate> aggregateMap = new TreeMap<>();
        costApplies.forEach(costApply -> {
            if (costApply.getProjectId() == null) {
                return;
            }
            aggregateMap.computeIfAbsent(costApply.getProjectId(), ignored -> new ExpenseAggregate())
                    .add(ProjectDashboardCommon.defaultDecimal(costApply.getAmount()));
        });
        return aggregateMap;
    }

    private Map<String, ExpenseAggregate> aggregateCostTypeExpense(List<ProjectCostApplyDO> costApplies) {
        Map<String, ExpenseAggregate> aggregateMap = new TreeMap<>();
        costApplies.forEach(costApply -> {
            if (costApply.getCostType() == null) {
                return;
            }
            aggregateMap.computeIfAbsent(costApply.getCostType(), ignored -> new ExpenseAggregate())
                    .add(ProjectDashboardCommon.defaultDecimal(costApply.getAmount()));
        });
        return aggregateMap;
    }

    private Comparator<Map.Entry<Long, ExpenseAggregate>> expenseLongEntryComparator() {
        return Comparator.<Map.Entry<Long, ExpenseAggregate>, BigDecimal>comparing(
                        entry -> entry.getValue().getAmount())
                .reversed()
                .thenComparing(Map.Entry::getKey);
    }

    private Comparator<Map.Entry<String, ExpenseAggregate>> expenseStringEntryComparator() {
        return Comparator.<Map.Entry<String, ExpenseAggregate>, BigDecimal>comparing(
                        entry -> entry.getValue().getAmount())
                .reversed()
                .thenComparing(Map.Entry::getKey);
    }

    private BigDecimal sumExpenseAmount(List<ProjectCostApplyDO> costApplies) {
        return costApplies.stream()
                .map(ProjectCostApplyDO::getAmount)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<ProjectDashboardReceiptTrendRespVO.ReceiptTrendItemRespVO> buildReceiptTrendList(
            List<ProjectReceiptRecordDO> receipts) {
        if (receipts.isEmpty()) {
            return Collections.emptyList();
        }
        Map<LocalDate, ReceiptAggregate> aggregateMap = new TreeMap<>();
        receipts.forEach(receipt -> aggregateMap.computeIfAbsent(receipt.getReceiptDate(),
                        ignored -> new ReceiptAggregate())
                .add(ProjectDashboardCommon.defaultDecimal(receipt.getReceiptAmount())));
        return aggregateMap.entrySet().stream()
                .map(entry -> new ProjectDashboardReceiptTrendRespVO.ReceiptTrendItemRespVO()
                        .setReceiptDate(entry.getKey())
                        .setReceiptAmount(entry.getValue().getAmount())
                        .setReceiptCount(entry.getValue().getCount()))
                .collect(Collectors.toList());
    }

    private List<ProjectDashboardCostStructureRespVO.CostStructureItemRespVO> buildCostStructureList(
            List<ProjectCostLedgerDO> ledgers, Function<ProjectCostLedgerDO, String> keyGetter) {
        Map<String, CostStructureAggregate> aggregateMap = aggregateCostStructure(ledgers, keyGetter);
        if (aggregateMap.isEmpty()) {
            return Collections.emptyList();
        }
        return aggregateMap.entrySet().stream()
                .sorted(costStructureEntryComparator())
                .map(entry -> new ProjectDashboardCostStructureRespVO.CostStructureItemRespVO()
                        .setStructureType(entry.getKey())
                        .setAmount(entry.getValue().getAmount())
                        .setWorkHours(entry.getValue().getWorkHours())
                        .setLedgerCount(entry.getValue().getLedgerCount()))
                .collect(Collectors.toList());
    }

    private Map<String, CostStructureAggregate> aggregateCostStructure(List<ProjectCostLedgerDO> ledgers,
            Function<ProjectCostLedgerDO, String> keyGetter) {
        Map<String, CostStructureAggregate> aggregateMap = new TreeMap<>();
        ledgers.forEach(ledger -> aggregateMap.computeIfAbsent(
                        ProjectDashboardCommon.defaultText(keyGetter.apply(ledger), "unknown"),
                        ignored -> new CostStructureAggregate())
                .add(ProjectDashboardCommon.defaultDecimal(ledger.getAmount()), ledger.getWorkHours()));
        return aggregateMap;
    }

    private Comparator<Map.Entry<String, CostStructureAggregate>> costStructureEntryComparator() {
        return Comparator.<Map.Entry<String, CostStructureAggregate>, BigDecimal>comparing(
                        entry -> entry.getValue().getAmount())
                .reversed()
                .thenComparing(Map.Entry::getKey);
    }

    private BigDecimal sumCostLedgerAmount(List<ProjectCostLedgerDO> ledgers) {
        return ledgers.stream()
                .map(ProjectCostLedgerDO::getAmount)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumReceiptAmount(List<ProjectReceiptRecordDO> receipts) {
        return receipts.stream()
                .map(ProjectReceiptRecordDO::getReceiptAmount)
                .map(ProjectDashboardCommon::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static class ExpenseAggregate {

        private BigDecimal amount = BigDecimal.ZERO;
        private long applyCount;

        void add(BigDecimal amount) {
            this.amount = this.amount.add(amount);
            applyCount++;
        }

        BigDecimal getAmount() {
            return amount;
        }

        Long getApplyCount() {
            return applyCount;
        }

    }

    private static class CostStructureAggregate {

        private BigDecimal amount = BigDecimal.ZERO;
        private BigDecimal workHours;
        private long ledgerCount;

        void add(BigDecimal amount, BigDecimal workHours) {
            this.amount = this.amount.add(amount);
            if (workHours != null) {
                this.workHours = this.workHours == null ? workHours : this.workHours.add(workHours);
            }
            ledgerCount++;
        }

        BigDecimal getWorkHours() {
            return workHours;
        }

        BigDecimal getAmount() {
            return amount;
        }

        Long getLedgerCount() {
            return ledgerCount;
        }

    }

    private static class ReceiptAggregate {

        private BigDecimal amount = BigDecimal.ZERO;
        private long count;

        void add(BigDecimal value) {
            amount = amount.add(value);
            count++;
        }

        BigDecimal getAmount() {
            return amount;
        }

        Long getCount() {
            return count;
        }

    }

}
