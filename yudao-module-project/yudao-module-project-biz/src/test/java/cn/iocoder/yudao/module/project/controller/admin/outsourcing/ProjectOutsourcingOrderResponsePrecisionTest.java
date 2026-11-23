package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderItemReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderRespVO;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectOutsourcingOrderResponsePrecisionTest {

    @Test
    void plannedQuantityRoundTripsAsAnExactJsonString() throws Exception {
        BigDecimal historicalQuantity = new BigDecimal("99999999999999.9999");
        ProjectOutsourcingOrderRespVO.Item item = new ProjectOutsourcingOrderRespVO.Item();
        item.setPlannedQuantity(historicalQuantity);
        ProjectOutsourcingOrderRespVO response = new ProjectOutsourcingOrderRespVO();
        response.setItems(Collections.singletonList(item));

        ObjectMapper mapper = JsonUtils.getObjectMapper();
        JsonNode quantity = mapper.readTree(mapper.writeValueAsString(response)).at("/items/0/plannedQuantity");
        assertTrue(quantity.isTextual(), "plannedQuantity must survive JavaScript JSON parsing");
        assertEquals(historicalQuantity.toPlainString(), quantity.textValue());

        ObjectNode draftItem = mapper.createObjectNode().set("plannedQuantity", quantity);
        ProjectOutsourcingOrderItemReqVO request = mapper.treeToValue(draftItem, ProjectOutsourcingOrderItemReqVO.class);
        assertEquals(historicalQuantity, request.getPlannedQuantity());
    }

    @Test
    void referenceTaxRateAndNetUsePlainDecimalStrings() throws Exception {
        ProjectOutsourcingOrderRespVO.Item item = new ProjectOutsourcingOrderRespVO.Item();
        item.setTaxRate(new BigDecimal("0.00000001"));
        item.setNetUnitPrice(new BigDecimal("99999999999999.99000000"));

        ObjectMapper mapper = JsonUtils.getObjectMapper();
        JsonNode json = mapper.readTree(mapper.writeValueAsString(item));
        assertEquals("0.00000001", json.path("taxRate").textValue());
        assertEquals("99999999999999.99000000", json.path("netUnitPrice").textValue());
    }

    @Test
    void exactUnitPriceTextRoundTripsWithoutChangingTheExistingNumericField() throws Exception {
        BigDecimal historicalPrice = new BigDecimal("80000000000000.01");
        ProjectOutsourcingOrderRespVO.Item item = new ProjectOutsourcingOrderRespVO.Item();
        item.setTaxIncludedUnitPrice(historicalPrice);

        ObjectMapper mapper = JsonUtils.getObjectMapper();
        JsonNode response = mapper.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .readTree(mapper.writeValueAsString(item));
        JsonNode numericPrice = response.path("taxIncludedUnitPrice");
        assertTrue(numericPrice.isNumber());
        assertEquals(historicalPrice, numericPrice.decimalValue());
        JsonNode exactPrice = response.path("taxIncludedUnitPriceText");
        assertTrue(exactPrice.isTextual());
        assertEquals(historicalPrice.toPlainString(), exactPrice.textValue());

        ObjectNode draftItem = mapper.createObjectNode().set("taxIncludedUnitPrice", exactPrice);
        ProjectOutsourcingOrderItemReqVO request = mapper.treeToValue(draftItem, ProjectOutsourcingOrderItemReqVO.class);
        assertEquals(historicalPrice, request.getTaxIncludedUnitPrice());
    }

}
