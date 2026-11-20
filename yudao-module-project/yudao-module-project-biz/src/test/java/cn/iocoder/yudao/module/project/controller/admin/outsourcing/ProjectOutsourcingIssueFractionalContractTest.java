package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueItemReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueRespVO;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;

import java.lang.reflect.Method;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectOutsourcingIssueFractionalContractTest {

    @Test
    void fractionalIssueReadRequiresOrderQueryAndOneIssueWritePermission() throws Exception {
        Method method = ProjectOutsourcingIssueController.class.getMethod("getFractionalOrderItemIds", Long.class);
        assertEquals("/fractional-order-items", method.getAnnotation(GetMapping.class).value()[0]);
        String authorization = method.getAnnotation(PreAuthorize.class).value();
        Expression expression = new SpelExpressionParser().parseExpression(authorization);
        SecurityFrameworkService security = mock(SecurityFrameworkService.class);
        StandardEvaluationContext context = new StandardEvaluationContext();
        context.setBeanResolver((ctx, beanName) -> "ss".equals(beanName) ? security : null);
        when(security.hasPermission("project:outsourcing-order:query")).thenReturn(true, false, true);
        when(security.hasAnyPermissions("project:outsourcing-issue:create", "project:outsourcing-issue:update"))
                .thenReturn(false, true);

        assertFalse(expression.getValue(context, Boolean.class));
        assertFalse(expression.getValue(context, Boolean.class));
        assertTrue(expression.getValue(context, Boolean.class));
    }

    @Test
    void exactIssueQuantityRoundTripsWithoutChangingTheExistingNumericField() throws Exception {
        BigDecimal historicalQuantity = new BigDecimal("99999999999999.9999");
        ProjectOutsourcingIssueRespVO.Item item = new ProjectOutsourcingIssueRespVO.Item();
        item.setQuantity(historicalQuantity);
        ObjectMapper mapper = JsonUtils.getObjectMapper();
        JsonNode response = mapper.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .readTree(mapper.writeValueAsString(item));
        JsonNode numericQuantity = response.path("quantity");
        assertTrue(numericQuantity.isNumber());
        assertEquals(historicalQuantity, numericQuantity.decimalValue());
        JsonNode exactQuantity = response.path("quantityText");
        assertTrue(exactQuantity.isTextual());
        assertEquals(historicalQuantity.toPlainString(), exactQuantity.textValue());

        ProjectOutsourcingIssueItemReqVO request = mapper.treeToValue(
                mapper.createObjectNode().set("quantity", exactQuantity), ProjectOutsourcingIssueItemReqVO.class);
        assertEquals(historicalQuantity, request.getQuantity());
    }

}
