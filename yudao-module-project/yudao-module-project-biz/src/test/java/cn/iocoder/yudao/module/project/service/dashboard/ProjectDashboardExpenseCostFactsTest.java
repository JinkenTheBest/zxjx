package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;

class ProjectDashboardExpenseCostFactsTest {
    @Test void totalsActualProjectCostsWithoutPurchaseOrVirtualLossAndKeepsReversals() {
        java.util.List<ProjectCostLedgerDO> rows = Arrays.asList(
            row("cost_apply", "custom", "5"), row("material_requisition", "material", "10"),
            row("rework_record", "rework", "3"), row("process_initial_labor", "labor", "2"),
            row("monthly_manufacturing_allocation", "manufacturing", "4"),
            row("monthly_social_insurance_allocation", "social_insurance", "1"),
            row("freight_allocation", "freight", "7"), row("outsourcing_reconciliation", "outsourcing_service", "6"),
            row("outsourcing_reconciliation_reverse", "outsourcing_service", "-1"),
            row("outsourcing_reconciliation", "outsourcing_loss", "8"),
            row("project_purchase_inbound", "purchase", "9"), row("work_report", "labor", "0"));
        ProjectDashboardExpenseRespVOAssert.verify(new ProjectDashboardExpenseCostAssembler().build(rows, Collections.emptyMap()));
        assertEquals(0, new ProjectDashboardFinanceAssembler().buildCostStructure(rows).getTotalCostAmount().compareTo(new BigDecimal("37")));
    }
    private ProjectCostLedgerDO row(String source, String type, String amount) {
        return ProjectCostLedgerDO.builder().projectId(1L).sourceType(source).costType(type).amount(new BigDecimal(amount)).build();
    }
    private static class ProjectDashboardExpenseRespVOAssert {
        static void verify(cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO value) {
            assertEquals(0, value.getTotalAmount().compareTo(new BigDecimal("37")));
            assertEquals(1L, value.getApplyCount());
            assertEquals(0, value.getProjectExpenseList().get(0).getAmount().compareTo(new BigDecimal("37")));
            assertEquals(0, value.getCostTypeExpenseList().stream().filter(r -> "labor".equals(r.getCostType())).findFirst().get().getAmount().compareTo(new BigDecimal("5")));
        }
    }
}
