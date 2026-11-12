package cn.iocoder.yudao.module.project.controller.admin.purchase;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundRespVO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class ProjectPurchaseInboundPriceDisplayTest {
    @Test
    void detailPriceKeepsEightDecimalsWithoutChangingAmount() throws Exception {
        ProjectPurchaseInboundRespVO.Item item = new ProjectPurchaseInboundRespVO.Item()
                .setUnitPrice(new BigDecimal("9999999999999999.12345678"))
                .setAmount(new BigDecimal("6.25"));
        JsonNode json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(item));
        assertTrue(json.get("unitPrice").isTextual());
        assertEquals("9999999999999999.12345678", json.get("unitPrice").asText());
        assertEquals(new BigDecimal("6.25"), json.get("amount").decimalValue());
    }
}
