package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ProjectAiCostApplyAnalysisAssembler {

    private static final int RATE_SCALE = 4;
    private static final String RULE_ENGINE_MODEL_NAME = "rule-engine-v1";

    ProjectAiAnalysisCompleteReqVO assemble(ProjectCostApplyDO costApply, ProjectBaseDO project,
            ProjectAiThresholdPolicy.CostApplyThresholds thresholds) {
        BigDecimal applyAmount = defaultDecimal(costApply.getAmount());
        BigDecimal contractAmount = defaultDecimal(project.getContractAmount());
        BigDecimal currentCostAmount = defaultDecimal(project.getTotalCostAmount());
        BigDecimal remainingBudget = contractAmount.subtract(currentCostAmount);
        BigDecimal applyAmountRate = divideRate(applyAmount, contractAmount);
        BigDecimal projectedCostAmount = currentCostAmount.add(applyAmount);
        BigDecimal projectedCostRate = divideRate(projectedCostAmount, contractAmount);

        List<Map<String, Object>> findings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        boolean highRisk = false;
        boolean mediumRisk = false;

        if (applyAmount.compareTo(remainingBudget) > 0) {
            highRisk = true;
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("applyAmount", applyAmount);
            evidence.put("remainingBudget", remainingBudget);
            addFinding(findings, "cost_apply_exceeds_remaining_budget", "high",
                    "费用申请超出剩余预算",
                    "本次申请金额超过项目合同剩余预算。", evidence);
            suggestions.add("提交或审批本次费用申请前，请复核项目预算。");
        }
        if (applyAmountRate.compareTo(thresholds.applyAmountRateHighThreshold) >= 0) {
            highRisk = true;
            addCostApplyAmountFinding(findings, applyAmount, contractAmount, applyAmountRate, "high");
            suggestions.add("请申请人补充大额费用的相关凭证。");
        } else if (applyAmountRate.compareTo(thresholds.applyAmountRateMediumThreshold) >= 0) {
            mediumRisk = true;
            addCostApplyAmountFinding(findings, applyAmount, contractAmount, applyAmountRate, "medium");
            suggestions.add("审批前请结合近期项目成本变化核对本次费用。");
        }
        if (projectedCostRate.compareTo(thresholds.projectedCostRateHighThreshold) >= 0) {
            highRisk = true;
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("projectedCostAmount", projectedCostAmount);
            evidence.put("contractAmount", contractAmount);
            evidence.put("projectedCostRate", projectedCostRate);
            addFinding(findings, "projected_cost_rate_high", "high",
                    "预计项目成本占比偏高",
                    "本次申请将使项目总成本占比接近或达到高风险阈值。",
                    evidence);
            suggestions.add("请确认是否需要调整项目利润预测。");
        }
        if (suggestions.isEmpty()) {
            suggestions.add("按当前规则未发现金额异常，可继续常规审批审核。");
        }

        String riskLevel = highRisk ? "high" : (mediumRisk ? "medium" : "normal");
        BigDecimal riskScore = highRisk ? new BigDecimal("0.8200")
                : (mediumRisk ? new BigDecimal("0.5500") : new BigDecimal("0.1000"));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("applyAmount", applyAmount);
        metrics.put("contractAmount", contractAmount);
        metrics.put("currentCostAmount", currentCostAmount);
        metrics.put("remainingBudget", remainingBudget);
        metrics.put("applyAmountRate", applyAmountRate);
        metrics.put("projectedCostAmount", projectedCostAmount);
        metrics.put("projectedCostRate", projectedCostRate);
        metrics.put("applyAmountRateMediumThreshold", thresholds.applyAmountRateMediumThreshold);
        metrics.put("applyAmountRateHighThreshold", thresholds.applyAmountRateHighThreshold);
        metrics.put("projectedCostRateHighThreshold", thresholds.projectedCostRateHighThreshold);

        String summary = buildCostApplySummary(costApply, riskLevel, applyAmount, applyAmountRate,
                projectedCostRate);
        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("riskLevel", riskLevel);
        resultJson.put("riskScore", riskScore);
        resultJson.put("summary", summary);
        resultJson.put("metrics", metrics);
        resultJson.put("findings", findings);
        resultJson.put("suggestions", suggestions);
        resultJson.put("appliedRules", thresholds.appliedRules);
        Map<String, Object> evidenceJson = buildCostApplyEvidence(costApply, project, metrics);
        evidenceJson.put("appliedRules", thresholds.appliedRules);

        return new ProjectAiAnalysisCompleteReqVO()
                .setRiskLevel(riskLevel)
                .setSummary(summary)
                .setResultJson(resultJson)
                .setEvidenceJson(evidenceJson)
                .setModelName(RULE_ENGINE_MODEL_NAME);
    }

    private void addCostApplyAmountFinding(List<Map<String, Object>> findings, BigDecimal applyAmount,
            BigDecimal contractAmount, BigDecimal applyAmountRate, String riskLevel) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("applyAmount", applyAmount);
        evidence.put("contractAmount", contractAmount);
        evidence.put("applyAmountRate", applyAmountRate);
        addFinding(findings, "cost_apply_amount_high", riskLevel, "费用申请金额偏高",
                "本次申请金额占项目合同金额的比例偏高。", evidence);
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

    private Map<String, Object> buildCostApplyEvidence(ProjectCostApplyDO costApply, ProjectBaseDO project,
            Map<String, Object> metrics) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("costApplyId", costApply.getId());
        evidence.put("applyNo", costApply.getApplyNo());
        evidence.put("costType", costApply.getCostType());
        evidence.put("approvalStatus", costApply.getApprovalStatus());
        evidence.put("projectId", project.getId());
        evidence.put("projectCode", project.getProjectCode());
        evidence.put("projectName", project.getProjectName());
        evidence.putAll(metrics);
        return evidence;
    }

    private String buildCostApplySummary(ProjectCostApplyDO costApply, String riskLevel, BigDecimal applyAmount,
            BigDecimal applyAmountRate, BigDecimal projectedCostRate) {
        String riskText = "high".equals(riskLevel) ? "高风险" : "medium".equals(riskLevel) ? "中风险" : "正常";
        return "费用申请 " + defaultString(costApply.getApplyNo()) + " 当前风险：" + riskText
                + "。申请金额 " + applyAmount.toPlainString() + "，申请金额占比 "
                + applyAmountRate.toPlainString() + "，预计成本占比 "
                + projectedCostRate.toPlainString() + "。";
    }

    private BigDecimal divideRate(BigDecimal dividend, BigDecimal divisor) {
        if (divisor == null || divisor.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO.setScale(RATE_SCALE);
        return defaultDecimal(dividend).divide(divisor, RATE_SCALE, java.math.RoundingMode.HALF_UP);
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
    }
}
