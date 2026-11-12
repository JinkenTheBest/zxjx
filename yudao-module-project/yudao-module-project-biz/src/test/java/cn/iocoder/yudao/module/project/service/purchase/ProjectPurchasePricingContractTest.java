package cn.iocoder.yudao.module.project.service.purchase;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProjectPurchasePricingContractTest {
    @Test void providesDedicatedPricingCommand() {
        assertDoesNotThrow(() -> Class.forName("cn.iocoder.yudao.module.project.service.purchase.ProjectPurchasePricingService"));
    }
    @Test void exposesPutCommandAndBooleanResult() throws Exception {
        Class<?> controller = Class.forName("cn.iocoder.yudao.module.project.controller.admin.plan.ProjectPlanApprovalController");
        java.lang.reflect.Method method = controller.getMethod("savePurchasePricing",
                cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPurchasePricingReqVO.class);
        assertArrayEquals(new String[]{"/purchase-pricing"}, method.getAnnotation(org.springframework.web.bind.annotation.PutMapping.class).value());
        assertTrue(method.getGenericReturnType().getTypeName().endsWith("CommonResult<java.lang.Boolean>"));
    }
    @Test void detailDefaultsToNoPricingPermission() throws Exception {
        Object detail = new cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskDetailRespVO();
        assertEquals(Boolean.FALSE, detail.getClass().getMethod("getCanPricePurchase").invoke(detail));
    }
}
