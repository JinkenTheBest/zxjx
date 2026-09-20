package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectAiCostRiskAnalyzerTest {

    private static final Long TENANT_ID = 10L;

    @Test
    @SuppressWarnings("unchecked")
    void analyze_excludesLaborMoneyButKeepsHoursAndSourceDetails() {
        ProjectBaseDO project = project("1000.00");
        List<ProjectCostLedgerDO> ledgers = Arrays.asList(
                ledger(11L, "material_requisition", 101L, "material", "180.1234"),
                ledger(12L, "cost_apply", 102L, "transport", "119.8766"),
                ledger(13L, "work_report", 103L, "labor", "999.99"));
        List<ProjectCostApplyDO> applies = Collections.singletonList(
                costApply(102L, "CA-102", "transport", "200.0000"));
        List<ProjectWorkReportDO> reports = Arrays.asList(
                workReport(103L, "2.5000"), workReport(104L, "0.7500"));

        ProjectAiAnalysisCompleteReqVO output = analyze(project, ledgers, applies, reports);

        Map<String, Object> metrics = (Map<String, Object>) output.getResultJson().get("metrics");
        assertEquals(new BigDecimal("300.0000"), metrics.get("totalCostAmount"));
        assertEquals(new BigDecimal("0.0000"), metrics.get("laborAmount"));
        assertEquals(new BigDecimal("3.2500"), metrics.get("laborWorkHours"));
        assertEquals(new BigDecimal("700.0000"), metrics.get("profitAmount"));
        assertEquals(new BigDecimal("0.3000"), metrics.get("totalCostRate"));

        List<Map<String, Object>> sources = (List<Map<String, Object>>) output.getEvidenceJson().get("sources");
        assertEquals(3, sources.size());
        assertTrue(sources.stream().anyMatch(source -> "material_requisition".equals(source.get("sourceType"))
                && Long.valueOf(101L).equals(source.get("sourceId"))
                && new BigDecimal("180.1234").equals(source.get("amount"))));
        assertTrue(sources.stream().anyMatch(source -> "labor".equals(source.get("costType"))
                && new BigDecimal("0.0000").equals(source.get("amount"))
                && new BigDecimal("2.5000").equals(source.get("workHours"))));
        List<Map<String, Object>> expenseApplications =
                (List<Map<String, Object>>) output.getEvidenceJson().get("expenseApplications");
        assertEquals(1, expenseApplications.size());
        assertEquals(102L, expenseApplications.get(0).get("costApplyId"));
        assertEquals(new BigDecimal("200.0000"), expenseApplications.get(0).get("amount"));
        assertEquals("rule-engine-v1", output.getModelName());
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyze_treatsThresholdEqualityAsRiskAndKeepsDecimalPrecision() {
        ProjectBaseDO project = project("1000.00");
        List<ProjectCostLedgerDO> ledgers = Collections.singletonList(
                ledger(21L, "material_requisition", 201L, "material", "150.0000"));
        List<ProjectCostApplyDO> applies = Collections.singletonList(
                costApply(202L, "CA-202", "transport", "150.0000"));

        ProjectAiAnalysisCompleteReqVO output = analyze(project, ledgers, applies, Collections.emptyList());

        assertEquals("high", output.getRiskLevel());
        List<Map<String, Object>> findings = (List<Map<String, Object>>) output.getResultJson().get("findings");
        assertTrue(findings.stream().anyMatch(finding -> "material_cost_rate_high".equals(finding.get("type"))));
        assertTrue(findings.stream().anyMatch(finding -> "expense_amount_high".equals(finding.get("type"))));
        Map<String, Object> metrics = (Map<String, Object>) output.getResultJson().get("metrics");
        assertEquals(new BigDecimal("0.1500"), metrics.get("materialCostRate"));
    }

    @Test
    void analyze_rejectsMissingThresholdsAndTenantOrDataScopeViolations() {
        ProjectBaseDO project = project("1000.00");
        Thresholds thresholds = thresholds();
        ProjectCostLedgerDO crossProjectLedger = ledger(31L, "cost_apply", 301L,
                "transport", "10.00");
        crossProjectLedger.setProjectId(2L);

        assertThrows(IllegalArgumentException.class, () -> new ProjectAiCostRiskAnalyzer().analyze(
                TENANT_ID, project.getId(), project, Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), null, null));
        assertThrows(IllegalArgumentException.class, () -> new ProjectAiCostRiskAnalyzer().analyze(
                TENANT_ID, project.getId(), project, Collections.singletonList(crossProjectLedger),
                Collections.emptyList(), Collections.emptyList(), thresholds.project, thresholds.expense));
        assertThrows(IllegalArgumentException.class, () -> new ProjectAiCostRiskAnalyzer().analyze(
                TENANT_ID, 2L, project, Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), thresholds.project, thresholds.expense));
        assertThrows(IllegalArgumentException.class, () -> new ProjectAiCostRiskAnalyzer().analyze(
                null, project.getId(), project, Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), thresholds.project, thresholds.expense));

        ProjectCostLedgerDO crossTenantLedger = ledger(32L, "cost_apply", 302L,
                "transport", "10.00");
        crossTenantLedger.setTenantId(11L);
        assertThrows(IllegalArgumentException.class, () -> new ProjectAiCostRiskAnalyzer().analyze(
                TENANT_ID, project.getId(), project, Collections.singletonList(crossTenantLedger),
                Collections.emptyList(), Collections.emptyList(), thresholds.project, thresholds.expense));

        ProjectCostLedgerDO missingTenantLedger = ledger(33L, "cost_apply", 303L,
                "transport", "10.00");
        missingTenantLedger.setTenantId(null);
        assertThrows(IllegalArgumentException.class, () -> new ProjectAiCostRiskAnalyzer().analyze(
                TENANT_ID, project.getId(), project, Collections.singletonList(missingTenantLedger),
                Collections.emptyList(), Collections.emptyList(), thresholds.project, thresholds.expense));

        ProjectCostApplyDO missingTenantApply = costApply(304L, "CA-304", "transport", "10.00");
        missingTenantApply.setTenantId(null);
        assertThrows(IllegalArgumentException.class, () -> new ProjectAiCostRiskAnalyzer().analyze(
                TENANT_ID, project.getId(), project, Collections.emptyList(),
                Collections.singletonList(missingTenantApply), Collections.emptyList(),
                thresholds.project, thresholds.expense));

        ProjectWorkReportDO missingTenantReport = workReport(305L, "1.0000");
        missingTenantReport.setTenantId(null);
        assertThrows(IllegalArgumentException.class, () -> new ProjectAiCostRiskAnalyzer().analyze(
                TENANT_ID, project.getId(), project, Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(missingTenantReport), thresholds.project, thresholds.expense));
    }

    @Test
    void analyze_doesNotMutateBusinessInputs() {
        ProjectBaseDO project = project("1000.00");
        project.setTotalCostAmount(new BigDecimal("321.1234"));
        project.setProfitAmount(new BigDecimal("678.8766"));
        ProjectCostLedgerDO laborLedger = ledger(41L, "work_report", 401L,
                "labor", "999.9900");
        ProjectCostApplyDO apply = costApply(402L, "CA-402", "transport", "10.0000");
        apply.setAiRiskLevel("manual-review");
        ProjectWorkReportDO report = workReport(401L, "2.5000");

        analyze(project, Collections.singletonList(laborLedger), Collections.singletonList(apply),
                Collections.singletonList(report));

        assertEquals(new BigDecimal("321.1234"), project.getTotalCostAmount());
        assertEquals(new BigDecimal("678.8766"), project.getProfitAmount());
        assertEquals(new BigDecimal("999.9900"), laborLedger.getAmount());
        assertEquals("manual-review", apply.getAiRiskLevel());
        assertEquals(new BigDecimal("2.5000"), report.getWorkHours());
    }

    private ProjectAiAnalysisCompleteReqVO analyze(ProjectBaseDO project, List<ProjectCostLedgerDO> ledgers,
            List<ProjectCostApplyDO> applies, List<ProjectWorkReportDO> reports) {
        Thresholds thresholds = thresholds();
        return new ProjectAiCostRiskAnalyzer().analyze(TENANT_ID, project.getId(), project, ledgers, applies, reports,
                thresholds.project, thresholds.expense);
    }

    private Thresholds thresholds() {
        ProjectAiRuleService ruleService = mock(ProjectAiRuleService.class);
        when(ruleService.getEnabledRules(anyString(), anyString())).thenReturn(Collections.emptyList());
        ProjectAiThresholdPolicy policy = new ProjectAiThresholdPolicy();
        return new Thresholds(policy.resolveProjectThresholds(ruleService),
                policy.resolveCostApplyThresholds(ruleService));
    }

    private static final class Thresholds {

        private final ProjectAiThresholdPolicy.ProjectThresholds project;
        private final ProjectAiThresholdPolicy.CostApplyThresholds expense;

        private Thresholds(ProjectAiThresholdPolicy.ProjectThresholds project,
                ProjectAiThresholdPolicy.CostApplyThresholds expense) {
            this.project = project;
            this.expense = expense;
        }

    }

    private ProjectBaseDO project(String contractAmount) {
        ProjectBaseDO project = ProjectBaseDO.builder().id(1L).projectCode("PJ-001").projectName("Demo")
                .contractAmount(new BigDecimal(contractAmount)).build();
        project.setTenantId(TENANT_ID);
        return project;
    }

    private ProjectCostLedgerDO ledger(Long id, String sourceType, Long sourceId, String costType, String amount) {
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder().id(id).projectId(1L)
                .sourceType(sourceType).sourceId(sourceId)
                .costType(costType).amount(new BigDecimal(amount)).build();
        ledger.setTenantId(TENANT_ID);
        return ledger;
    }

    private ProjectCostApplyDO costApply(Long id, String applyNo, String costType, String amount) {
        ProjectCostApplyDO apply = ProjectCostApplyDO.builder().id(id).projectId(1L).applyNo(applyNo)
                .amount(new BigDecimal(amount)).costType(costType).build();
        apply.setTenantId(TENANT_ID);
        return apply;
    }

    private ProjectWorkReportDO workReport(Long id, String workHours) {
        ProjectWorkReportDO report = ProjectWorkReportDO.builder().id(id).projectId(1L)
                .workHours(new BigDecimal(workHours)).build();
        report.setTenantId(TENANT_ID);
        return report;
    }
}
