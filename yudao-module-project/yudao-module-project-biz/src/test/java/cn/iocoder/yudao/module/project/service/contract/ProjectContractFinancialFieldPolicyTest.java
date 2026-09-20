package cn.iocoder.yudao.module.project.service.contract;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_FINANCIAL_FIELD_FORBIDDEN;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ProjectContractFinancialFieldPolicyTest {

    private final ProjectContractFinancialFieldPolicy policy = new ProjectContractFinancialFieldPolicy();

    @ParameterizedTest
    @ValueSource(strings = {
            " CONTRACT_AMOUNT ",
            "ＴＯＴＡＬ＿ＣＯＳＴ＿ＡＭＯＵＮＴ",
            "received-amount",
            "profit.amount",
            "profit\trate",
            "cost_amount",
            "profit/rate",
            "profit:rate",
            "profit\u200Brate",
            "InCoMe_AmOuNt"
    })
    void testValidateFieldDefinition_rejectsEquivalentFinancialFieldCode(String fieldCode) {
        assertServiceException(
                () -> policy.validateFieldDefinition("project_contract", fieldCode, "custom_value"),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);
    }

    @Test
    void testValidateFieldDefinition_rejectsEquivalentPhysicalColumn() {
        assertServiceException(
                () -> policy.validateFieldDefinition("project_contract", "ordinary_field", " profit-rate "),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);
    }

    @Test
    void testValidateCustomData_rejectsFinancialKeyInsideMapListAndArray() {
        Map<String, Object> nestedMap = new LinkedHashMap<>();
        nestedMap.put("ＰＲＯＦＩＴ－ＡＭＯＵＮＴ", 1);
        Object[] nestedArray = {nestedMap};
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("ordinary", Arrays.asList("value", nestedArray));

        assertServiceException(() -> policy.validateCustomData("project_contract", customData),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);
    }

    @Test
    void testValidateCustomData_rejectsFinancialKeyInsideSet() {
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("ordinary", Collections.singleton(
                Collections.singletonMap("cost:amount", 1)));

        assertServiceException(() -> policy.validateCustomData("project_contract", customData),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);
    }

    @Test
    void testPolicy_allowsOrdinaryFieldsAndNonContractObjects() {
        Map<String, Object> contractData = Collections.singletonMap("estimated_profit_amount", 1);
        Map<String, Object> otherObjectData = Collections.singletonMap("contract_amount", 1);

        assertDoesNotThrow(() -> policy.validateFieldDefinition(
                "project_contract", "estimated_profit_amount", "estimated_profit_amount"));
        assertDoesNotThrow(() -> policy.validateFieldDefinition(
                "project_contract", "xprofitrate", "xprofitrate"));
        assertDoesNotThrow(() -> policy.validateCustomData("project_contract", contractData));
        assertDoesNotThrow(() -> policy.validateFieldDefinition(
                "project_base", "contract_amount", "contract_amount"));
        assertDoesNotThrow(() -> policy.validateCustomData("project_base", otherObjectData));
    }

}
