package cn.iocoder.yudao.module.project.service.stockcost;

import org.junit.jupiter.api.Test;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchConsumptionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostImpactDO;
import java.math.BigDecimal;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ProjectStockCostAdjustmentCalculatorTest {
    private Method method(String name,Class<?>... args) {
        try {return Class.forName("cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCalculator").getMethod(name,args);}
        catch (ReflectiveOperationException e) {fail("整批调价精确计算领域尚未实现："+name);return null;}
    }
    @Test void sumBeforeRounding() throws Exception {
        BigDecimal actual=(BigDecimal)method("booking",java.util.Collection.class).invoke(null,Arrays.asList(new BigDecimal("1.23456789"),new BigDecimal("1.23456789"),new BigDecimal("1.23456789")));
        assertEquals(new BigDecimal("3.70370367"),actual);
    }
    @Test void independentNewPriceRepricesTheWholeMixedBatchRequisition() {
        ProjectStockCostAdjustmentDO adjustment=ProjectStockCostAdjustmentDO.builder().id(1L).batchId(10L)
                .targetUnitPrice(new BigDecimal("130")).taxRate(new BigDecimal("4"))
                .netTargetUnitPrice(new BigDecimal("125.00000000")).build();
        ProjectMaterialRequisitionDO requisition=ProjectMaterialRequisitionDO.builder().id(2L).build();
        Map<Long,ProjectStockBatchDO> batches=new HashMap<>();
        batches.put(10L,ProjectStockBatchDO.builder().id(10L).effectiveUnitPrice(new BigDecimal("100")).build());
        batches.put(20L,ProjectStockBatchDO.builder().id(20L).effectiveUnitPrice(new BigDecimal("0.88495575")).build());
        ProjectStockCostImpactDO impact=ProjectStockCostAdjustmentCalculator.impact(adjustment,requisition,
                Arrays.asList(allocation(10L,"4"),allocation(20L,"3")),batches);
        assertEquals(new BigDecimal("402.65486725"),impact.getBeforeAmount());
        assertEquals(new BigDecimal("502.65486725"),impact.getAfterAmount());
        assertEquals(new BigDecimal("100.00000000"),impact.getDifferenceAmount());
        assertEquals("company",impact.getOwnerType());
    }

    private static ProjectStockBatchConsumptionDO allocation(long batchId,String qty) {
        return ProjectStockBatchConsumptionDO.builder().id(batchId).bizType("material_requisition").bizId(2L)
                .batchId(batchId).qty(new BigDecimal(qty)).build();
    }
    @Test void wholeQuantityTimesEightDigitPriceRetainsFullProduct() throws Exception {
        BigDecimal actual=(BigDecimal)method("product",BigDecimal.class,BigDecimal.class).invoke(null,new BigDecimal("100.1234"),new BigDecimal("12.12345678"));
        assertEquals(0,new BigDecimal("1213.841712566652").compareTo(actual));
    }
    @Test void negativeOrExcessPrecisionCannotBeRoundedAway() throws Exception {
        Method m=method("product",BigDecimal.class,BigDecimal.class);
        assertThrows(java.lang.reflect.InvocationTargetException.class,()->m.invoke(null,new BigDecimal("1"),new BigDecimal("-1")));
        assertThrows(java.lang.reflect.InvocationTargetException.class,()->m.invoke(null,new BigDecimal("1"),new BigDecimal("1.000000001")));
    }
}
