package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectAiMaterialRequisitionAnalysisAssemblerTest {

    @Test
    @SuppressWarnings("unchecked")
    void assemble_preservesNullAndEmptyMaterialFacts() {
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder().build();
        ProjectBaseDO project = ProjectBaseDO.builder().build();

        ProjectAiAnalysisCompleteReqVO output = assemble(requisition, project, Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());
        Map<String, Object> resultJson = output.getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");

        assertEquals(new LinkedHashSet<>(Arrays.asList("itemCount", "totalQty", "totalAmount",
                "shortageItemCount", "overReferencePriceItemCount", "referencePriceRateMediumThreshold")),
                metrics.keySet());
        assertEquals(0, metrics.get("itemCount"));
        assertEquals(BigDecimal.ZERO, metrics.get("totalQty"));
        assertEquals(BigDecimal.ZERO.setScale(2), metrics.get("totalAmount"));
        assertEquals(0, metrics.get("shortageItemCount"));
        assertEquals(0, metrics.get("overReferencePriceItemCount"));
        assertEquals(new BigDecimal("1.2000"), metrics.get("referencePriceRateMediumThreshold"));
        assertEquals("normal", output.getRiskLevel());
        assertEquals(new BigDecimal("0.1000"), resultJson.get("riskScore"));
        assertEquals(Collections.singletonList(
                "No deterministic stock or reference-price exception detected; continue normal review."),
                resultJson.get("suggestions"));
        assertEquals("Material requisition  current risk is normal. Items 0, total amount 0.00, "
                        + "shortage items 0, over-reference-price items 0.", output.getSummary());
        assertEquals("rule-engine-v1", output.getModelName());
        assertEquals(output.getSummary(), resultJson.get("summary"));
        assertEquals(Collections.emptyList(), resultJson.get("findings"));
        assertEquals(Collections.emptyList(), output.getEvidenceJson().get("items"));
        assertEquals(resultJson.get("appliedRules"), output.getEvidenceJson().get("appliedRules"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assemble_preservesItemDefaultsEvidenceAndHighRiskOrder() {
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(3001L).requisitionNo("MR-001").approvalStatus("draft").build();
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(1001L).projectCode("PJ-001").projectName("Pump Station Repair").build();
        ProjectMaterialRequisitionItemDO first = ProjectMaterialRequisitionItemDO.builder()
                .id(1L).materialId(5001L).qty(new BigDecimal("12.0000")).unitPrice(null).amount(null).build();
        ProjectMaterialRequisitionItemDO second = ProjectMaterialRequisitionItemDO.builder()
                .id(2L).materialId(5002L).qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("130.00")).amount(new BigDecimal("260.00")).build();
        ProjectMaterialDO firstMaterial = ProjectMaterialDO.builder()
                .id(5001L).materialCode("M-001").materialName("Hydraulic Oil")
                .availableStock(new BigDecimal("5.0000")).referencePrice(new BigDecimal("10.00")).build();
        ProjectMaterialDO secondMaterial = ProjectMaterialDO.builder()
                .id(5002L).materialCode("M-002").materialName("Bearing")
                .availableStock(new BigDecimal("20.0000")).referencePrice(new BigDecimal("100.00")).build();
        List<ProjectMaterialDO> materials = Arrays.asList(firstMaterial, secondMaterial);

        ProjectAiAnalysisCompleteReqVO output = assemble(requisition, project, Arrays.asList(first, second),
                materials, Collections.emptyList());
        Map<String, Object> resultJson = output.getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");
        List<Map<String, Object>> itemEvidence = (List<Map<String, Object>>) output.getEvidenceJson().get("items");

        assertEquals(2, metrics.get("itemCount"));
        assertEquals(new BigDecimal("14.0000"), metrics.get("totalQty"));
        assertEquals(new BigDecimal("380.00"), metrics.get("totalAmount"));
        assertEquals(1, metrics.get("shortageItemCount"));
        assertEquals(1, metrics.get("overReferencePriceItemCount"));
        assertEquals(2, itemEvidence.size());
        assertEquals(new BigDecimal("10.00"), itemEvidence.get(0).get("unitPrice"));
        assertEquals(new BigDecimal("120.00"), itemEvidence.get(0).get("amount"));
        assertEquals(new BigDecimal("7.0000"), itemEvidence.get(0).get("shortageQty"));
        assertEquals(new BigDecimal("1.3000"), itemEvidence.get(1).get("referencePriceRate"));
        assertEquals(Arrays.asList("material_requisition_stock_shortage", "material_requisition_price_high"),
                findingTypes((List<Map<String, Object>>) resultJson.get("findings")));
        assertEquals("high", output.getRiskLevel());
        assertEquals(new BigDecimal("0.8000"), resultJson.get("riskScore"));
        assertEquals(Arrays.asList("Confirm available stock or arrange purchase before approval.",
                "Review quotation or supplier price before approval."), resultJson.get("suggestions"));
        assertEquals("Material requisition MR-001 current risk is high. Items 2, total amount 380.00, "
                        + "shortage items 1, over-reference-price items 1.", output.getSummary());
        assertEquals(3001L, output.getEvidenceJson().get("requisitionId"));
        assertEquals("MR-001", output.getEvidenceJson().get("requisitionNo"));
        assertEquals("draft", output.getEvidenceJson().get("approvalStatus"));
        assertEquals(1001L, output.getEvidenceJson().get("projectId"));
        assertEquals("PJ-001", output.getEvidenceJson().get("projectCode"));
        assertEquals("Pump Station Repair", output.getEvidenceJson().get("projectName"));
        assertEquals(resultJson.get("appliedRules"), output.getEvidenceJson().get("appliedRules"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assemble_keepsMediumRiskThresholdAndRulesStable() {
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .requisitionNo("MR-002").build();
        ProjectBaseDO project = ProjectBaseDO.builder().build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .id(3L).materialId(5003L).qty(new BigDecimal("3.0000"))
                .unitPrice(new BigDecimal("110.00")).amount(new BigDecimal("330.00")).build();
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .id(5003L).materialCode("M-003").materialName("Bearing")
                .availableStock(new BigDecimal("20.0000")).referencePrice(new BigDecimal("100.00")).build();
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .ruleCode("material_price_custom").ruleName("Custom material price threshold")
                .ruleType("threshold").ruleConfig(Collections.singletonMap("referencePriceRateMediumThreshold",
                        "1.0500")).build();

        ProjectAiAnalysisCompleteReqVO output = assemble(requisition, project,
                Collections.singletonList(item), Collections.singletonList(material),
                Collections.singletonList(rule));
        Map<String, Object> resultJson = output.getResultJson();
        Map<String, Object> metrics = (Map<String, Object>) resultJson.get("metrics");
        List<Map<String, Object>> findings = (List<Map<String, Object>>) resultJson.get("findings");
        List<Map<String, Object>> appliedRules = (List<Map<String, Object>>) resultJson.get("appliedRules");

        assertEquals("medium", output.getRiskLevel());
        assertEquals(new BigDecimal("0.5200"), resultJson.get("riskScore"));
        assertEquals(new BigDecimal("1.0500"), metrics.get("referencePriceRateMediumThreshold"));
        assertEquals(Collections.singletonList("material_requisition_price_high"), findingTypes(findings));
        assertEquals(Collections.singletonList("medium"), findingRiskLevels(findings));
        assertEquals(Collections.singletonList("Review quotation or supplier price before approval."),
                resultJson.get("suggestions"));
        assertEquals(1, appliedRules.size());
        assertEquals("material_price_custom", appliedRules.get(0).get("ruleCode"));
        assertEquals("1.0500", appliedRules.get(0).get("referencePriceRateMediumThreshold").toString());
        assertEquals(appliedRules, output.getEvidenceJson().get("appliedRules"));
    }

    private ProjectAiAnalysisCompleteReqVO assemble(ProjectMaterialRequisitionDO requisition,
            ProjectBaseDO project, List<ProjectMaterialRequisitionItemDO> items,
            List<ProjectMaterialDO> materials, List<ProjectAiRuleDefDO> rules) {
        ProjectAiRuleService ruleService = mock(ProjectAiRuleService.class);
        when(ruleService.getEnabledRules(anyString(), anyString())).thenReturn(rules);
        return new ProjectAiMaterialRequisitionAnalysisAssembler().assemble(requisition, project, items, materials,
                new ProjectAiThresholdPolicy().resolveMaterialRequisitionThresholds(ruleService));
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
