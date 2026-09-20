package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.project.ProjectProfitCalculator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ProjectAiProjectAnalysisAssembler {

    private static final BigDecimal PROGRESS_COMPLETE = new BigDecimal("100.0000");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final int RATE_SCALE = 4;
    private static final String RULE_ENGINE_MODEL_NAME = "rule-engine-v1";

    ProjectAiAnalysisCompleteReqVO assemble(ProjectBaseDO project,
            ProjectAiThresholdPolicy.ProjectThresholds thresholds) {
        BigDecimal contractAmount = defaultDecimal(project.getContractAmount());
        BigDecimal receivedAmount = defaultDecimal(project.getReceivedAmount());
        BigDecimal totalCostAmount = defaultDecimal(project.getTotalCostAmount());
        BigDecimal profitAmount = ProjectProfitCalculator.amount(receivedAmount, totalCostAmount);
        BigDecimal profitRate = ProjectProfitCalculator.rate(receivedAmount, profitAmount);
        BigDecimal progressPercent = scaleRate(project.getProgressPercent());
        BigDecimal totalCostRate = divideRate(totalCostAmount, contractAmount);
        BigDecimal receivedRate = divideRate(receivedAmount, contractAmount);
        BigDecimal progressRate = divideRate(progressPercent, ONE_HUNDRED);

        List<Map<String, Object>> findings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        boolean highRisk = false;
        boolean mediumRisk = false;
        if (profitAmount.compareTo(BigDecimal.ZERO) < 0 || profitRate.compareTo(BigDecimal.ZERO) < 0) {
            highRisk = true;
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("profitAmount", profitAmount);
            evidence.put("profitRate", profitRate);
            addFinding(findings, "project_profit_negative", "high", "项目利润为负",
                    "项目利润金额或利润率低于零。", evidence);
            suggestions.add("请复核最新成本台账，确认是否需要追加成本审批。");
        }
        if (totalCostRate.compareTo(thresholds.totalCostRateHighThreshold) >= 0) {
            highRisk = true;
            addCostRateFinding(findings, totalCostAmount, contractAmount, totalCostRate, "high");
            suggestions.add("新增费用前，请项目负责人说明成本变化原因。");
        } else if (totalCostRate.compareTo(thresholds.totalCostRateMediumThreshold) >= 0) {
            mediumRisk = true;
            addCostRateFinding(findings, totalCostAmount, contractAmount, totalCostRate, "medium");
            suggestions.add("审批新增材料或费用申请前，请核对剩余预算。");
        }
        if (isOverdue(project, LocalDate.now()) && progressPercent.compareTo(PROGRESS_COMPLETE) < 0) {
            highRisk = true;
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("planFinishDate", project.getPlanFinishDate());
            evidence.put("progressPercent", progressPercent);
            addFinding(findings, "project_overdue", "high", "项目已延期",
                    "计划完成日期已过，项目进度尚未完成。", evidence);
            suggestions.add("请确认调整后的完工计划，重点跟进受阻工序任务。");
        }
        if (progressRate.subtract(receivedRate).compareTo(thresholds.paymentLagThreshold) > 0) {
            mediumRisk = true;
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("progressRate", progressRate);
            evidence.put("receivedRate", receivedRate);
            addFinding(findings, "project_payment_lag", "medium", "回款进度滞后",
                    "项目进度明显高于回款比例。", evidence);
            suggestions.add("请与财务核对回款节点及客户付款情况。");
        }
        if (suggestions.isEmpty()) {
            suggestions.add("请持续跟进项目进度、成本及回款变化。");
        }

        String riskLevel = highRisk ? "high" : (mediumRisk ? "medium" : "normal");
        BigDecimal riskScore = highRisk ? new BigDecimal("0.8600")
                : (mediumRisk ? new BigDecimal("0.6000") : new BigDecimal("0.1000"));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("contractAmount", contractAmount);
        metrics.put("receivedAmount", receivedAmount);
        metrics.put("totalCostAmount", totalCostAmount);
        metrics.put("profitAmount", profitAmount);
        metrics.put("profitRate", profitRate);
        metrics.put("progressPercent", progressPercent);
        metrics.put("totalCostRate", totalCostRate);
        metrics.put("receivedRate", receivedRate);
        metrics.put("totalCostRateMediumThreshold", thresholds.totalCostRateMediumThreshold);
        metrics.put("totalCostRateHighThreshold", thresholds.totalCostRateHighThreshold);
        metrics.put("paymentLagThreshold", thresholds.paymentLagThreshold);

        String summary = buildProjectSummary(project, riskLevel, progressPercent, totalCostRate, receivedRate);
        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("riskLevel", riskLevel);
        resultJson.put("riskScore", riskScore);
        resultJson.put("summary", summary);
        resultJson.put("metrics", metrics);
        resultJson.put("findings", findings);
        resultJson.put("suggestions", suggestions);
        resultJson.put("appliedRules", thresholds.appliedRules);
        Map<String, Object> evidenceJson = buildProjectEvidence(project, metrics);
        evidenceJson.put("appliedRules", thresholds.appliedRules);
        return new ProjectAiAnalysisCompleteReqVO().setRiskLevel(riskLevel).setSummary(summary)
                .setResultJson(resultJson).setEvidenceJson(evidenceJson).setModelName(RULE_ENGINE_MODEL_NAME);
    }

    private void addCostRateFinding(List<Map<String, Object>> findings, BigDecimal totalCostAmount,
            BigDecimal contractAmount, BigDecimal totalCostRate, String riskLevel) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("totalCostAmount", totalCostAmount);
        evidence.put("contractAmount", contractAmount);
        evidence.put("totalCostRate", totalCostRate);
        addFinding(findings, "project_cost_rate_high", riskLevel, "成本占比偏高",
                "项目总成本占比接近或达到配置的阈值。", evidence);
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

    private Map<String, Object> buildProjectEvidence(ProjectBaseDO project, Map<String, Object> metrics) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("projectId", project.getId());
        evidence.put("projectCode", project.getProjectCode());
        evidence.put("projectName", project.getProjectName());
        evidence.put("status", project.getStatus());
        evidence.put("planFinishDate", project.getPlanFinishDate());
        evidence.putAll(metrics);
        return evidence;
    }

    private String buildProjectSummary(ProjectBaseDO project, String riskLevel, BigDecimal progressPercent,
            BigDecimal totalCostRate, BigDecimal receivedRate) {
        String riskText = "high".equals(riskLevel) ? "高风险" : "medium".equals(riskLevel) ? "中风险" : "正常";
        return "项目 " + defaultString(project.getProjectCode()) + " 当前风险：" + riskText
                + "。项目进度 " + progressPercent.toPlainString() + "%，总成本占比 "
                + totalCostRate.toPlainString() + "，回款比例 " + receivedRate.toPlainString() + "。";
    }

    private boolean isOverdue(ProjectBaseDO project, LocalDate today) {
        if (project.getPlanFinishDate() == null || !project.getPlanFinishDate().isBefore(today)) return false;
        return !ProjectProcessStatusEnum.FINISHED.getStatus().equals(project.getStatus())
                && !ProjectProcessStatusEnum.CANCELED.getStatus().equals(project.getStatus());
    }

    private BigDecimal divideRate(BigDecimal dividend, BigDecimal divisor) {
        if (divisor == null || divisor.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO.setScale(RATE_SCALE);
        return defaultDecimal(dividend).divide(divisor, RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal scaleRate(BigDecimal value) {
        return defaultDecimal(value).setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2) : value;
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
    }
}
