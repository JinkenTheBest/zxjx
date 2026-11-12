package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanPurchaseItemVO;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.math.BigDecimal;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class ProjectPurchasePricingRulesTest {
    @ParameterizedTest @ValueSource(strings = {"0.00000001", "123456789.12345678"})
    void serializesPricesAsExactPlainStrings(String price) throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        ProjectPlanPurchaseItemVO item = item("1", price);
        com.fasterxml.jackson.databind.JsonNode node = mapper.readTree(mapper.writeValueAsString(item)).get("unitPrice");
        assertTrue(node.isTextual()); assertEquals(price, node.textValue());
        cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchasePlanItemRespVO inbound = new cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchasePlanItemRespVO();
        inbound.setUnitPrice(new BigDecimal(price));
        assertEquals(price, mapper.readTree(mapper.writeValueAsString(inbound)).get("unitPrice").textValue());
    }
    @Test void calculatesExactTotalWithoutRounding() {
        assertDoesNotThrow(() -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item("3", "1.23"), item("2", "0.01")), new BigDecimal("3.71")));
    }
    @Test void rejectsForgedPositiveTotal() {
        assertThrows(ServiceException.class, () -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item("3", "1.23")), new BigDecimal("1")));
    }
    @ParameterizedTest @ValueSource(strings = {"0", "-1", "0.125", "100000000000000"})
    void rejectsInvalidQuantity(String qty) {
        assertThrows(ServiceException.class, () -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item(qty, "1")), new BigDecimal("1")));
    }
    @Test void roundsOnlyAfterSummingEightDecimalLines() {
        assertDoesNotThrow(() -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item("1", "1.23456789"), item("1", "1.23456789"), item("1", "1.23456789")), new BigDecimal("3.70")));
        assertThrows(ServiceException.class, () -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item("1", "1.23456789"), item("1", "1.23456789"), item("1", "1.23456789")), new BigDecimal("3.69")));
    }
    @Test void keepsExactInboundLineAndAllowsTinyPositivePrice() {
        assertEquals(new BigDecimal("3.70370367"), ProjectPlanPurchaseItemService.lineAmount(new BigDecimal("3"), new BigDecimal("1.23456789")));
        assertDoesNotThrow(() -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item("1", "0.00000001")), new BigDecimal("0.00")));
    }
    @Test void halfUpAtFinalCent() {
        assertDoesNotThrow(() -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item("1", "0.0025"), item("1", "0.0025")), new BigDecimal("0.01")));
    }
    @ParameterizedTest @ValueSource(strings = {"0", "-1", "1.234567891", "10000000000000000"})
    void rejectsInvalidPrice(String price) {
        assertThrows(ServiceException.class, () -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item("1", price)), new BigDecimal(price)));
    }
    @Test void rejectsTotalOverflow() {
        assertThrows(ServiceException.class, () -> ProjectPlanPurchaseItemService.validatePricingComplete(
                Arrays.asList(item("2", "9999999999999999.99")), new BigDecimal("19999999999999999.98")));
    }
    private ProjectPlanPurchaseItemVO item(String qty, String price) {
        ProjectPlanPurchaseItemVO item = new ProjectPlanPurchaseItemVO();
        item.setQty(new BigDecimal(qty)); item.setUnitPrice(new BigDecimal(price)); return item;
    }
}
