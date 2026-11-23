package cn.iocoder.yudao.module.project.controller.admin.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectPlanApprovalAmountPrecisionTest {

    @Test
    void serializesNetAndEffectiveValuesAsPlainDecimalsAndKeepsAnEffectiveZero() {
        ProjectPlanApprovalRespVO approval = new ProjectPlanApprovalRespVO();
        approval.setAmount(new BigDecimal("9999999999999999.99"));
        approval.setBudget(new BigDecimal("9999999999999999.98"));
        approval.setTaxRate(new BigDecimal("0.00000001"));
        approval.setNetAmount(new BigDecimal("0.00000000"));

        JsonNode result = JsonUtils.parseTree(JsonUtils.toJsonString(approval));

        assertEquals("0.00000001", result.path("taxRate").textValue());
        assertEquals("0.00000000", result.path("effectiveAmount").textValue());
        assertEquals("9999999999999999.98", result.path("effectiveBudget").textValue());
    }

    @Test
    void serializesStoredAmountAndBudgetPreciselyWithoutChangingNumericFields() {
        ProjectPlanApprovalRespVO approval = new ProjectPlanApprovalRespVO();
        approval.setAmount(new BigDecimal("9999999999999999.99"));
        approval.setBudget(new BigDecimal("9999999999999999.98"));
        JsonNode maximum = JsonUtils.parseTree(JsonUtils.toJsonString(approval));

        approval.setAmount(new BigDecimal("0.00"));
        approval.setBudget(new BigDecimal("0.00"));
        JsonNode zero = JsonUtils.parseTree(JsonUtils.toJsonString(approval));

        JsonNode missing = JsonUtils.parseTree(JsonUtils.toJsonString(new ProjectPlanApprovalRespVO()));

        assertAll(
                () -> assertTrue(maximum.path("amount").isNumber()),
                () -> assertTrue(maximum.path("budget").isNumber()),
                () -> assertEquals("9999999999999999.99", maximum.path("amountText").textValue()),
                () -> assertEquals("9999999999999999.98", maximum.path("budgetText").textValue()),
                () -> assertTrue(zero.path("amount").isNumber()),
                () -> assertTrue(zero.path("budget").isNumber()),
                () -> assertEquals(0, zero.path("amount").decimalValue().compareTo(BigDecimal.ZERO)),
                () -> assertEquals(0, zero.path("budget").decimalValue().compareTo(BigDecimal.ZERO)),
                () -> assertEquals("0.00", zero.path("amountText").textValue()),
                () -> assertEquals("0.00", zero.path("budgetText").textValue()),
                () -> assertTrue(missing.path("amount").isNull() || missing.path("amount").isMissingNode()),
                () -> assertTrue(missing.path("budget").isNull() || missing.path("budget").isMissingNode()),
                () -> assertTrue(missing.path("amountText").isMissingNode()),
                () -> assertTrue(missing.path("budgetText").isMissingNode()));
    }
}
