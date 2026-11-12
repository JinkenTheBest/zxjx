package cn.iocoder.yudao.module.project.service.stockcost;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.lang.reflect.Method;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class ProjectStockCostAdjustmentCalculatorTest {
    private Method method(String name,Class<?>... args) {
        try {return Class.forName("cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCalculator").getMethod(name,args);}
        catch (ReflectiveOperationException e) {fail("整批调价精确计算领域尚未实现："+name);return null;}
    }
    @Test void sumBeforeRounding() throws Exception {
        BigDecimal actual=(BigDecimal)method("booking",java.util.Collection.class).invoke(null,Arrays.asList(new BigDecimal("1.23456789"),new BigDecimal("1.23456789"),new BigDecimal("1.23456789")));
        assertEquals(new BigDecimal("3.70"),actual);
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
