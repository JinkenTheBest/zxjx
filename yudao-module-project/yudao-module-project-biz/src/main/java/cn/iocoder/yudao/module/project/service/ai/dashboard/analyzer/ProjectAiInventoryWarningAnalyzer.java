package cn.iocoder.yudao.module.project.service.ai.dashboard.analyzer;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Calculates inventory warnings from an already permission-filtered snapshot.
 *
 * <p>This class deliberately has no mapper or write dependency. The caller is responsible for
 * loading the material and ledger rows through the existing tenant/data-permission pipeline;
 * this analyzer only turns those visible facts into deterministic findings.</p>
 */
public class ProjectAiInventoryWarningAnalyzer {

    private static final String RULE_ENGINE_MODEL_NAME = "rule-engine-v1";
    private static final int DECIMAL_SCALE = 4;

    public AnalysisResult analyze(ProjectMaterialDO material, List<ProjectStockLedgerDO> visibleLedgers,
                                  InventoryThresholds thresholds, LocalDateTime now) {
        if (material == null) {
            throw new IllegalArgumentException("material cannot be null");
        }
        if (thresholds == null) {
            throw new IllegalArgumentException("inventory thresholds cannot be null");
        }
        if (material.getTenantId() == null) {
            throw new IllegalArgumentException("material tenant scope cannot be null");
        }
        if (now == null) {
            throw new IllegalArgumentException("analysis time cannot be null");
        }

        List<ProjectStockLedgerDO> ledgers = visibleLedgers == null
                ? Collections.emptyList() : visibleLedgers;
        BigDecimal safeStock = decimal(material.getSafeStock());
        BigDecimal maxStock = decimal(material.getMaxStock());
        BigDecimal currentStock = decimal(material.getCurrentStock());
        BigDecimal availableStock = decimal(material.getAvailableStock());
        BigDecimal safeStockGap = positiveGap(safeStock, availableStock);
        BigDecimal maxStockGap = positiveGap(currentStock, maxStock);
        LocalDateTime backlogCutoff = now.minusDays(thresholds.backlogDaysThreshold.longValueExact());

        int recentOutboundCount = 0;
        BigDecimal recentOutboundQty = BigDecimal.ZERO.setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
        LocalDateTime latestOutboundTime = null;
        boolean hasOldLedger = false;
        List<Map<String, Object>> sources = new ArrayList<>();
        for (ProjectStockLedgerDO ledger : ledgers) {
            if (ledger == null) {
                continue;
            }
            if (!Objects.equals(material.getId(), ledger.getMaterialId())
                    || !Objects.equals(material.getTenantId(), ledger.getTenantId())) {
                continue;
            }
            sources.add(sourceOf(ledger));
            if (ledger.getCreateTime() != null && !ledger.getCreateTime().isAfter(backlogCutoff)) {
                hasOldLedger = true;
            }
            BigDecimal changeQty = decimal(ledger.getChangeQty());
            if (changeQty.compareTo(BigDecimal.ZERO) >= 0 || ledger.getCreateTime() == null) {
                continue;
            }
            if (ledger.getCreateTime().isAfter(backlogCutoff)) {
                recentOutboundCount++;
                recentOutboundQty = recentOutboundQty.add(changeQty.abs());
            }
            if (latestOutboundTime == null || ledger.getCreateTime().isAfter(latestOutboundTime)) {
                latestOutboundTime = ledger.getCreateTime();
            }
        }

        boolean shortage = availableStock.compareTo(BigDecimal.ZERO) <= 0;
        boolean belowSafeStock = safeStock.compareTo(BigDecimal.ZERO) > 0
                && availableStock.compareTo(safeStock) < 0;
        boolean maxStockExceeded = maxStock.compareTo(BigDecimal.ZERO) > 0
                && currentStock.compareTo(maxStock) > 0;
        boolean noRecentOutbound = hasOldLedger
                && (latestOutboundTime == null || !latestOutboundTime.isAfter(backlogCutoff));
        boolean backlog = currentStock.compareTo(BigDecimal.ZERO) > 0
                && (maxStockExceeded || noRecentOutbound);
        boolean frequentOutbound = new BigDecimal(recentOutboundCount)
                .compareTo(thresholds.frequentOutboundCountThreshold) >= 0;

        List<Map<String, Object>> findings = new ArrayList<>();
        if (shortage) {
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("availableStock", availableStock);
            evidence.put("currentStock", currentStock);
            addFinding(findings, "inventory_shortage", "high", "物料缺货",
                    "可用库存为零或负数。", evidence);
        }
        if (belowSafeStock) {
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("safeStock", safeStock);
            evidence.put("availableStock", availableStock);
            evidence.put("safeStockGap", safeStockGap);
            addFinding(findings, "inventory_low_stock", "high", "物料库存低于安全库存",
                    "可用库存低于配置的安全库存。", evidence);
        }
        if (backlog) {
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("currentStock", currentStock);
            evidence.put("maxStock", maxStock);
            evidence.put("maxStockGap", maxStockGap);
            evidence.put("backlogDaysThreshold", thresholds.backlogDaysThreshold);
            evidence.put("latestOutboundTime", latestOutboundTime);
            addFinding(findings, "inventory_backlog", "medium", "物料可能积压",
                    "现有库存大于零，且超过库存上限或在配置周期内未发生出库。",
                    evidence);
        }
        if (frequentOutbound) {
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("recentOutboundCount", recentOutboundCount);
            evidence.put("recentOutboundQty", recentOutboundQty);
            evidence.put("frequentOutboundCountThreshold", thresholds.frequentOutboundCountThreshold);
            addFinding(findings, "inventory_frequent_outbound", "medium", "物料近期出库频繁",
                    "近期出库流水次数达到配置的预警阈值。", evidence);
        }

        String riskLevel = shortage || belowSafeStock ? "high" : (backlog || frequentOutbound ? "medium" : "normal");
        BigDecimal riskScore = "high".equals(riskLevel) ? new BigDecimal("0.7800")
                : ("medium".equals(riskLevel) ? new BigDecimal("0.5000") : new BigDecimal("0.1000"));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("safeStock", safeStock);
        metrics.put("maxStock", maxStock);
        metrics.put("currentStock", currentStock);
        metrics.put("availableStock", availableStock);
        metrics.put("safeStockGap", safeStockGap);
        metrics.put("maxStockGap", maxStockGap);
        metrics.put("backlogDaysThreshold", thresholds.backlogDaysThreshold);
        metrics.put("frequentOutboundCountThreshold", thresholds.frequentOutboundCountThreshold);
        metrics.put("recentOutboundCount", recentOutboundCount);
        metrics.put("recentOutboundQty", recentOutboundQty);
        metrics.put("sourceCount", sources.size());

        List<String> suggestions = new ArrayList<>();
        if (shortage || belowSafeStock) {
            suggestions.add("审批新增物料需求前，请复核补货安排。");
        }
        if (backlog) {
            suggestions.add("请复核积压库存及库存上限设置。");
        }
        if (suggestions.isEmpty()) {
            suggestions.add("按当前规则未发现库存预警，请继续常规库存监控。");
        }

        Map<String, Object> appliedThresholds = new LinkedHashMap<>();
        appliedThresholds.put("backlogDaysThreshold", thresholds.backlogDaysThreshold);
        appliedThresholds.put("frequentOutboundCountThreshold", thresholds.frequentOutboundCountThreshold);
        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("riskLevel", riskLevel);
        resultJson.put("riskScore", riskScore);
        resultJson.put("summary", summary(material, riskLevel, availableStock, safeStock, recentOutboundCount));
        resultJson.put("metrics", metrics);
        resultJson.put("findings", findings);
        resultJson.put("suggestions", suggestions);
        resultJson.put("appliedThresholds", appliedThresholds);

        Map<String, Object> evidenceJson = new LinkedHashMap<>();
        evidenceJson.put("materialId", material.getId());
        evidenceJson.put("materialCode", material.getMaterialCode());
        evidenceJson.put("materialName", material.getMaterialName());
        evidenceJson.put("specModel", material.getSpecModel());
        evidenceJson.put("unit", material.getUnit());
        evidenceJson.put("metrics", metrics);
        evidenceJson.put("sources", sources);
        evidenceJson.put("appliedThresholds", appliedThresholds);
        return new AnalysisResult(riskLevel, riskScore, (String) resultJson.get("summary"), metrics,
                findings, suggestions, appliedThresholds, sources, resultJson, evidenceJson,
                RULE_ENGINE_MODEL_NAME);
    }

    private Map<String, Object> sourceOf(ProjectStockLedgerDO ledger) {
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("ledgerId", stringId(ledger.getId()));
        source.put("materialId", stringId(ledger.getMaterialId()));
        source.put("bizType", ledger.getBizType());
        source.put("bizId", stringId(ledger.getBizId()));
        source.put("changeQty", decimal(ledger.getChangeQty()));
        source.put("createTime", ledger.getCreateTime());
        return source;
    }

    private String stringId(Long value) {
        return value == null ? "" : String.valueOf(value);
    }

    private void addFinding(List<Map<String, Object>> findings, String type, String riskLevel,
                            String title, String description, Map<String, Object> evidence) {
        Map<String, Object> finding = new LinkedHashMap<>();
        finding.put("type", type);
        finding.put("riskLevel", riskLevel);
        finding.put("title", title);
        finding.put("description", description);
        finding.put("evidence", evidence);
        findings.add(finding);
    }

    private String summary(ProjectMaterialDO material, String riskLevel, BigDecimal availableStock,
                           BigDecimal safeStock, int recentOutboundCount) {
        String riskText = "high".equals(riskLevel) ? "高风险" : "medium".equals(riskLevel) ? "中风险" : "正常";
        return "物料 " + value(material.getMaterialCode()) + " 库存风险：" + riskText
                + "。可用库存 " + availableStock.toPlainString()
                + "，安全库存 " + safeStock.toPlainString()
                + "，近期出库次数 " + recentOutboundCount + "。";
    }

    private BigDecimal positiveGap(BigDecimal upper, BigDecimal lower) {
        BigDecimal gap = upper.subtract(lower);
        return gap.compareTo(BigDecimal.ZERO) > 0 ? gap : BigDecimal.ZERO.setScale(upper.scale());
    }

    private BigDecimal decimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(DECIMAL_SCALE, RoundingMode.HALF_UP) : value;
    }

    private String value(String value) {
        return value == null ? "" : value;
    }

    public static final class InventoryThresholds {

        private final BigDecimal backlogDaysThreshold;
        private final BigDecimal frequentOutboundCountThreshold;

        public InventoryThresholds(BigDecimal backlogDaysThreshold, BigDecimal frequentOutboundCountThreshold) {
            this.backlogDaysThreshold = positiveInteger(backlogDaysThreshold, "backlogDaysThreshold");
            this.frequentOutboundCountThreshold = positiveInteger(frequentOutboundCountThreshold,
                    "frequentOutboundCountThreshold");
        }

        private static BigDecimal positiveInteger(BigDecimal value, String name) {
            if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException(name + " must be positive");
            }
            try {
                value.longValueExact();
            } catch (ArithmeticException ex) {
                throw new IllegalArgumentException(name + " must be an integer", ex);
            }
            return value.setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
        }

    }

    public static final class AnalysisResult {

        private final String riskLevel;
        private final BigDecimal riskScore;
        private final String summary;
        private final Map<String, Object> metrics;
        private final List<Map<String, Object>> findings;
        private final List<String> suggestions;
        private final Map<String, Object> appliedThresholds;
        private final List<Map<String, Object>> sources;
        private final Map<String, Object> resultJson;
        private final Map<String, Object> evidenceJson;
        private final String modelName;

        private AnalysisResult(String riskLevel, BigDecimal riskScore, String summary,
                               Map<String, Object> metrics, List<Map<String, Object>> findings,
                               List<String> suggestions, Map<String, Object> appliedThresholds,
                               List<Map<String, Object>> sources, Map<String, Object> resultJson,
                               Map<String, Object> evidenceJson, String modelName) {
            this.riskLevel = riskLevel;
            this.riskScore = riskScore;
            this.summary = summary;
            this.metrics = Collections.unmodifiableMap(metrics);
            this.findings = Collections.unmodifiableList(findings);
            this.suggestions = Collections.unmodifiableList(suggestions);
            this.appliedThresholds = Collections.unmodifiableMap(appliedThresholds);
            this.sources = Collections.unmodifiableList(sources);
            this.resultJson = Collections.unmodifiableMap(resultJson);
            this.evidenceJson = Collections.unmodifiableMap(evidenceJson);
            this.modelName = modelName;
        }

        public String getRiskLevel() { return riskLevel; }
        public BigDecimal getRiskScore() { return riskScore; }
        public String getSummary() { return summary; }
        public Map<String, Object> getMetrics() { return metrics; }
        public List<Map<String, Object>> getFindings() { return findings; }
        public List<String> getSuggestions() { return suggestions; }
        public Map<String, Object> getAppliedThresholds() { return appliedThresholds; }
        public List<Map<String, Object>> getSources() { return sources; }
        public Map<String, Object> getResultJson() { return resultJson; }
        public Map<String, Object> getEvidenceJson() { return evidenceJson; }
        public String getModelName() { return modelName; }

    }

}
