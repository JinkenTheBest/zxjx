package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileCostApplyCreateReqVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectMobileCostApplyRequestContractTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonUtils.getObjectMapper();
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void jsonStringsBindExactLongAndBigDecimalValues() throws Exception {
        ProjectMobileCostApplyCreateReqVO request = OBJECT_MAPPER.readValue(
                "{\"applyNo\":\"FE-P2-001\",\"projectId\":\"9007199254740993\","
                        + "\"costType\":\"transport\",\"amount\":\"0.10\",\"taxRate\":\"0.00000001\","
                        + "\"occurDate\":\"2026-08-13\"}", ProjectMobileCostApplyCreateReqVO.class);

        assertEquals(9007199254740993L, request.getProjectId());
        assertEquals(new BigDecimal("0.10"), request.getAmount());
        assertEquals(new BigDecimal("0.00000001"), request.getTaxRate());
        assertEquals(2, request.getAmount().scale());
        assertFalse(VALIDATOR.validate(request).stream().anyMatch(this::isProjectOrAmountViolation));
    }

    @Test
    void responseWritesAnEffectiveZeroAsAPlainDecimalAndPreservesGrossAmount() throws Exception {
        ProjectCostApplyRespVO response = new ProjectCostApplyRespVO();
        response.setAmount(new BigDecimal("0.01"));
        response.setTaxRate(new BigDecimal("13"));
        response.setNetAmount(new BigDecimal("0.00000000"));

        com.fasterxml.jackson.databind.JsonNode tree = OBJECT_MAPPER.readTree(
                OBJECT_MAPPER.writeValueAsString(response));

        assertEquals("0.01", tree.get("amount").textValue());
        assertEquals("13", tree.get("taxRate").textValue());
        assertEquals("0.00000000", tree.get("netAmount").textValue());
        assertEquals("0.00000000", tree.get("effectiveAmount").textValue());
    }

    @Test
    void plainJsonNumberBindsExactBigDecimalValue() throws Exception {
        ProjectMobileCostApplyCreateReqVO request = readRequest("0.10");

        assertEquals(new BigDecimal("0.10"), request.getAmount());
        assertEquals(2, request.getAmount().scale());
        assertFalse(VALIDATOR.validate(request).stream().anyMatch(this::isProjectOrAmountViolation));
    }

    @Test
    void scientificNotationJsonNumbersAreRejectedDuringJsonBinding() {
        assertAll(
                () -> assertInvalidJsonAmount("1e2"),
                () -> assertInvalidJsonAmount("1E2"));
    }

    @Test
    void scientificNotationJsonStringsAreRejectedDuringJsonBinding() {
        assertAll(
                () -> assertInvalidJsonAmount("\"1e2\""),
                () -> assertInvalidJsonAmount("\"1E2\""));
    }

    @Test
    void invalidProjectAndAmountValuesAreRejectedBeforeBusinessWrite() throws Exception {
        assertInvalid("projectId", "0", "0.10");
        assertInvalid("projectId", "-1", "0.10");
        assertInvalid("amount", "10", "0");
        assertInvalid("amount", "10", "-1");
        assertInvalid("amount", "10", "1.001");
        assertInvalid("amount", "10", "10000000000000000.00");
    }

    private void assertInvalid(String expectedField, String projectId, String amount) throws Exception {
        ProjectMobileCostApplyCreateReqVO request = OBJECT_MAPPER.readValue(
                "{\"applyNo\":\"FE-P2-001\",\"projectId\":\"" + projectId + "\","
                        + "\"costType\":\"transport\",\"amount\":\"" + amount + "\","
                        + "\"occurDate\":\"2026-08-13\"}", ProjectMobileCostApplyCreateReqVO.class);

        Set<ConstraintViolation<ProjectMobileCostApplyCreateReqVO>> violations = VALIDATOR.validate(request);
        assertTrue(violations.stream().anyMatch(violation ->
                expectedField.equals(violation.getPropertyPath().toString())));
    }

    private ProjectMobileCostApplyCreateReqVO readRequest(String amountJson) throws Exception {
        return OBJECT_MAPPER.readValue(
                "{\"applyNo\":\"FE-P2-001\",\"projectId\":\"10\","
                        + "\"costType\":\"transport\",\"amount\":" + amountJson + ","
                        + "\"occurDate\":\"2026-08-13\"}", ProjectMobileCostApplyCreateReqVO.class);
    }

    private void assertInvalidJsonAmount(String amountJson) {
        assertThrows(JsonProcessingException.class, () -> readRequest(amountJson));
    }

    private boolean isProjectOrAmountViolation(ConstraintViolation<ProjectMobileCostApplyCreateReqVO> violation) {
        String path = violation.getPropertyPath().toString();
        return "projectId".equals(path) || "amount".equals(path);
    }
}
