package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.*;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectOutsourcingRepairSettlementTest {
    private final ProjectOutsourcingRepairSettlementPlanner planner = new ProjectOutsourcingRepairSettlementPlanner(new ProjectOutsourcingSettlementCalculator());
    private List<ProjectOutsourcingOrderItemDO> items() {
        return Arrays.asList(ProjectOutsourcingOrderItemDO.builder().id(1L).itemRole("INPUT").plannedQuantity(new BigDecimal("5"))
            .cancelledQuantity(BigDecimal.ZERO).settlementBasis("REPAIRED_RETURN").taxIncludedUnitPrice(new BigDecimal("100")).taxRate(BigDecimal.ZERO).build(),
            ProjectOutsourcingOrderItemDO.builder().id(2L).itemRole("OUTPUT").returnOfItemId(1L).plannedQuantity(new BigDecimal("5"))
            .cancelledQuantity(BigDecimal.ZERO).settlementBasis("FIXED").taxIncludedUnitPrice(BigDecimal.ZERO).taxRate(BigDecimal.ZERO).build());
    }
    private Map<Long,BigDecimal> returned(String good,String bad) {
        Map<Long,BigDecimal> values=new HashMap<>(); values.put(1L,new BigDecimal(bad)); values.put(2L,new BigDecimal(good)); return values;
    }
    private ProjectOutsourcingReconciliationDO document() { return ProjectOutsourcingReconciliationDO.builder().id(3L).adjustmentAmount(BigDecimal.ZERO).build(); }
    @Test void fiveEqualsThreeGoodTwoBadCostsOnlyThreeHundred() {
        ProjectOutsourcingRepairSettlementPlanner.Plan plan=planner.prepare(document(),items(),Collections.singletonMap(1L,new BigDecimal("5")),returned("3","2"),null);
        assertEquals(new BigDecimal("300.00"),plan.getSummary().getServiceNetAmount());
        assertEquals(new BigDecimal("0.00"),plan.getSummary().getCompanyLossCost());
        assertEquals(new BigDecimal("0.00"),plan.getSummary().getVendorLossDeduction());
        assertEquals(1,plan.getCharges().size()); assertEquals(new BigDecimal("3"),plan.getCharges().get(0).getQuantity());
        assertTrue(plan.getCancelSnapshots().isEmpty());
    }
    @Test void incompleteReturnCannotReconcile() {
        assertThrows(ServiceException.class,()->planner.prepare(document(),items(),Collections.singletonMap(1L,new BigDecimal("5")),returned("3","1"),null));
    }
    @Test void allUnrepairedCostsZeroAndNoLoss() {
        ProjectOutsourcingRepairSettlementPlanner.Plan plan=planner.prepare(document(),items(),Collections.singletonMap(1L,new BigDecimal("5")),returned("0","5"),null);
        assertEquals(new BigDecimal("0.00"),plan.getSummary().getPayableAmount()); assertTrue(plan.getCharges().isEmpty());
    }

    @Test
    void manualPayablePreservesTaxableRepairReferenceAndUsesEnteredTotal() {
        ProjectOutsourcingReconciliationDO reconciliation = document();
        BigDecimal total = new BigDecimal("280.00");
        reconciliation.setFinalPayableAmount(total);
        List<ProjectOutsourcingOrderItemDO> orderItems = items();
        orderItems.get(0).setTaxRate(new BigDecimal("13"));

        ProjectOutsourcingRepairSettlementPlanner.Plan plan = planner.prepare(
                reconciliation, orderItems, Collections.singletonMap(1L, new BigDecimal("5")), returned("3", "2"), null);

        assertEquals(new BigDecimal("300.00"), plan.getSummary().getServiceGrossAmount());
        assertEquals(new BigDecimal("265.49"), plan.getSummary().getServiceNetAmount());
        assertEquals(new BigDecimal("34.51"), plan.getSummary().getServiceTaxAmount());
        assertEquals(total, plan.getSummary().getPayableAmount());
        assertEquals(total, plan.getFinalPayableAmount());
        assertEquals(1, plan.getCharges().size());
        assertEquals("SERVICE_FEE", plan.getCharges().get(0).getChargeType());
    }

    @Test
    void savedReferencePriceDoesNotSetTheFinalSettlementTaxRate() {
        ProjectOutsourcingReconciliationDO reconciliation = document();
        reconciliation.setFinalPayableAmount(new BigDecimal("280.00"));
        reconciliation.setFinalTaxRate(new BigDecimal("13"));
        reconciliation.setFinalNetPayableAmount(new BigDecimal("247.78761062"));
        List<ProjectOutsourcingOrderItemDO> orderItems = items();
        orderItems.get(0).setTaxRate(new BigDecimal("5"));
        orderItems.get(0).setNetUnitPrice(new BigDecimal("95.23809524"));

        ProjectOutsourcingRepairSettlementPlanner.Plan plan = planner.prepare(
                reconciliation, orderItems, Collections.singletonMap(1L, new BigDecimal("5")), returned("3", "2"), null);

        assertEquals(new BigDecimal("285.71428571"), plan.getCharges().get(0).getNetAmount());
        assertEquals(new BigDecimal("247.78761062"), plan.getSummary().getPayableAmount());
    }

    @Test
    void explicitZeroPayableDoesNotFallBackToRepairReference() {
        ProjectOutsourcingReconciliationDO reconciliation = document();
        reconciliation.setFinalPayableAmount(new BigDecimal("0.00"));

        ProjectOutsourcingRepairSettlementPlanner.Plan plan = planner.prepare(
                reconciliation, items(), Collections.singletonMap(1L, new BigDecimal("5")), returned("3", "2"), null);

        assertEquals(new BigDecimal("300.00"), plan.getSummary().getServiceGrossAmount());
        assertEquals(new BigDecimal("0.00"), plan.getSummary().getPayableAmount());
    }
}
