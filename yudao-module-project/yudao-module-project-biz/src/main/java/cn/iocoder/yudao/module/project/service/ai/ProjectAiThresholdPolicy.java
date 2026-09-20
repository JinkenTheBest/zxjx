package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves the existing AI threshold rules without changing their defaults or validation semantics.
 */
class ProjectAiThresholdPolicy {

    private static final String BIZ_TYPE_PROJECT = "project";
    private static final String BIZ_TYPE_COST_APPLY = "cost_apply";
    private static final String BIZ_TYPE_MATERIAL_REQUISITION = "material_requisition";
    private static final String BIZ_TYPE_INVENTORY = "inventory";
    private static final String PROJECT_RULE_ANALYSIS_TYPE = "project_risk";
    private static final String COST_APPLY_RULE_ANALYSIS_TYPE = "cost_apply_risk";
    private static final String MATERIAL_REQUISITION_RULE_ANALYSIS_TYPE = "material_requisition_risk";
    private static final String INVENTORY_RULE_ANALYSIS_TYPE = "inventory_warning";
    private static final String RULE_TYPE_THRESHOLD = "threshold";
    private static final BigDecimal COST_RATE_MEDIUM_THRESHOLD = new BigDecimal("0.8500");
    private static final BigDecimal COST_RATE_HIGH_THRESHOLD = new BigDecimal("0.9500");
    private static final BigDecimal COST_APPLY_AMOUNT_MEDIUM_THRESHOLD = new BigDecimal("0.0800");
    private static final BigDecimal COST_APPLY_AMOUNT_HIGH_THRESHOLD = new BigDecimal("0.1500");
    private static final BigDecimal MATERIAL_PRICE_MEDIUM_THRESHOLD = new BigDecimal("1.2000");
    private static final int FREQUENT_OUTBOUND_COUNT_THRESHOLD = 2;
    private static final BigDecimal PAYMENT_LAG_THRESHOLD = new BigDecimal("0.3000");
    private static final int RATE_SCALE = 4;

    CostApplyThresholds resolveCostApplyThresholds(ProjectAiRuleService projectAiRuleService) {
        BigDecimal applyAmountRateMediumThreshold = COST_APPLY_AMOUNT_MEDIUM_THRESHOLD;
        BigDecimal applyAmountRateHighThreshold = COST_APPLY_AMOUNT_HIGH_THRESHOLD;
        BigDecimal projectedCostRateHighThreshold = COST_RATE_HIGH_THRESHOLD;
        List<Map<String, Object>> appliedRules = new ArrayList<>();
        List<ProjectAiRuleDefDO> rules = emptyIfNull(projectAiRuleService.getEnabledRules(
                BIZ_TYPE_COST_APPLY, COST_APPLY_RULE_ANALYSIS_TYPE));
        for (ProjectAiRuleDefDO rule : rules) {
            Map<String, Object> appliedRule = buildRuleSnapshot(rule);
            if (!RULE_TYPE_THRESHOLD.equals(rule.getRuleType())) {
                appliedRule.put("applied", false);
                appliedRule.put("reason", "unsupportedRuleType");
                appliedRules.add(appliedRule);
                continue;
            }
            Map<String, Object> ruleConfig = rule.getRuleConfig();
            applyAmountRateMediumThreshold = readThreshold(rule, ruleConfig,
                    "applyAmountRateMediumThreshold", applyAmountRateMediumThreshold);
            applyAmountRateHighThreshold = readThreshold(rule, ruleConfig,
                    "applyAmountRateHighThreshold", applyAmountRateHighThreshold);
            projectedCostRateHighThreshold = readThreshold(rule, ruleConfig,
                    "projectedCostRateHighThreshold", projectedCostRateHighThreshold);
            appliedRule.put("applied", true);
            appliedRule.put("applyAmountRateMediumThreshold", applyAmountRateMediumThreshold);
            appliedRule.put("applyAmountRateHighThreshold", applyAmountRateHighThreshold);
            appliedRule.put("projectedCostRateHighThreshold", projectedCostRateHighThreshold);
            appliedRules.add(appliedRule);
        }
        return new CostApplyThresholds(applyAmountRateMediumThreshold, applyAmountRateHighThreshold,
                projectedCostRateHighThreshold, appliedRules);
    }

    MaterialRequisitionThresholds resolveMaterialRequisitionThresholds(
            ProjectAiRuleService projectAiRuleService) {
        BigDecimal referencePriceRateMediumThreshold = MATERIAL_PRICE_MEDIUM_THRESHOLD;
        List<Map<String, Object>> appliedRules = new ArrayList<>();
        List<ProjectAiRuleDefDO> rules = emptyIfNull(projectAiRuleService.getEnabledRules(
                BIZ_TYPE_MATERIAL_REQUISITION, MATERIAL_REQUISITION_RULE_ANALYSIS_TYPE));
        for (ProjectAiRuleDefDO rule : rules) {
            Map<String, Object> appliedRule = buildRuleSnapshot(rule);
            if (!RULE_TYPE_THRESHOLD.equals(rule.getRuleType())) {
                appliedRule.put("applied", false);
                appliedRule.put("reason", "unsupportedRuleType");
                appliedRules.add(appliedRule);
                continue;
            }
            Map<String, Object> ruleConfig = rule.getRuleConfig();
            referencePriceRateMediumThreshold = readThreshold(rule, ruleConfig,
                    "referencePriceRateMediumThreshold", referencePriceRateMediumThreshold);
            appliedRule.put("applied", true);
            appliedRule.put("referencePriceRateMediumThreshold", referencePriceRateMediumThreshold);
            appliedRules.add(appliedRule);
        }
        return new MaterialRequisitionThresholds(referencePriceRateMediumThreshold, appliedRules);
    }

    ProjectThresholds resolveProjectThresholds(ProjectAiRuleService projectAiRuleService) {
        BigDecimal totalCostRateMediumThreshold = COST_RATE_MEDIUM_THRESHOLD;
        BigDecimal totalCostRateHighThreshold = COST_RATE_HIGH_THRESHOLD;
        BigDecimal paymentLagThreshold = PAYMENT_LAG_THRESHOLD;
        List<Map<String, Object>> appliedRules = new ArrayList<>();
        List<ProjectAiRuleDefDO> rules = emptyIfNull(projectAiRuleService.getEnabledRules(
                BIZ_TYPE_PROJECT, PROJECT_RULE_ANALYSIS_TYPE));
        for (ProjectAiRuleDefDO rule : rules) {
            Map<String, Object> appliedRule = buildRuleSnapshot(rule);
            if (!RULE_TYPE_THRESHOLD.equals(rule.getRuleType())) {
                appliedRule.put("applied", false);
                appliedRule.put("reason", "unsupportedRuleType");
                appliedRules.add(appliedRule);
                continue;
            }
            Map<String, Object> ruleConfig = rule.getRuleConfig();
            totalCostRateMediumThreshold = readThreshold(rule, ruleConfig,
                    "totalCostRateMediumThreshold", totalCostRateMediumThreshold);
            totalCostRateHighThreshold = readThreshold(rule, ruleConfig,
                    "totalCostRateHighThreshold", totalCostRateHighThreshold);
            paymentLagThreshold = readThreshold(rule, ruleConfig,
                    "paymentLagThreshold", paymentLagThreshold);
            appliedRule.put("applied", true);
            appliedRule.put("totalCostRateMediumThreshold", totalCostRateMediumThreshold);
            appliedRule.put("totalCostRateHighThreshold", totalCostRateHighThreshold);
            appliedRule.put("paymentLagThreshold", paymentLagThreshold);
            appliedRules.add(appliedRule);
        }
        return new ProjectThresholds(totalCostRateMediumThreshold, totalCostRateHighThreshold,
                paymentLagThreshold, appliedRules);
    }

    InventoryThresholds resolveInventoryThresholds(ProjectAiRuleService projectAiRuleService) {
        BigDecimal frequentOutboundCountThreshold = new BigDecimal(FREQUENT_OUTBOUND_COUNT_THRESHOLD)
                .setScale(RATE_SCALE, RoundingMode.HALF_UP);
        List<Map<String, Object>> appliedRules = new ArrayList<>();
        List<ProjectAiRuleDefDO> rules = emptyIfNull(projectAiRuleService.getEnabledRules(
                BIZ_TYPE_INVENTORY, INVENTORY_RULE_ANALYSIS_TYPE));
        for (ProjectAiRuleDefDO rule : rules) {
            Map<String, Object> appliedRule = buildRuleSnapshot(rule);
            if (!RULE_TYPE_THRESHOLD.equals(rule.getRuleType())) {
                appliedRule.put("applied", false);
                appliedRule.put("reason", "unsupportedRuleType");
                appliedRules.add(appliedRule);
                continue;
            }
            Map<String, Object> ruleConfig = rule.getRuleConfig();
            frequentOutboundCountThreshold = readPositiveThreshold(rule, ruleConfig,
                    "frequentOutboundCountThreshold", frequentOutboundCountThreshold);
            appliedRule.put("applied", true);
            appliedRule.put("frequentOutboundCountThreshold", frequentOutboundCountThreshold);
            appliedRules.add(appliedRule);
        }
        return new InventoryThresholds(frequentOutboundCountThreshold, appliedRules);
    }

    private Map<String, Object> buildRuleSnapshot(ProjectAiRuleDefDO rule) {
        Map<String, Object> appliedRule = new LinkedHashMap<>();
        appliedRule.put("ruleCode", rule.getRuleCode());
        appliedRule.put("ruleName", rule.getRuleName());
        appliedRule.put("ruleType", rule.getRuleType());
        return appliedRule;
    }

    private BigDecimal readThreshold(ProjectAiRuleDefDO rule, Map<String, Object> ruleConfig,
                                     String key, BigDecimal defaultValue) {
        if (ruleConfig == null || !ruleConfig.containsKey(key) || ruleConfig.get(key) == null) {
            return defaultValue;
        }
        Object value = ruleConfig.get(key);
        try {
            BigDecimal threshold = value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString());
            if (threshold.compareTo(BigDecimal.ZERO) < 0) {
                throw new NumberFormatException("threshold must be non-negative");
            }
            return threshold.setScale(RATE_SCALE, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid AI threshold rule config: "
                    + defaultString(rule.getRuleCode()) + "." + key, ex);
        }
    }

    private BigDecimal readPositiveThreshold(ProjectAiRuleDefDO rule, Map<String, Object> ruleConfig,
                                              String key, BigDecimal defaultValue) {
        BigDecimal threshold = readThreshold(rule, ruleConfig, key, defaultValue);
        if (threshold.compareTo(BigDecimal.ZERO) <= 0
                || threshold.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Invalid AI threshold rule config: "
                    + defaultString(rule.getRuleCode()) + "." + key);
        }
        return threshold;
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
    }

    private <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }

    static final class CostApplyThresholds {

        final BigDecimal applyAmountRateMediumThreshold;
        final BigDecimal applyAmountRateHighThreshold;
        final BigDecimal projectedCostRateHighThreshold;
        final List<Map<String, Object>> appliedRules;

        private CostApplyThresholds(BigDecimal applyAmountRateMediumThreshold,
                                    BigDecimal applyAmountRateHighThreshold,
                                    BigDecimal projectedCostRateHighThreshold,
                                    List<Map<String, Object>> appliedRules) {
            this.applyAmountRateMediumThreshold = applyAmountRateMediumThreshold;
            this.applyAmountRateHighThreshold = applyAmountRateHighThreshold;
            this.projectedCostRateHighThreshold = projectedCostRateHighThreshold;
            this.appliedRules = appliedRules;
        }

    }

    static final class ProjectThresholds {

        final BigDecimal totalCostRateMediumThreshold;
        final BigDecimal totalCostRateHighThreshold;
        final BigDecimal paymentLagThreshold;
        final List<Map<String, Object>> appliedRules;

        private ProjectThresholds(BigDecimal totalCostRateMediumThreshold,
                                  BigDecimal totalCostRateHighThreshold,
                                  BigDecimal paymentLagThreshold,
                                  List<Map<String, Object>> appliedRules) {
            this.totalCostRateMediumThreshold = totalCostRateMediumThreshold;
            this.totalCostRateHighThreshold = totalCostRateHighThreshold;
            this.paymentLagThreshold = paymentLagThreshold;
            this.appliedRules = appliedRules;
        }

    }

    static final class MaterialRequisitionThresholds {

        final BigDecimal referencePriceRateMediumThreshold;
        final List<Map<String, Object>> appliedRules;

        private MaterialRequisitionThresholds(BigDecimal referencePriceRateMediumThreshold,
                                              List<Map<String, Object>> appliedRules) {
            this.referencePriceRateMediumThreshold = referencePriceRateMediumThreshold;
            this.appliedRules = appliedRules;
        }

    }

    static final class InventoryThresholds {

        final BigDecimal frequentOutboundCountThreshold;
        final List<Map<String, Object>> appliedRules;

        private InventoryThresholds(BigDecimal frequentOutboundCountThreshold,
                                    List<Map<String, Object>> appliedRules) {
            this.frequentOutboundCountThreshold = frequentOutboundCountThreshold;
            this.appliedRules = appliedRules;
        }

    }

}
