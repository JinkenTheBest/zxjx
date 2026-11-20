package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExportResult;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExportService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_CODE_UNSUPPORTED;

@Service
@Validated
public class ProjectAiAnalysisServiceImpl implements ProjectAiAnalysisService {

    private static final String BIZ_TYPE_PROJECT = "project";
    private static final String BIZ_TYPE_COST_APPLY = "cost_apply";
    private static final String BIZ_TYPE_MATERIAL_REQUISITION = "material_requisition";
    private static final String BIZ_TYPE_INVENTORY = "inventory";
    private static final String BIZ_TYPE_REPORT = "report";
    private static final String PROJECT_SUMMARY_TRIGGER_PREFIX = "project_summary";
    private static final String REPORT_SUMMARY_TRIGGER_PREFIX = "report_summary";
    private static final String COST_APPLY_REVIEW_TRIGGER_TYPE = "cost_apply_review";
    private static final String MATERIAL_REQUISITION_REVIEW_TRIGGER_TYPE = "material_requisition_review";
    private static final String INVENTORY_WARNING_TRIGGER_TYPE = "inventory_warning";
    private static final int REPORT_EVIDENCE_ROW_LIMIT = 20;
    private static final Map<String, Long> REPORT_BIZ_ID_MAP = buildReportBizIdMap();
    private static final String RULE_ENGINE_MODEL_NAME = "rule-engine-v1";
    private static final int INVENTORY_RECENT_DAYS = 30;
    private static final BigDecimal PROGRESS_COMPLETE = new BigDecimal("100.0000");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final int RATE_SCALE = 4;

    @Resource
    private ProjectAiTaskLifecycleCoordinator taskLifecycleCoordinator;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Resource
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Resource
    private ProjectReportExportService projectReportExportService;
    @Resource
    private ProjectAiRuleService projectAiRuleService;
    private final ProjectAiProjectAnalysisAssembler projectAnalysisAssembler =
            new ProjectAiProjectAnalysisAssembler();
    private final ProjectAiCostApplyAnalysisAssembler costApplyAnalysisAssembler =
            new ProjectAiCostApplyAnalysisAssembler();
    private final ProjectAiMaterialRequisitionAnalysisAssembler materialRequisitionAnalysisAssembler =
            new ProjectAiMaterialRequisitionAnalysisAssembler();
    private final ProjectAiThresholdPolicy thresholdPolicy = new ProjectAiThresholdPolicy();

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createTask(ProjectAiTaskCreateReqVO reqVO) {
        if (ProjectAiReceiptTrendClosure.matchesTask(reqVO.getBizType(), reqVO.getBizId(), reqVO.getTriggerType())) {
            throw invalidParamException(ProjectAiReceiptTrendClosure.MESSAGE);
        }
        return taskLifecycleCoordinator.createTask(reqVO, REPORT_BIZ_ID_MAP.values());
    }

    @Override
    public ProjectAiTaskRespVO getTask(Long id) {
        return taskLifecycleCoordinator.getTask(id);
    }

    @Override
    public PageResult<ProjectAiAnalysisTaskDO> getTaskPage(ProjectAiTaskPageReqVO pageReqVO) {
        return taskLifecycleCoordinator.getTaskPage(pageReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long completeTask(Long taskId, ProjectAiAnalysisCompleteReqVO reqVO) {
        return taskLifecycleCoordinator.completeTask(taskId, reqVO);
    }

    @Override
    public void markTaskFailed(Long taskId, String errorMessage) {
        taskLifecycleCoordinator.markTaskFailed(taskId, errorMessage);
    }

    @Override
    public ProjectAiResultRespVO getLatestResult(String bizType, Long bizId) {
        return taskLifecycleCoordinator.getLatestResult(bizType, bizId);
    }

    @Override
    public PageResult<ProjectAiAnalysisResultDO> getResultPage(ProjectAiResultPageReqVO pageReqVO) {
        return taskLifecycleCoordinator.getResultPage(pageReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProjectAiResultRespVO analyzeProject(Long projectId, String triggerReason) {
        ProjectBaseDO project = taskLifecycleCoordinator.validateProjectExistsForUpdate(projectId);
        String triggerType = buildProjectAnalysisTriggerType(triggerReason);
        Long taskId = createTask(new ProjectAiTaskCreateReqVO()
                .setBizType(BIZ_TYPE_PROJECT)
                .setBizId(projectId)
                .setTriggerType(triggerType));
        ProjectAiAnalysisTaskDO task = taskLifecycleCoordinator.validateTaskEntity(taskId);
        ProjectAiResultRespVO existingResult = taskLifecycleCoordinator.getExistingSuccessfulTaskResult(task);
        if (existingResult != null) {
            return existingResult;
        }

        ProjectAiAnalysisCompleteReqVO completeReqVO = buildProjectAnalysis(project);
        Long resultId = completeTask(taskId, completeReqVO);
        return new ProjectAiResultRespVO()
                .setId(resultId)
                .setTaskId(taskId)
                .setBizType(BIZ_TYPE_PROJECT)
                .setBizId(projectId)
                .setRiskLevel(completeReqVO.getRiskLevel())
                .setSummary(completeReqVO.getSummary())
                .setResultJson(completeReqVO.getResultJson())
                .setEvidenceJson(completeReqVO.getEvidenceJson())
                .setModelName(completeReqVO.getModelName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public ProjectAiResultRespVO analyzeCostApply(Long costApplyId) {
        ProjectCostApplyDO costApply = taskLifecycleCoordinator.validateCostApply(costApplyId);
        ProjectBaseDO project = validateProjectExists(costApply.getProjectId());
        Long taskId = createTask(new ProjectAiTaskCreateReqVO()
                .setBizType(BIZ_TYPE_COST_APPLY)
                .setBizId(costApplyId)
                .setTriggerType(COST_APPLY_REVIEW_TRIGGER_TYPE));
        ProjectAiAnalysisTaskDO task = taskLifecycleCoordinator.validateTaskEntity(taskId);
        ProjectAiResultRespVO existingResult = taskLifecycleCoordinator.getExistingSuccessfulTaskResult(task);
        if (existingResult != null) {
            return existingResult;
        }

        ProjectAiAnalysisCompleteReqVO completeReqVO = buildCostApplyAnalysis(costApply, project);
        Long resultId = completeTask(taskId, completeReqVO);
        return new ProjectAiResultRespVO()
                .setId(resultId)
                .setTaskId(taskId)
                .setBizType(BIZ_TYPE_COST_APPLY)
                .setBizId(costApplyId)
                .setRiskLevel(completeReqVO.getRiskLevel())
                .setSummary(completeReqVO.getSummary())
                .setResultJson(completeReqVO.getResultJson())
                .setEvidenceJson(completeReqVO.getEvidenceJson())
                .setModelName(completeReqVO.getModelName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProjectAiResultRespVO analyzeMaterialRequisition(Long requisitionId) {
        ProjectMaterialRequisitionDO requisition = taskLifecycleCoordinator.validateMaterialRequisition(requisitionId);
        ProjectBaseDO project = validateProjectExists(requisition.getProjectId());
        List<ProjectMaterialRequisitionItemDO> items =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(requisitionId);
        if (items.isEmpty()) {
            throw exception(MATERIAL_REQUISITION_ITEM_EMPTY);
        }
        Long taskId = createTask(new ProjectAiTaskCreateReqVO()
                .setBizType(BIZ_TYPE_MATERIAL_REQUISITION)
                .setBizId(requisitionId)
                .setTriggerType(MATERIAL_REQUISITION_REVIEW_TRIGGER_TYPE));
        ProjectAiAnalysisTaskDO task = taskLifecycleCoordinator.validateTaskEntity(taskId);
        ProjectAiResultRespVO existingResult = taskLifecycleCoordinator.getExistingSuccessfulTaskResult(task);
        if (existingResult != null) {
            return existingResult;
        }

        ProjectAiAnalysisCompleteReqVO completeReqVO = buildMaterialRequisitionAnalysis(requisition, project, items);
        Long resultId = completeTask(taskId, completeReqVO);
        return new ProjectAiResultRespVO()
                .setId(resultId)
                .setTaskId(taskId)
                .setBizType(BIZ_TYPE_MATERIAL_REQUISITION)
                .setBizId(requisitionId)
                .setRiskLevel(completeReqVO.getRiskLevel())
                .setSummary(completeReqVO.getSummary())
                .setResultJson(completeReqVO.getResultJson())
                .setEvidenceJson(completeReqVO.getEvidenceJson())
                .setModelName(completeReqVO.getModelName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProjectAiResultRespVO analyzeInventory(Long materialId) {
        ProjectMaterialDO material = taskLifecycleCoordinator.validateMaterial(materialId);
        List<ProjectStockLedgerDO> ledgers = projectStockLedgerMapper.selectListByMaterialId(materialId);
        Long taskId = createTask(new ProjectAiTaskCreateReqVO()
                .setBizType(BIZ_TYPE_INVENTORY)
                .setBizId(materialId)
                .setTriggerType(INVENTORY_WARNING_TRIGGER_TYPE));
        ProjectAiAnalysisTaskDO task = taskLifecycleCoordinator.validateTaskEntity(taskId);
        ProjectAiResultRespVO existingResult = taskLifecycleCoordinator.getExistingSuccessfulTaskResult(task);
        if (existingResult != null) {
            return existingResult;
        }

        ProjectAiAnalysisCompleteReqVO completeReqVO = buildInventoryAnalysis(material, ledgers);
        Long resultId = completeTask(taskId, completeReqVO);
        return new ProjectAiResultRespVO()
                .setId(resultId)
                .setTaskId(taskId)
                .setBizType(BIZ_TYPE_INVENTORY)
                .setBizId(materialId)
                .setRiskLevel(completeReqVO.getRiskLevel())
                .setSummary(completeReqVO.getSummary())
                .setResultJson(completeReqVO.getResultJson())
                .setEvidenceJson(completeReqVO.getEvidenceJson())
                .setModelName(completeReqVO.getModelName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProjectAiResultRespVO analyzeReport(String reportCode, String triggerReason) {
        String normalizedReportCode = normalizeReportCode(reportCode);
        if (ProjectAiReceiptTrendClosure.REPORT_CODE.equals(normalizedReportCode)) {
            throw invalidParamException(ProjectAiReceiptTrendClosure.MESSAGE);
        }
        Long reportBizId = resolveReportBizId(normalizedReportCode);
        ProjectReportExportResult exportResult = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode(normalizedReportCode));
        String triggerType = buildReportAnalysisTriggerType(normalizedReportCode, triggerReason);
        Long taskId = createTask(new ProjectAiTaskCreateReqVO()
                .setBizType(BIZ_TYPE_REPORT)
                .setBizId(reportBizId)
                .setTriggerType(triggerType));
        ProjectAiAnalysisTaskDO task = taskLifecycleCoordinator.validateTaskEntity(taskId);
        ProjectAiResultRespVO existingResult = taskLifecycleCoordinator.getExistingSuccessfulTaskResult(task);
        if (existingResult != null) {
            return existingResult;
        }

        ProjectAiAnalysisCompleteReqVO completeReqVO = buildReportAnalysis(
                normalizedReportCode, reportBizId, exportResult);
        Long resultId = completeTask(taskId, completeReqVO);
        return new ProjectAiResultRespVO()
                .setId(resultId)
                .setTaskId(taskId)
                .setBizType(BIZ_TYPE_REPORT)
                .setBizId(reportBizId)
                .setRiskLevel(completeReqVO.getRiskLevel())
                .setSummary(completeReqVO.getSummary())
                .setResultJson(completeReqVO.getResultJson())
                .setEvidenceJson(completeReqVO.getEvidenceJson())
                .setModelName(completeReqVO.getModelName());
    }

    private ProjectBaseDO validateProjectExists(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private ProjectAiAnalysisCompleteReqVO buildProjectAnalysis(ProjectBaseDO project) {
        ProjectAiThresholdPolicy.ProjectThresholds thresholds =
                thresholdPolicy.resolveProjectThresholds(projectAiRuleService);
        return projectAnalysisAssembler.assemble(project, thresholds);
    }

    private ProjectAiAnalysisCompleteReqVO buildCostApplyAnalysis(ProjectCostApplyDO costApply, ProjectBaseDO project) {
        ProjectAiThresholdPolicy.CostApplyThresholds thresholds =
                thresholdPolicy.resolveCostApplyThresholds(projectAiRuleService);
        return costApplyAnalysisAssembler.assemble(costApply, project, thresholds);
    }

    private ProjectAiAnalysisCompleteReqVO buildMaterialRequisitionAnalysis(
            ProjectMaterialRequisitionDO requisition, ProjectBaseDO project,
            List<ProjectMaterialRequisitionItemDO> items) {
        ProjectAiThresholdPolicy.MaterialRequisitionThresholds thresholds =
                thresholdPolicy.resolveMaterialRequisitionThresholds(projectAiRuleService);
        List<ProjectMaterialDO> materials = new ArrayList<>();
        for (ProjectMaterialRequisitionItemDO item : items) {
            materials.add(taskLifecycleCoordinator.validateMaterial(item.getMaterialId()));
        }
        return materialRequisitionAnalysisAssembler.assemble(requisition, project, items, materials, thresholds);
    }

    private ProjectAiAnalysisCompleteReqVO buildInventoryAnalysis(ProjectMaterialDO material,
                                                                  List<ProjectStockLedgerDO> ledgers) {
        ProjectAiThresholdPolicy.InventoryThresholds thresholds =
                thresholdPolicy.resolveInventoryThresholds(projectAiRuleService);
        BigDecimal safeStock = defaultDecimal(material.getSafeStock());
        BigDecimal currentStock = defaultDecimal(material.getCurrentStock());
        BigDecimal availableStock = defaultDecimal(material.getAvailableStock());
        BigDecimal safeStockGap = safeStock.subtract(availableStock);
        if (safeStockGap.compareTo(BigDecimal.ZERO) < 0) {
            safeStockGap = BigDecimal.ZERO.setScale(safeStock.scale());
        }
        LocalDateTime recentStartTime = LocalDateTime.now().minusDays(INVENTORY_RECENT_DAYS);
        int recentOutboundCount = 0;
        BigDecimal recentOutboundQty = BigDecimal.ZERO.setScale(4);
        List<Map<String, Object>> recentLedgerEvidence = new ArrayList<>();
        for (ProjectStockLedgerDO ledger : ledgers) {
            BigDecimal changeQty = defaultDecimal(ledger.getChangeQty());
            if (changeQty.compareTo(BigDecimal.ZERO) >= 0 || ledger.getCreateTime() == null
                    || ledger.getCreateTime().isBefore(recentStartTime)) {
                continue;
            }
            recentOutboundCount++;
            recentOutboundQty = recentOutboundQty.add(changeQty.abs());
            Map<String, Object> ledgerEvidence = new LinkedHashMap<>();
            ledgerEvidence.put("ledgerId", ledger.getId());
            ledgerEvidence.put("bizType", ledger.getBizType());
            ledgerEvidence.put("bizId", ledger.getBizId());
            ledgerEvidence.put("changeQty", changeQty);
            ledgerEvidence.put("createTime", ledger.getCreateTime());
            recentLedgerEvidence.add(ledgerEvidence);
        }

        List<Map<String, Object>> findings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        boolean highRisk = false;
        boolean mediumRisk = false;

        if (safeStock.compareTo(BigDecimal.ZERO) > 0 && availableStock.compareTo(safeStock) < 0) {
            highRisk = true;
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("safeStock", safeStock);
            evidence.put("availableStock", availableStock);
            evidence.put("safeStockGap", safeStockGap);
            addFinding(findings, "inventory_low_stock", "high", "物料库存低于安全库存",
                    "可用库存低于配置的安全库存。", evidence);
            suggestions.add("审批前请安排补货或限制新增领料申请。");
        }
        if (new BigDecimal(recentOutboundCount).compareTo(thresholds.frequentOutboundCountThreshold) >= 0) {
            mediumRisk = true;
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("recentDays", INVENTORY_RECENT_DAYS);
            evidence.put("recentOutboundCount", recentOutboundCount);
            evidence.put("recentOutboundQty", recentOutboundQty);
            addFinding(findings, "inventory_frequent_outbound", "medium", "物料近期出库频繁",
                    "近期出库流水次数达到配置的预警阈值。", evidence);
            suggestions.add("请复核近期用量趋势，必要时调整安全库存。");
        }
        if (suggestions.isEmpty()) {
            suggestions.add("按当前规则未发现库存预警，请继续常规库存监控。");
        }

        String riskLevel = highRisk ? "high" : (mediumRisk ? "medium" : "normal");
        BigDecimal riskScore = highRisk ? new BigDecimal("0.7800")
                : (mediumRisk ? new BigDecimal("0.5000") : new BigDecimal("0.1000"));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("safeStock", safeStock);
        metrics.put("currentStock", currentStock);
        metrics.put("availableStock", availableStock);
        metrics.put("safeStockGap", safeStockGap);
        metrics.put("recentDays", INVENTORY_RECENT_DAYS);
        metrics.put("recentOutboundCount", recentOutboundCount);
        metrics.put("recentOutboundQty", recentOutboundQty);
        metrics.put("frequentOutboundCountThreshold", thresholds.frequentOutboundCountThreshold);

        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("riskLevel", riskLevel);
        resultJson.put("riskScore", riskScore);
        resultJson.put("summary", buildInventorySummary(material, riskLevel, metrics));
        resultJson.put("metrics", metrics);
        resultJson.put("findings", findings);
        resultJson.put("suggestions", suggestions);
        resultJson.put("appliedRules", thresholds.appliedRules);
        Map<String, Object> evidenceJson = buildInventoryEvidence(material, metrics, recentLedgerEvidence);
        evidenceJson.put("appliedRules", thresholds.appliedRules);

        return new ProjectAiAnalysisCompleteReqVO()
                .setRiskLevel(riskLevel)
                .setSummary((String) resultJson.get("summary"))
                .setResultJson(resultJson)
                .setEvidenceJson(evidenceJson)
                .setModelName(RULE_ENGINE_MODEL_NAME);
    }

    private ProjectAiAnalysisCompleteReqVO buildReportAnalysis(String reportCode, Long reportBizId,
                                                               ProjectReportExportResult exportResult) {
        List<ProjectReportExportRowRespVO> rows = emptyIfNull(exportResult.getRows());
        BigDecimal totalMetricValue = BigDecimal.ZERO.setScale(2);
        BigDecimal maxMetricValue = BigDecimal.ZERO.setScale(2);
        String maxMetricLabel = "";
        int numericMetricCount = 0;
        for (ProjectReportExportRowRespVO row : rows) {
            BigDecimal metricValue = parseMetricValue(row.getMetricValue());
            if (metricValue == null) {
                continue;
            }
            numericMetricCount++;
            totalMetricValue = totalMetricValue.add(metricValue);
            if (numericMetricCount == 1 || metricValue.compareTo(maxMetricValue) > 0) {
                maxMetricValue = metricValue;
                maxMetricLabel = buildReportMetricLabel(row);
            }
        }

        List<Map<String, Object>> findings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        Map<String, Object> findingEvidence = new LinkedHashMap<>();
        findingEvidence.put("reportCode", reportCode);
        findingEvidence.put("rowCount", rows.size());
        findingEvidence.put("numericMetricCount", numericMetricCount);
        if (rows.isEmpty()) {
            addFinding(findings, "report_no_data", "normal", "报表暂无数据",
                    "当前查询条件下，所选报表没有数据。", findingEvidence);
            suggestions.add("作出管理决策前，请确认报表筛选条件及来源数据。");
        } else {
            addFinding(findings, "report_summary_generated", "normal", "报表摘要已生成",
                    "已根据现有驾驶舱及导出数据汇总报表明细。", findingEvidence);
            suggestions.add("决策前请复核最高指标项，并以来源明细为依据。");
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("reportCode", reportCode);
        metrics.put("reportBizId", reportBizId);
        metrics.put("reportName", rows.isEmpty() ? "" : defaultString(rows.get(0).getReportName()));
        metrics.put("rowCount", rows.size());
        metrics.put("numericMetricCount", numericMetricCount);
        metrics.put("totalMetricValue", totalMetricValue);
        metrics.put("maxMetricValue", maxMetricValue);
        metrics.put("maxMetricLabel", maxMetricLabel);

        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("riskLevel", "normal");
        resultJson.put("riskScore", new BigDecimal("0.1000"));
        resultJson.put("summary", buildReportSummary(reportCode, metrics));
        resultJson.put("metrics", metrics);
        resultJson.put("findings", findings);
        resultJson.put("suggestions", suggestions);

        return new ProjectAiAnalysisCompleteReqVO()
                .setRiskLevel("normal")
                .setSummary((String) resultJson.get("summary"))
                .setResultJson(resultJson)
                .setEvidenceJson(buildReportEvidence(reportCode, reportBizId, exportResult, rows))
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

    private Map<String, Object> buildInventoryEvidence(ProjectMaterialDO material, Map<String, Object> metrics,
                                                       List<Map<String, Object>> recentLedgerEvidence) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("materialId", material.getId());
        evidence.put("materialCode", material.getMaterialCode());
        evidence.put("materialName", material.getMaterialName());
        evidence.put("specModel", material.getSpecModel());
        evidence.put("unit", material.getUnit());
        evidence.putAll(metrics);
        evidence.put("recentOutboundLedgers", recentLedgerEvidence);
        return evidence;
    }

    private Map<String, Object> buildReportEvidence(String reportCode, Long reportBizId,
                                                    ProjectReportExportResult exportResult,
                                                    List<ProjectReportExportRowRespVO> rows) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("reportCode", reportCode);
        evidence.put("reportBizId", reportBizId);
        evidence.put("filename", exportResult.getFilename());
        evidence.put("sheetName", exportResult.getSheetName());
        evidence.put("rowCount", rows.size());
        List<Map<String, Object>> rowEvidenceList = new ArrayList<>();
        int rowLimit = Math.min(rows.size(), REPORT_EVIDENCE_ROW_LIMIT);
        for (int i = 0; i < rowLimit; i++) {
            rowEvidenceList.add(buildReportRowEvidence(rows.get(i)));
        }
        evidence.put("rows", rowEvidenceList);
        return evidence;
    }

    private Map<String, Object> buildReportRowEvidence(ProjectReportExportRowRespVO row) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("reportName", row.getReportName());
        evidence.put("dimension", row.getDimension());
        evidence.put("projectCode", row.getProjectCode());
        evidence.put("projectName", row.getProjectName());
        evidence.put("bizDate", row.getBizDate());
        evidence.put("itemName", row.getItemName());
        evidence.put("metricName", row.getMetricName());
        evidence.put("metricValue", row.getMetricValue());
        evidence.put("metricUnit", row.getMetricUnit());
        evidence.put("remark", row.getRemark());
        return evidence;
    }

    private String buildInventorySummary(ProjectMaterialDO material, String riskLevel, Map<String, Object> metrics) {
        String riskText = "high".equals(riskLevel) ? "高风险" : "medium".equals(riskLevel) ? "中风险" : "正常";
        return "物料 " + defaultString(material.getMaterialCode()) + " 库存风险：" + riskText
                + "。可用库存 " + ((BigDecimal) metrics.get("availableStock")).toPlainString()
                + "，安全库存 " + ((BigDecimal) metrics.get("safeStock")).toPlainString()
                + "，近期出库次数 " + metrics.get("recentOutboundCount") + "。";
    }

    private String buildReportSummary(String reportCode, Map<String, Object> metrics) {
        return "报表 " + defaultString((String) metrics.get("reportName")) + " 共 " + metrics.get("rowCount")
                + " 行数据，数值指标 " + metrics.get("numericMetricCount")
                + " 项，指标合计 " + ((BigDecimal) metrics.get("totalMetricValue")).toPlainString()
                + "，最高指标项 " + defaultString((String) metrics.get("maxMetricLabel")) + "。";
    }

    private boolean isOverdue(ProjectBaseDO project, LocalDate today) {
        if (project.getPlanFinishDate() == null || !project.getPlanFinishDate().isBefore(today)) {
            return false;
        }
        return !ProjectProcessStatusEnum.FINISHED.getStatus().equals(project.getStatus())
                && !ProjectProcessStatusEnum.CANCELED.getStatus().equals(project.getStatus());
    }

    private BigDecimal divideRate(BigDecimal dividend, BigDecimal divisor) {
        if (divisor == null || divisor.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(RATE_SCALE);
        }
        return defaultDecimal(dividend).divide(divisor, RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal scaleRate(BigDecimal value) {
        return defaultDecimal(value).setScale(RATE_SCALE, RoundingMode.HALF_UP);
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

    private String buildProjectAnalysisTriggerType(String triggerReason) {
        String normalizedReason = normalizeTriggerReason(triggerReason);
        if (normalizedReason.isEmpty()) {
            return PROJECT_SUMMARY_TRIGGER_PREFIX;
        }
        return PROJECT_SUMMARY_TRIGGER_PREFIX + "_" + normalizedReason;
    }

    private String buildReportAnalysisTriggerType(String reportCode, String triggerReason) {
        String normalizedReason = normalizeTriggerReason(triggerReason);
        if (normalizedReason.isEmpty()) {
            return REPORT_SUMMARY_TRIGGER_PREFIX + "_" + reportCode;
        }
        return REPORT_SUMMARY_TRIGGER_PREFIX + "_" + reportCode + "_" + normalizedReason;
    }

    private String normalizeTriggerReason(String triggerReason) {
        if (triggerReason == null) {
            return "";
        }
        String normalized = triggerReason.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (normalized.length() > 17) {
            return normalized.substring(0, 17);
        }
        return normalized;
    }

    private String normalizeReportCode(String reportCode) {
        return reportCode == null ? "" : reportCode.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }

    private Long resolveReportBizId(String reportCode) {
        Long bizId = REPORT_BIZ_ID_MAP.get(reportCode);
        if (bizId == null) {
            throw exception(REPORT_CODE_UNSUPPORTED);
        }
        return bizId;
    }

    private void validateReportBizId(Long bizId) {
        if (bizId == null || !REPORT_BIZ_ID_MAP.containsValue(bizId)) {
            throw exception(REPORT_CODE_UNSUPPORTED);
        }
    }

    private BigDecimal parseMetricValue(String metricValue) {
        if (metricValue == null || metricValue.trim().isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(metricValue.trim().replace(",", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String buildReportMetricLabel(ProjectReportExportRowRespVO row) {
        String label = firstNotBlank(row.getItemName(), row.getProjectCode(), row.getProjectName(), row.getMetricName());
        if (row.getDimension() == null || row.getDimension().trim().isEmpty()) {
            return label;
        }
        return row.getDimension() + "/" + label;
    }

    private String firstNotBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value;
            }
        }
        return "";
    }

    private <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }

    private String buildTaskNo(String bizType, Long bizId, String triggerType) {
        return "AI-" + bizType + "-" + bizId + "-" + triggerType;
    }

    private static Map<String, Long> buildReportBizIdMap() {
        Map<String, Long> map = new LinkedHashMap<>();
        map.put("project_progress", 1L);
        map.put("work_hours", 2L);
        map.put("material", 3L);
        map.put("expense", 4L);
        map.put("overdue_projects", 5L);
        map.put("project_status", 6L);
        map.put("project_rank", 7L);
        map.put("profit_rank", 8L);
        map.put("cost_structure", 9L);
        map.put("warning_list", 11L);
        return Collections.unmodifiableMap(map);
    }

}
