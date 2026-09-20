package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

class ProjectAiThresholdPolicyTest extends BaseMockitoUnitTest {

    private final ProjectAiThresholdPolicy thresholdPolicy = new ProjectAiThresholdPolicy();

    @Mock
    private ProjectAiRuleService projectAiRuleService;

    @Test
    void resolveProjectThresholds_appliesConfiguredThresholdsAndRecordsRule() {
        Map<String, Object> ruleConfig = new HashMap<>();
        ruleConfig.put("totalCostRateMediumThreshold", "0.7000");
        ruleConfig.put("totalCostRateHighThreshold", "0.9000");
        ruleConfig.put("paymentLagThreshold", "0.2000");
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .ruleCode("project-risk")
                .ruleName("Project risk")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .build();
        when(projectAiRuleService.getEnabledRules("project", "project_risk"))
                .thenReturn(Collections.singletonList(rule));

        ProjectAiThresholdPolicy.ProjectThresholds thresholds =
                thresholdPolicy.resolveProjectThresholds(projectAiRuleService);

        assertEquals("0.7000", thresholds.totalCostRateMediumThreshold.toPlainString());
        assertEquals("0.9000", thresholds.totalCostRateHighThreshold.toPlainString());
        assertEquals("0.2000", thresholds.paymentLagThreshold.toPlainString());
        assertEquals("0.9000", thresholds.appliedRules.get(0).get("totalCostRateHighThreshold").toString());
    }

    @Test
    void resolveInventoryThresholds_rejectsZeroPositiveThreshold() {
        Map<String, Object> ruleConfig = new HashMap<>();
        ruleConfig.put("frequentOutboundCountThreshold", "0");
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .ruleCode("inventory-outbound-zero")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .build();
        when(projectAiRuleService.getEnabledRules("inventory", "inventory_warning"))
                .thenReturn(Collections.singletonList(rule));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> thresholdPolicy.resolveInventoryThresholds(projectAiRuleService));

        assertEquals("Invalid AI threshold rule config: inventory-outbound-zero.frequentOutboundCountThreshold",
                exception.getMessage());
    }

    @Test
    void resolveInventoryThresholds_rejectsFractionalCountThreshold() {
        Map<String, Object> ruleConfig = new HashMap<>();
        ruleConfig.put("frequentOutboundCountThreshold", "2.5");
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .ruleCode("inventory-outbound-fractional")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .build();
        when(projectAiRuleService.getEnabledRules("inventory", "inventory_warning"))
                .thenReturn(Collections.singletonList(rule));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> thresholdPolicy.resolveInventoryThresholds(projectAiRuleService));

        assertEquals("Invalid AI threshold rule config: inventory-outbound-fractional.frequentOutboundCountThreshold",
                exception.getMessage());
    }

}
