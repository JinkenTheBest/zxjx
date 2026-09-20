package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectAiProjectAnalysisAssemblerTest {

    @Test
    void assemble_preservesProjectMetricsFindingsEvidenceAndSummary() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(1001L).projectCode("PJ-001").projectName("Demo")
                .contractAmount(new BigDecimal("1000.00"))
                .receivedAmount(new BigDecimal("200.00"))
                .totalCostAmount(new BigDecimal("960.00"))
                .profitAmount(new BigDecimal("-10.00"))
                .profitRate(new BigDecimal("-0.0100"))
                .progressPercent(new BigDecimal("70.0000"))
                .build();

        ProjectAiProjectAnalysisAssembler assembler = new ProjectAiProjectAnalysisAssembler();
        ProjectAiRuleService ruleService = mock(ProjectAiRuleService.class);
        when(ruleService.getEnabledRules(anyString(), anyString())).thenReturn(java.util.Collections.emptyList());
        ProjectAiAnalysisCompleteReqVO output =
                assembler.assemble(project, new ProjectAiThresholdPolicy().resolveProjectThresholds(ruleService));

        assertEquals("high", output.getRiskLevel());
        assertEquals(new BigDecimal("0.9600"), output.getResultJson().get("metrics") instanceof java.util.Map
                ? ((java.util.Map<?, ?>) output.getResultJson().get("metrics")).get("totalCostRate") : null);
        assertEquals("PJ-001", output.getEvidenceJson().get("projectCode"));
        assertEquals(output.getSummary(), output.getResultJson().get("summary"));
    }
}
