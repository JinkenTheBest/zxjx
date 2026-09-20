package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.service.project.ProjectProfitCalculator;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure cost-risk facts analyzer. Callers must pass tenant/data-permission filtered records.
 */
final class ProjectAiCostRiskAnalyzer {

    private static final String LABOR = "labor";
    private static final String MATERIAL = "material";
    private static final String COST_APPLY = "cost_apply";
    private static final String WORK_REPORT = "work_report";
    private static final int MONEY_SCALE = 4;
    private static final int RATE_SCALE = 4;
    private static final String RULE_ENGINE_MODEL_NAME = "rule-engine-v1";

    ProjectAiAnalysisCompleteReqVO analyze(Long tenantId, Long visibleProjectId, ProjectBaseDO project,
            List<ProjectCostLedgerDO> ledgers, List<ProjectCostApplyDO> applies, List<ProjectWorkReportDO> reports,
            ProjectAiThresholdPolicy.ProjectThresholds projectThresholds,
            ProjectAiThresholdPolicy.CostApplyThresholds expenseThresholds) {
        require(tenantId != null, "requested tenant id is required");
        require(visibleProjectId != null, "visible project id is required");
        require(project != null, "project is required");
        require(project.getId() != null, "project id is required");
        validateTenantScope(tenantId, project.getTenantId(), "project " + project.getId());
        validateProjectScope(visibleProjectId, project.getId(), "project " + project.getId());
        require(projectThresholds != null, "project AI thresholds are required");
        require(expenseThresholds != null, "expense AI thresholds are required");
        validateThresholds(projectThresholds, expenseThresholds);
        requireList(ledgers, "cost ledgers");
        requireList(applies, "cost applications");
        requireList(reports, "work reports");

        Map<Long, BigDecimal> workHoursByReport = collectWorkHours(visibleProjectId, tenantId, reports);
        List<Map<String, Object>> sources = new ArrayList<>();
        BigDecimal materialAmount = zeroMoney();
        BigDecimal expenseAmount = zeroMoney();
        BigDecimal otherAmount = zeroMoney();
        BigDecimal laborWorkHours = zeroMoney();
        BigDecimal totalCostAmount = zeroMoney();
        for (ProjectCostLedgerDO ledger : ledgers) {
            validateTenantScope(tenantId, ledger.getTenantId(), "cost ledger " + ledger.getId());
            validateProjectScope(visibleProjectId, ledger.getProjectId(), "cost ledger " + ledger.getId());
            BigDecimal amount = money(ledger.getAmount(), "cost ledger " + ledger.getId() + " amount");
            boolean labor = LABOR.equals(ledger.getCostType());
            BigDecimal workHours = zeroMoney();
            if (labor) {
                require(WORK_REPORT.equals(ledger.getSourceType()),
                        "labor cost ledger must originate from a work report");
                workHours = workHoursByReport.get(ledger.getSourceId());
                require(workHours != null, "labor cost ledger work report is missing: " + ledger.getSourceId());
                laborWorkHours = laborWorkHours.add(workHours);
                amount = zeroMoney();
            } else {
                totalCostAmount = totalCostAmount.add(amount);
                if (MATERIAL.equals(ledger.getCostType())) {
                    materialAmount = materialAmount.add(amount);
                } else if (COST_APPLY.equals(ledger.getSourceType())) {
                    expenseAmount = expenseAmount.add(amount);
                } else {
                    otherAmount = otherAmount.add(amount);
                }
            }
            Map<String, Object> source = new LinkedHashMap<>();
            source.put("projectId", project.getId());
            source.put("projectCode", project.getProjectCode());
            source.put("projectName", project.getProjectName());
            source.put("sourceType", ledger.getSourceType());
            source.put("sourceId", ledger.getSourceId());
            source.put("costType", ledger.getCostType());
            source.put("amount", amount);
            source.put("workHours", workHours);
            sources.add(source);
        }

        BigDecimal contractAmount = project.getContractAmount() == null ? null
                : money(project.getContractAmount(), "project contract amount");
        boolean contractAvailable = contractAmount != null && contractAmount.signum() > 0;
        BigDecimal receivedAmount = project.getReceivedAmount() == null ? BigDecimal.ZERO
                : money(project.getReceivedAmount(), "project received amount");
        BigDecimal profitAmount = ProjectProfitCalculator.amount(receivedAmount, totalCostAmount);
        BigDecimal totalCostRate = contractAvailable ? divideRate(totalCostAmount, contractAmount) : null;
        BigDecimal materialCostRate = contractAvailable ? divideRate(materialAmount, contractAmount) : null;
        BigDecimal expenseCostRate = contractAvailable ? divideRate(expenseAmount, contractAmount) : null;
        List<Map<String, Object>> expenseApplications = new ArrayList<>();
        List<Map<String, Object>> findings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        boolean highRisk = false;
        boolean mediumRisk = false;

        if (profitAmount != null && profitAmount.compareTo(BigDecimal.ZERO) < 0) {
            highRisk = true;
            addFinding(findings, "project_profit_negative", "high", "项目利润为负",
                    "不计人工金额的项目成本已超过已收金额。", metricEvidence("profitAmount", profitAmount));
            suggestions.add("审批新增成本前，请核对材料和费用来源。");
        }
        if (totalCostRate != null && totalCostRate.compareTo(projectThresholds.totalCostRateHighThreshold) >= 0) {
            highRisk = true;
            addFinding(findings, "project_cost_rate_high", "high", "项目成本占比过高",
                    "不计人工金额的项目成本占合同金额比例已达到配置的高风险阈值。",
                    costEvidence(totalCostAmount, contractAmount, totalCostRate));
            suggestions.add("新增费用前，请复核项目预算和成本来源。");
        } else if (totalCostRate != null && totalCostRate.compareTo(projectThresholds.totalCostRateMediumThreshold) >= 0) {
            mediumRisk = true;
            addFinding(findings, "project_cost_rate_medium", "medium", "项目成本占比需关注",
                    "不计人工金额的项目成本占合同金额比例已达到配置的中风险阈值。",
                    costEvidence(totalCostAmount, contractAmount, totalCostRate));
            suggestions.add("审批新增材料或费用申请前，请核对剩余预算。");
        }
        if (materialCostRate != null && materialCostRate.compareTo(expenseThresholds.applyAmountRateHighThreshold) >= 0) {
            highRisk = true;
            addFinding(findings, "material_cost_rate_high", "high", "材料成本占比过高",
                    "材料成本占合同金额比例已达到配置的高风险阈值。",
                    costEvidence(materialAmount, contractAmount, materialCostRate));
            suggestions.add("请复核领料单价和数量。");
        } else if (materialCostRate != null && materialCostRate.compareTo(expenseThresholds.applyAmountRateMediumThreshold) >= 0) {
            mediumRisk = true;
            addFinding(findings, "material_cost_rate_medium", "medium", "材料成本占比需关注",
                    "材料成本占合同金额比例已达到配置的中风险阈值。",
                    costEvidence(materialAmount, contractAmount, materialCostRate));
            suggestions.add("请将材料成本变化与已审批领料单核对。");
        }
        for (ProjectCostApplyDO apply : applies) {
            validateTenantScope(tenantId, apply.getTenantId(), "cost application " + apply.getId());
            validateProjectScope(visibleProjectId, apply.getProjectId(), "cost application " + apply.getId());
            BigDecimal amount = money(apply.getAmount(), "cost application " + apply.getId() + " amount");
            require(amount.compareTo(BigDecimal.ZERO) >= 0, "cost application amount must not be negative");
            BigDecimal amountRate = contractAvailable ? divideRate(amount, contractAmount) : null;
            Map<String, Object> application = new LinkedHashMap<>();
            application.put("costApplyId", apply.getId());
            application.put("applyNo", apply.getApplyNo());
            application.put("costType", apply.getCostType());
            application.put("amount", amount);
            application.put("amountRate", amountRate);
            expenseApplications.add(application);
            if (amountRate != null && amountRate.compareTo(expenseThresholds.applyAmountRateHighThreshold) >= 0) {
                highRisk = true;
                addFinding(findings, "expense_amount_high", "high", "费用申请金额占比过高",
                        "费用申请金额占合同金额比例已达到配置的高风险阈值。", application);
                suggestions.add("审批前请补充费用凭证并复核申请金额。");
            } else if (amountRate != null && amountRate.compareTo(expenseThresholds.applyAmountRateMediumThreshold) >= 0) {
                mediumRisk = true;
                addFinding(findings, "expense_amount_medium", "medium", "费用申请金额占比需关注",
                        "费用申请金额占合同金额比例已达到配置的中风险阈值。", application);
                suggestions.add("请结合近期项目成本变化核对本次费用。");
            }
        }
        if (!contractAvailable) {
            suggestions.add("请补充或核对项目合同金额后重新分析；当前仅保留实际成本、费用和工时，未判定风险等级。");
        } else if (suggestions.isEmpty()) {
            suggestions.add("按当前规则未发现成本或费用异常，可继续常规审核。");
        }

        String riskLevel = !contractAvailable ? null : highRisk ? "high" : (mediumRisk ? "medium" : "normal");
        BigDecimal riskScore = !contractAvailable ? null : highRisk ? new BigDecimal("0.8600")
                : (mediumRisk ? new BigDecimal("0.6000") : new BigDecimal("0.1000"));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("contractAmount", contractAmount);
        metrics.put("receivedAmount", receivedAmount);
        metrics.put("materialAmount", materialAmount);
        metrics.put("expenseAmount", expenseAmount);
        metrics.put("otherAmount", otherAmount);
        metrics.put("laborAmount", zeroMoney());
        metrics.put("laborWorkHours", laborWorkHours);
        metrics.put("totalCostAmount", totalCostAmount);
        metrics.put("profitAmount", profitAmount);
        metrics.put("totalCostRate", totalCostRate);
        metrics.put("materialCostRate", materialCostRate);
        metrics.put("expenseCostRate", expenseCostRate);
        metrics.put("costLedgerCount", ledgers.size());
        metrics.put("expenseApplicationCount", applies.size());
        metrics.put("totalCostRateMediumThreshold", projectThresholds.totalCostRateMediumThreshold);
        metrics.put("totalCostRateHighThreshold", projectThresholds.totalCostRateHighThreshold);
        metrics.put("applyAmountRateMediumThreshold", expenseThresholds.applyAmountRateMediumThreshold);
        metrics.put("applyAmountRateHighThreshold", expenseThresholds.applyAmountRateHighThreshold);

        String summary = !contractAvailable
                ? "项目" + defaultString(project.getProjectCode())
                        + "合同金额缺失或非正数，无法计算成本及费用占合同金额的比例，请结合回款利润核对风险。"
                : "项目" + defaultString(project.getProjectCode()) + "成本风险："
                        + (highRisk ? "高风险" : mediumRisk ? "中风险" : "未发现风险")
                        + "。不计人工金额的成本占比" + totalCostRate.toPlainString() + "，材料占比"
                        + materialCostRate.toPlainString() + "，费用占比" + expenseCostRate.toPlainString() + "。";
        List<Map<String, Object>> appliedRules = new ArrayList<>();
        appliedRules.addAll(projectThresholds.appliedRules);
        appliedRules.addAll(expenseThresholds.appliedRules);
        Map<String, Object> resultJson = new LinkedHashMap<>();
        List<Map<String, Object>> dataGaps = new ArrayList<>();
        if (!contractAvailable) {
            Map<String, Object> gap = new LinkedHashMap<>();
            gap.put("projectId", project.getId());
            gap.put("projectCode", project.getProjectCode());
            gap.put("projectName", project.getProjectName());
            gap.put("contractAmount", contractAmount);
            gap.put("reason", "合同金额缺失或非正数，合同金额占比指标无法计算");
            dataGaps.add(gap);
        }
        resultJson.put("status", contractAvailable ? "ready" : "partial");
        resultJson.put("dataGaps", dataGaps);
        resultJson.put("riskLevel", riskLevel);
        resultJson.put("riskScore", riskScore);
        resultJson.put("summary", summary);
        resultJson.put("metrics", metrics);
        resultJson.put("findings", findings);
        resultJson.put("suggestions", suggestions);
        resultJson.put("appliedRules", appliedRules);
        Map<String, Object> evidenceJson = new LinkedHashMap<>();
        evidenceJson.put("projectId", project.getId());
        evidenceJson.put("projectCode", project.getProjectCode());
        evidenceJson.put("projectName", project.getProjectName());
        evidenceJson.put("metrics", metrics);
        evidenceJson.put("sources", sources);
        evidenceJson.put("expenseApplications", expenseApplications);
        evidenceJson.put("appliedRules", appliedRules);
        evidenceJson.put("dataGaps", dataGaps);
        return new ProjectAiAnalysisCompleteReqVO().setRiskLevel(riskLevel).setSummary(summary)
                .setResultJson(resultJson).setEvidenceJson(evidenceJson).setModelName(RULE_ENGINE_MODEL_NAME);
    }

    private Map<Long, BigDecimal> collectWorkHours(Long projectId, Long tenantId,
            List<ProjectWorkReportDO> reports) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (ProjectWorkReportDO report : reports) {
            validateTenantScope(tenantId, report.getTenantId(), "work report " + report.getId());
            validateProjectScope(projectId, report.getProjectId(), "work report " + report.getId());
            require(report.getId() != null, "work report id is required");
            require(!result.containsKey(report.getId()), "duplicate work report: " + report.getId());
            BigDecimal hours = money(report.getWorkHours(), "work report " + report.getId() + " work hours");
            require(hours.compareTo(BigDecimal.ZERO) >= 0, "work report hours must not be negative");
            result.put(report.getId(), hours);
        }
        return result;
    }

    private void validateThresholds(ProjectAiThresholdPolicy.ProjectThresholds projectThresholds,
            ProjectAiThresholdPolicy.CostApplyThresholds expenseThresholds) {
        requireNonNegative(projectThresholds.totalCostRateMediumThreshold, "total cost medium threshold");
        requireNonNegative(projectThresholds.totalCostRateHighThreshold, "total cost high threshold");
        requireNonNegative(expenseThresholds.applyAmountRateMediumThreshold, "expense medium threshold");
        requireNonNegative(expenseThresholds.applyAmountRateHighThreshold, "expense high threshold");
        requireNonNegative(expenseThresholds.projectedCostRateHighThreshold, "projected cost high threshold");
        require(projectThresholds.totalCostRateHighThreshold
                        .compareTo(projectThresholds.totalCostRateMediumThreshold) >= 0,
                "total cost thresholds are out of order");
        require(expenseThresholds.applyAmountRateHighThreshold
                        .compareTo(expenseThresholds.applyAmountRateMediumThreshold) >= 0,
                "expense thresholds are out of order");
    }

    private Map<String, Object> costEvidence(BigDecimal amount, BigDecimal contractAmount, BigDecimal rate) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("amount", amount);
        evidence.put("contractAmount", contractAmount);
        evidence.put("amountRate", rate);
        return evidence;
    }

    private Map<String, Object> metricEvidence(String name, BigDecimal value) {
        return Collections.<String, Object>singletonMap(name, value);
    }

    private void addFinding(List<Map<String, Object>> findings, String type, String riskLevel, String title,
            String description, Map<String, Object> evidence) {
        Map<String, Object> finding = new LinkedHashMap<>();
        finding.put("type", type);
        finding.put("riskLevel", riskLevel);
        finding.put("title", title);
        finding.put("description", description);
        finding.put("evidence", evidence);
        findings.add(finding);
    }

    private BigDecimal divideRate(BigDecimal dividend, BigDecimal divisor) {
        return dividend.divide(divisor, RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value, String field) {
        require(value != null, field + " is required");
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal zeroMoney() {
        return BigDecimal.ZERO.setScale(MONEY_SCALE);
    }

    private void requireNonNegative(BigDecimal value, String field) {
        require(value != null && value.compareTo(BigDecimal.ZERO) >= 0, field + " must be non-negative");
    }

    private void validateProjectScope(Long expectedProjectId, Long actualProjectId, String source) {
        require(expectedProjectId.equals(actualProjectId), source + " is outside the requested project scope");
    }

    private void validateTenantScope(Long expectedTenantId, Long actualTenantId, String source) {
        require(expectedTenantId != null, "requested tenant id is required");
        require(expectedTenantId.equals(actualTenantId), source + " is outside the requested tenant scope");
    }

    private void requireList(List<?> values, String field) {
        require(values != null, field + " are required");
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
    }
}
