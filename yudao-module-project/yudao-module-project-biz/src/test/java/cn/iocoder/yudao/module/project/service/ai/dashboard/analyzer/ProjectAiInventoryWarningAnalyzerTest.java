package cn.iocoder.yudao.module.project.service.ai.dashboard.analyzer;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectAiInventoryWarningAnalyzerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 8, 24, 12, 0);

    private final ProjectAiInventoryWarningAnalyzer analyzer = new ProjectAiInventoryWarningAnalyzer();

    @Test
    void analyze_marksShortageAndPreservesDecimalFactsWithoutWriteDependencies() {
        ProjectMaterialDO material = material("M-001", "-0.1250", "10.0000", "100.0000");
        ProjectStockLedgerDO visibleLedger = ledger(11L, "-1.2500", NOW.minusDays(2));

        ProjectAiInventoryWarningAnalyzer.AnalysisResult result = analyzer.analyze(
                material, Collections.singletonList(visibleLedger), thresholds("30", "2"), NOW);

        assertEquals("high", result.getRiskLevel());
        assertEquals(new BigDecimal("-0.1250"), result.getMetrics().get("availableStock"));
        assertEquals(new BigDecimal("10.1250"), result.getMetrics().get("safeStockGap"));
        assertTrue(types(result).contains("inventory_shortage"));
        assertTrue(types(result).contains("inventory_low_stock"));
        assertEquals(1, result.getSources().size());
        assertEquals("11", result.getSources().get(0).get("ledgerId"));
        assertFalse(result.getSources().get(0).containsKey("warehouseName"));
    }

    @Test
    void analyze_marksFrequentOutboundAtDecimalCountBoundary() {
        ProjectMaterialDO material = material("M-006", "20.0000", "10.0000", "100.0000");
        ProjectStockLedgerDO firstOutbound = ledger(21L, "-1.2500", NOW.minusDays(1));
        ProjectStockLedgerDO secondOutbound = ledger(22L, "-2.5000", NOW.minusDays(2));

        ProjectAiInventoryWarningAnalyzer.AnalysisResult result = analyzer.analyze(
                material, Arrays.asList(firstOutbound, secondOutbound), thresholds("30.0000", "2.0000"), NOW);

        assertEquals("medium", result.getRiskLevel());
        assertTrue(types(result).contains("inventory_frequent_outbound"));
        assertEquals(new BigDecimal("3.7500"), result.getMetrics().get("recentOutboundQty"));
        assertEquals("21", result.getSources().get(0).get("ledgerId"));
        assertEquals("101", result.getSources().get(0).get("materialId"));
        assertEquals("201", result.getSources().get(0).get("bizId"));
    }

    @Test
    void analyze_marksBacklogAtConfiguredNoOutboundBoundary() {
        ProjectMaterialDO material = material("M-002", "120.0000", "10.0000", "100.0000");
        ProjectStockLedgerDO oldOutbound = ledger(12L, "-3.0000", NOW.minusDays(30));

        ProjectAiInventoryWarningAnalyzer.AnalysisResult result = analyzer.analyze(
                material, Collections.singletonList(oldOutbound), thresholds("30", "2"), NOW);

        assertEquals("medium", result.getRiskLevel());
        assertTrue(types(result).contains("inventory_backlog"));
        assertEquals(new BigDecimal("20.0000"), result.getMetrics().get("maxStockGap"));
        assertEquals("30.0000", result.getAppliedThresholds().get("backlogDaysThreshold").toString());
    }

    @Test
    void analyze_keepsBoundaryNormalAndUsesOnlyCallerVisibleLedgers() {
        ProjectMaterialDO material = material("M-003", "100.0000", "10.0000", "100.0000");
        material.setTenantId(1L);
        ProjectStockLedgerDO recentInbound = ledger(13L, "5.0000", NOW.minusDays(1));
        recentInbound.setTenantId(1L);
        ProjectStockLedgerDO otherMaterialLedger = ledger(14L, "-99.0000", NOW.minusDays(1));
        otherMaterialLedger.setMaterialId(999L);
        ProjectStockLedgerDO otherTenantLedger = ledger(15L, "-99.0000", NOW.minusDays(1));
        otherTenantLedger.setTenantId(2L);
        ProjectStockLedgerDO unknownTenantLedger = ledger(16L, "-99.0000", NOW.minusDays(1));
        unknownTenantLedger.setTenantId(null);

        ProjectAiInventoryWarningAnalyzer.AnalysisResult result = analyzer.analyze(
                material, Arrays.asList(recentInbound, otherMaterialLedger, otherTenantLedger, unknownTenantLedger),
                thresholds("30", "2"), NOW);

        assertEquals("normal", result.getRiskLevel());
        assertTrue(types(result).isEmpty());
        assertEquals(1, result.getSources().size());
        assertEquals("13", result.getSources().get(0).get("ledgerId"));
        assertEquals(1, result.getMetrics().get("sourceCount"));
    }

    @Test
    void analyze_doesNotTreatMissingLedgerAsProofOfBacklog() {
        ProjectMaterialDO material = material("M-004", "20.0000", "10.0000", "100.0000");

        ProjectAiInventoryWarningAnalyzer.AnalysisResult result = analyzer.analyze(
                material, Collections.emptyList(), thresholds("30", "2"), NOW);

        assertEquals("normal", result.getRiskLevel());
        assertTrue(types(result).isEmpty());
        assertEquals(0, result.getMetrics().get("sourceCount"));
    }

    @Test
    void analyze_rejectsMaterialWithoutTenantScope() {
        ProjectMaterialDO material = material("M-005", "20.0000", "10.0000", "100.0000");
        material.setTenantId(null);

        assertThrows(IllegalArgumentException.class, () -> analyzer.analyze(
                material, Collections.emptyList(), thresholds("30", "2"), NOW));
    }

    private ProjectMaterialDO material(String code, String currentStock, String safeStock, String maxStock) {
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .id(101L)
                .materialCode(code)
                .materialName("Bearing")
                .specModel("6205")
                .unit("piece")
                .currentStock(new BigDecimal(currentStock))
                .availableStock(new BigDecimal(currentStock))
                .safeStock(new BigDecimal(safeStock))
                .maxStock(new BigDecimal(maxStock))
                .customData(Collections.singletonMap("secret", "must-not-leak"))
                .build();
        material.setTenantId(1L);
        return material;
    }

    private ProjectStockLedgerDO ledger(Long id, String changeQty, LocalDateTime createTime) {
        ProjectStockLedgerDO ledger = ProjectStockLedgerDO.builder()
                .id(id)
                .materialId(101L)
                .bizType("material_requisition")
                .bizId(201L)
                .warehouseName("private warehouse")
                .changeQty(new BigDecimal(changeQty))
                .beforeQty(new BigDecimal("10.0000"))
                .afterQty(new BigDecimal("8.7500"))
                .build();
        ledger.setCreateTime(createTime);
        ledger.setTenantId(1L);
        return ledger;
    }

    private ProjectAiInventoryWarningAnalyzer.InventoryThresholds thresholds(
            String backlogDays, String frequentOutboundCount) {
        return new ProjectAiInventoryWarningAnalyzer.InventoryThresholds(
                new BigDecimal(backlogDays), new BigDecimal(frequentOutboundCount));
    }

    @SuppressWarnings("unchecked")
    private java.util.List<String> types(ProjectAiInventoryWarningAnalyzer.AnalysisResult result) {
        return ((java.util.List<Map<String, Object>>) result.getFindings()).stream()
                .map(finding -> (String) finding.get("type"))
                .collect(java.util.stream.Collectors.toList());
    }

}
