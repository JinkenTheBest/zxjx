package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ProjectAiMaterialRequisitionAnalysisAssembler {

    private static final int RATE_SCALE = 4;
    private static final String RULE_ENGINE_MODEL_NAME = "rule-engine-v1";

    ProjectAiAnalysisCompleteReqVO assemble(ProjectMaterialRequisitionDO requisition, ProjectBaseDO project,
            List<ProjectMaterialRequisitionItemDO> items, List<ProjectMaterialDO> materials,
            ProjectAiThresholdPolicy.MaterialRequisitionThresholds thresholds) {
        BigDecimal totalQty = BigDecimal.ZERO;
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2);
        int shortageItemCount = 0;
        int overReferencePriceItemCount = 0;
        List<Map<String, Object>> itemEvidenceList = new ArrayList<>();
        List<Map<String, Object>> findings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        boolean highRisk = false;
        boolean mediumRisk = false;

        for (int i = 0; i < items.size(); i++) {
            ProjectMaterialRequisitionItemDO item = items.get(i);
            ProjectMaterialDO material = materials.get(i);
            BigDecimal qty = defaultDecimal(item.getQty());
            BigDecimal unitPrice = item.getUnitPrice() != null ? item.getUnitPrice()
                    : defaultDecimal(material.getReferencePrice());
            BigDecimal amount = defaultAmount(item.getAmount(), qty, unitPrice);
            BigDecimal availableStock = defaultDecimal(material.getAvailableStock());
            BigDecimal referencePrice = defaultDecimal(material.getReferencePrice());
            BigDecimal referencePriceRate = divideRate(unitPrice, referencePrice);
            BigDecimal shortageQty = qty.subtract(availableStock);
            if (shortageQty.compareTo(BigDecimal.ZERO) < 0) {
                shortageQty = BigDecimal.ZERO;
            }

            totalQty = totalQty.add(qty);
            totalAmount = totalAmount.add(amount);
            Map<String, Object> itemEvidence = new LinkedHashMap<>();
            itemEvidence.put("requisitionItemId", item.getId());
            itemEvidence.put("materialId", material.getId());
            itemEvidence.put("materialCode", material.getMaterialCode());
            itemEvidence.put("materialName", material.getMaterialName());
            itemEvidence.put("qty", qty);
            itemEvidence.put("unitPrice", unitPrice);
            itemEvidence.put("amount", amount);
            itemEvidence.put("availableStock", availableStock);
            itemEvidence.put("referencePrice", referencePrice);
            itemEvidence.put("referencePriceRate", referencePriceRate);
            itemEvidence.put("shortageQty", shortageQty);
            itemEvidenceList.add(itemEvidence);

            if (shortageQty.compareTo(BigDecimal.ZERO) > 0) {
                highRisk = true;
                shortageItemCount++;
                addFinding(findings, "material_requisition_stock_shortage", "high",
                        "物料可用库存不足",
                        "申请数量超过当前可用库存。", itemEvidence);
                addSuggestionOnce(suggestions, "审批前请核实可用库存或安排采购。");
            }
            if (referencePrice.compareTo(BigDecimal.ZERO) > 0
                    && referencePriceRate.compareTo(thresholds.referencePriceRateMediumThreshold) >= 0) {
                mediumRisk = true;
                overReferencePriceItemCount++;
                addFinding(findings, "material_requisition_price_high", "medium",
                        "物料单价达到参考价预警阈值",
                        "申请单价与物料参考价的比值已达到预警阈值。",
                        itemEvidence);
                addSuggestionOnce(suggestions, "审批前请核查报价或供应商价格。");
            }
        }
        if (suggestions.isEmpty()) {
            suggestions.add("未发现库存或参考价规则异常，可继续正常审核。");
        }

        String riskLevel = highRisk ? "high" : (mediumRisk ? "medium" : "normal");
        BigDecimal riskScore = highRisk ? new BigDecimal("0.8000")
                : (mediumRisk ? new BigDecimal("0.5200") : new BigDecimal("0.1000"));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("itemCount", items.size());
        metrics.put("totalQty", totalQty);
        metrics.put("totalAmount", totalAmount);
        metrics.put("shortageItemCount", shortageItemCount);
        metrics.put("overReferencePriceItemCount", overReferencePriceItemCount);
        metrics.put("referencePriceRateMediumThreshold", thresholds.referencePriceRateMediumThreshold);

        String summary = buildMaterialRequisitionSummary(requisition, riskLevel, metrics);
        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("riskLevel", riskLevel);
        resultJson.put("riskScore", riskScore);
        resultJson.put("summary", summary);
        resultJson.put("metrics", metrics);
        resultJson.put("findings", findings);
        resultJson.put("suggestions", suggestions);
        resultJson.put("appliedRules", thresholds.appliedRules);
        Map<String, Object> evidenceJson = buildMaterialRequisitionEvidence(
                requisition, project, metrics, itemEvidenceList);
        evidenceJson.put("appliedRules", thresholds.appliedRules);

        return new ProjectAiAnalysisCompleteReqVO()
                .setRiskLevel(riskLevel)
                .setSummary(summary)
                .setResultJson(resultJson)
                .setEvidenceJson(evidenceJson)
                .setModelName(RULE_ENGINE_MODEL_NAME);
    }

    private void addSuggestionOnce(List<String> suggestions, String suggestion) {
        if (!suggestions.contains(suggestion)) {
            suggestions.add(suggestion);
        }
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

    private Map<String, Object> buildMaterialRequisitionEvidence(ProjectMaterialRequisitionDO requisition,
            ProjectBaseDO project, Map<String, Object> metrics, List<Map<String, Object>> itemEvidenceList) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("requisitionId", requisition.getId());
        evidence.put("requisitionNo", requisition.getRequisitionNo());
        evidence.put("approvalStatus", requisition.getApprovalStatus());
        evidence.put("projectId", project.getId());
        evidence.put("projectCode", project.getProjectCode());
        evidence.put("projectName", project.getProjectName());
        evidence.putAll(metrics);
        evidence.put("items", itemEvidenceList);
        return evidence;
    }

    private String buildMaterialRequisitionSummary(ProjectMaterialRequisitionDO requisition, String riskLevel,
            Map<String, Object> metrics) {
        String riskText = "high".equals(riskLevel) ? "高风险" : "medium".equals(riskLevel) ? "中风险" : "正常";
        return "领料单 " + defaultString(requisition.getRequisitionNo()) + " 的分析结果为" + riskText
                + "。共 " + metrics.get("itemCount") + " 项物料，合计 "
                + ((BigDecimal) metrics.get("totalAmount")).toPlainString() + " 元，库存不足 "
                + metrics.get("shortageItemCount") + " 项，单价达到参考价预警阈值 "
                + metrics.get("overReferencePriceItemCount") + " 项。";
    }

    private BigDecimal divideRate(BigDecimal dividend, BigDecimal divisor) {
        if (divisor == null || divisor.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(RATE_SCALE);
        }
        return defaultDecimal(dividend).divide(divisor, RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultAmount(BigDecimal amount, BigDecimal qty, BigDecimal unitPrice) {
        if (amount != null) {
            return amount;
        }
        return defaultDecimal(qty).multiply(defaultDecimal(unitPrice)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
    }
}
