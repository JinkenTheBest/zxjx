package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectAiCostApplyAnalysisAssemblerTest {

    @Test
    @SuppressWarnings("unchecked")
    void assemble_preservesCostApplyMetricsFindingsEvidenceAndSummary() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(2001L)
                .applyNo("CA-001")
                .costType("outsourcing")
                .amount(new BigDecimal("200.00"))
                .approvalStatus("draft")
                .build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(1001L)
                .projectCode("PJ-001")
                .projectName("Demo")
                .contractAmount(new BigDecimal("1000.00"))
                .totalCostAmount(new BigDecimal("850.00"))
                .build();

        ProjectAiRuleService ruleService = mock(ProjectAiRuleService.class);
        when(ruleService.getEnabledRules(anyString(), anyString())).thenReturn(Collections.emptyList());
        ProjectAiAnalysisCompleteReqVO output = new ProjectAiCostApplyAnalysisAssembler().assemble(
                costApply, project, new ProjectAiThresholdPolicy().resolveCostApplyThresholds(ruleService));

        assertEquals("high", output.getRiskLevel());
        Map<String, Object> metrics = (Map<String, Object>) output.getResultJson().get("metrics");
        assertEquals(new BigDecimal("200.00"), metrics.get("applyAmount"));
        assertEquals(new BigDecimal("150.00"), metrics.get("remainingBudget"));
        assertFalse(((java.util.List<Map<String, Object>>) output.getResultJson().get("findings")).isEmpty());
        assertEquals("CA-001", output.getEvidenceJson().get("applyNo"));
        assertEquals("PJ-001", output.getEvidenceJson().get("projectCode"));
        assertEquals(output.getSummary(), output.getResultJson().get("summary"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assemble_preservesZeroRateForNonPositiveContractAmount() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .amount(new BigDecimal("20.00"))
                .build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .contractAmount(new BigDecimal("-100.00"))
                .totalCostAmount(new BigDecimal("10.00"))
                .build();
        ProjectAiRuleService ruleService = mock(ProjectAiRuleService.class);
        when(ruleService.getEnabledRules(anyString(), anyString())).thenReturn(Collections.emptyList());

        ProjectAiAnalysisCompleteReqVO output = new ProjectAiCostApplyAnalysisAssembler().assemble(
                costApply, project, new ProjectAiThresholdPolicy().resolveCostApplyThresholds(ruleService));

        Map<String, Object> metrics = (Map<String, Object>) output.getResultJson().get("metrics");
        assertEquals(BigDecimal.ZERO.setScale(4), metrics.get("applyAmountRate"));
        assertEquals(BigDecimal.ZERO.setScale(4), metrics.get("projectedCostRate"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assemble_usesZeroDefaultsAndKeepsNormalOutputStable() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder().build();
        ProjectBaseDO project = ProjectBaseDO.builder().build();

        ProjectAiAnalysisCompleteReqVO output = assemble(costApply, project, Collections.emptyList());
        Map<String, Object> metrics = (Map<String, Object>) output.getResultJson().get("metrics");

        assertEquals(BigDecimal.ZERO, metrics.get("applyAmount"));
        assertEquals(BigDecimal.ZERO, metrics.get("contractAmount"));
        assertEquals(BigDecimal.ZERO, metrics.get("currentCostAmount"));
        assertEquals(BigDecimal.ZERO, metrics.get("remainingBudget"));
        assertEquals(BigDecimal.ZERO.setScale(4), metrics.get("applyAmountRate"));
        assertEquals(BigDecimal.ZERO, metrics.get("projectedCostAmount"));
        assertEquals(BigDecimal.ZERO.setScale(4), metrics.get("projectedCostRate"));
        assertEquals("normal", output.getRiskLevel());
        assertEquals(new BigDecimal("0.1000"), output.getResultJson().get("riskScore"));
        assertEquals(Collections.singletonList(
                "No deterministic amount exception detected; continue normal approval review."),
                output.getResultJson().get("suggestions"));
        assertEquals("Cost application  current risk is normal. Amount 0, amount rate 0.0000, "
                        + "projected cost rate 0.0000.", output.getSummary());
    }

    @Test
    @SuppressWarnings("unchecked")
    void assemble_emitsCompleteHighRiskMetricsFindingsSuggestionsSummaryAndEvidence() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(2001L).applyNo("CA-001").costType("outsourcing").amount(new BigDecimal("200.00"))
                .approvalStatus("draft").build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(1001L).projectCode("PJ-001").projectName("Demo")
                .contractAmount(new BigDecimal("1000.00"))
                .totalCostAmount(new BigDecimal("850.00")).build();
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .ruleCode("cost_apply_default").ruleName("Cost apply default")
                .ruleType("threshold").ruleConfig(Collections.emptyMap()).build();

        ProjectAiAnalysisCompleteReqVO output = assemble(costApply, project, Collections.singletonList(rule));
        Map<String, Object> resultJson = output.getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");
        Set<String> expectedMetricKeys = new LinkedHashSet<>(Arrays.asList(
                "applyAmount", "contractAmount", "currentCostAmount", "remainingBudget", "applyAmountRate",
                "projectedCostAmount", "projectedCostRate", "applyAmountRateMediumThreshold",
                "applyAmountRateHighThreshold", "projectedCostRateHighThreshold"));
        assertEquals(expectedMetricKeys, metrics.keySet());
        assertEquals(new BigDecimal("200.00"), metrics.get("applyAmount"));
        assertEquals(new BigDecimal("1000.00"), metrics.get("contractAmount"));
        assertEquals(new BigDecimal("850.00"), metrics.get("currentCostAmount"));
        assertEquals(new BigDecimal("150.00"), metrics.get("remainingBudget"));
        assertEquals(new BigDecimal("0.2000"), metrics.get("applyAmountRate"));
        assertEquals(new BigDecimal("1050.00"), metrics.get("projectedCostAmount"));
        assertEquals(new BigDecimal("1.0500"), metrics.get("projectedCostRate"));
        assertEquals(new BigDecimal("0.0800"), metrics.get("applyAmountRateMediumThreshold"));
        assertEquals(new BigDecimal("0.1500"), metrics.get("applyAmountRateHighThreshold"));
        assertEquals(new BigDecimal("0.9500"), metrics.get("projectedCostRateHighThreshold"));

        List<Map<String, Object>> findings = (List<Map<String, Object>>) resultJson.get("findings");
        assertEquals(Arrays.asList("cost_apply_exceeds_remaining_budget", "cost_apply_amount_high",
                "projected_cost_rate_high"), findingTypes(findings));
        assertEquals(Arrays.asList("high", "high", "high"), findingRiskLevels(findings));
        assertEquals("high", output.getRiskLevel());
        assertEquals(new BigDecimal("0.8200"), resultJson.get("riskScore"));
        assertEquals(Arrays.asList(
                "Review project budget before submitting or approving this cost application.",
                "Ask the applicant to provide supporting documents for the high amount.",
                "Confirm whether the project profit forecast needs to be revised."), resultJson.get("suggestions"));

        String expectedSummary = "Cost application CA-001 current risk is high. Amount 200.00, amount rate "
                + "0.2000, projected cost rate 1.0500.";
        assertEquals(expectedSummary, output.getSummary());
        assertEquals(expectedSummary, resultJson.get("summary"));
        assertEquals("rule-engine-v1", output.getModelName());

        Map<String, Object> evidence = output.getEvidenceJson();
        assertEquals(2001L, evidence.get("costApplyId"));
        assertEquals("CA-001", evidence.get("applyNo"));
        assertEquals("outsourcing", evidence.get("costType"));
        assertEquals("draft", evidence.get("approvalStatus"));
        assertEquals(1001L, evidence.get("projectId"));
        assertEquals("PJ-001", evidence.get("projectCode"));
        assertEquals("Demo", evidence.get("projectName"));
        for (String key : expectedMetricKeys) {
            assertEquals(metrics.get(key), evidence.get(key), "evidence metric: " + key);
        }
        assertFalse(( (List<?>) resultJson.get("appliedRules")).isEmpty());
        assertEquals(resultJson.get("appliedRules"), evidence.get("appliedRules"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assemble_keepsMediumBoundaryAndRiskPriorityDeterministic() {
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .applyNo("CA-MEDIUM").amount(new BigDecimal("80.00")).build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .contractAmount(new BigDecimal("1000.00")).totalCostAmount(new BigDecimal("100.00")).build();

        ProjectAiAnalysisCompleteReqVO output = assemble(costApply, project, Collections.emptyList());
        Map<String, Object> resultJson = output.getResultJson();
        List<Map<String, Object>> findings = (List<Map<String, Object>>) resultJson.get("findings");

        assertEquals("medium", output.getRiskLevel());
        assertEquals(new BigDecimal("0.5500"), resultJson.get("riskScore"));
        assertEquals(Collections.singletonList("cost_apply_amount_high"), findingTypes(findings));
        assertEquals(Collections.singletonList("medium"), findingRiskLevels(findings));
        assertEquals(Collections.singletonList(
                "Compare this expense with recent project cost changes before approval."),
                resultJson.get("suggestions"));
    }

    private ProjectAiAnalysisCompleteReqVO assemble(ProjectCostApplyDO costApply, ProjectBaseDO project,
            List<ProjectAiRuleDefDO> rules) {
        ProjectAiRuleService ruleService = mock(ProjectAiRuleService.class);
        when(ruleService.getEnabledRules(anyString(), anyString())).thenReturn(rules);
        return new ProjectAiCostApplyAnalysisAssembler().assemble(costApply, project,
                new ProjectAiThresholdPolicy().resolveCostApplyThresholds(ruleService));
    }

    private List<String> findingTypes(List<Map<String, Object>> findings) {
        List<String> types = new java.util.ArrayList<>();
        for (Map<String, Object> finding : findings) {
            types.add((String) finding.get("type"));
        }
        return types;
    }

    private List<String> findingRiskLevels(List<Map<String, Object>> findings) {
        List<String> riskLevels = new java.util.ArrayList<>();
        for (Map<String, Object> finding : findings) {
            riskLevels.add((String) finding.get("riskLevel"));
        }
        return riskLevels;
    }
}
