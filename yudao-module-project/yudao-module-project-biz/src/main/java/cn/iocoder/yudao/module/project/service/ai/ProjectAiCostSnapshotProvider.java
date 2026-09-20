package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads only mapper-visible rows under the executor's installed scope and delegates all rules to the pure analyzer.
 */
@Component
public class ProjectAiCostSnapshotProvider implements ProjectAiSnapshotAnalysisProvider {

    private final ProjectBaseMapper projectMapper;
    private final ProjectCostLedgerMapper ledgerMapper;
    private final ProjectCostApplyMapper applyMapper;
    private final ProjectWorkReportMapper reportMapper;
    private final ProjectAiRuleService ruleService;
    private final ProjectAiThresholdPolicy thresholdPolicy = new ProjectAiThresholdPolicy();

    public ProjectAiCostSnapshotProvider(ProjectBaseMapper projectMapper, ProjectCostLedgerMapper ledgerMapper,
            ProjectCostApplyMapper applyMapper, ProjectWorkReportMapper reportMapper,
            ProjectAiRuleService ruleService) {
        this.projectMapper = projectMapper;
        this.ledgerMapper = ledgerMapper;
        this.applyMapper = applyMapper;
        this.reportMapper = reportMapper;
        this.ruleService = ruleService;
    }

    @Override
    public String sectionKey() {
        return ProjectAiSnapshotAnalysisRegistry.COST_RISK;
    }

    @Override
    public List<String> sectionKeys() {
        return Arrays.asList(ProjectAiSnapshotAnalysisRegistry.COST_RISK,
                ProjectAiSnapshotAnalysisRegistry.EXPENSE_ANOMALY);
    }

    @Override
    public ProjectAiSnapshotAnalysisRegistry.SectionResult analyze(
            ProjectAiSnapshotAnalysisRegistry.Context context,
            Map<String, ProjectAiSnapshotAnalysisRegistry.SectionResult> previous) {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) {
            throw new IllegalStateException("AI snapshot tenant scope is unavailable");
        }
        List<ProjectBaseDO> projects = projectMapper.selectListForDashboardSummary();
        List<ProjectWorkReportDO> reports = reportMapper.selectListForDashboardWorkHours("normal");
        Map<String, Object> costReport = aggregate(projects, reports, tenantId);
        Map<String, Object> reportsJson = new LinkedHashMap<>();
        reportsJson.put("cost_structure", costReport);
        reportsJson.put("expense", costReport);
        Map<String, Object> evidenceJson = new LinkedHashMap<>();
        evidenceJson.put("cost_structure", Collections.singletonMap("rows", costReport.get("sources")));
        evidenceJson.put("expense", Collections.singletonMap("rows", costReport.get("sources")));
        return new ProjectAiSnapshotAnalysisRegistry.SectionResult(
                Collections.singletonMap("reports", reportsJson),
                Collections.singletonMap("reports", evidenceJson));
    }

    private Map<String, Object> aggregate(List<ProjectBaseDO> projects, List<ProjectWorkReportDO> reports,
            Long tenantId) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> findings = new ArrayList<>();
        List<Map<String, Object>> sources = new ArrayList<>();
        List<Map<String, Object>> dataGaps = new ArrayList<>();
        List<Map<String, Object>> projectMetrics = new ArrayList<>();
        Set<Map<String, Object>> appliedRules = new LinkedHashSet<>();
        Map<String, BigDecimal> costTotals = new LinkedHashMap<>();
        for (String metric : Arrays.asList("materialAmount", "expenseAmount", "otherAmount",
                "totalCostAmount", "laborWorkHours")) {
            costTotals.put(metric, BigDecimal.ZERO.setScale(4));
        }
        int expenseApplicationCount = 0;
        int projectCount = 0;
        int incompleteProjectCount = 0;
        for (ProjectBaseDO project : projects == null ? Collections.<ProjectBaseDO>emptyList() : projects) {
            if (project == null || project.getId() == null) {
                continue;
            }
            List<ProjectWorkReportDO> projectReports = new ArrayList<>();
            for (ProjectWorkReportDO report : reports == null ? Collections.<ProjectWorkReportDO>emptyList() : reports) {
                if (report != null && project.getId().equals(report.getProjectId())) {
                    projectReports.add(report);
                }
            }
            List<ProjectCostLedgerDO> ledgers = ledgerMapper.selectListByProjectId(project.getId());
            List<ProjectCostApplyDO> applies = applyMapper.selectListByProjectId(project.getId());
            ProjectAiAnalysisCompleteReqVO analysis = new ProjectAiCostRiskAnalyzer().analyze(
                    tenantId, project.getId(), project, ledgers, applies, projectReports,
                    thresholdPolicy.resolveProjectThresholds(ruleService),
                    thresholdPolicy.resolveCostApplyThresholds(ruleService));
            Map<String, Object> resultJson = analysis.getResultJson();
            Map<?, ?> analysisMetrics = (Map<?, ?>) resultJson.get("metrics");
            for (Map.Entry<String, BigDecimal> total : costTotals.entrySet()) {
                total.setValue(total.getValue().add((BigDecimal) analysisMetrics.get(total.getKey())));
            }
            expenseApplicationCount += (Integer) analysisMetrics.get("expenseApplicationCount");
            appliedRules.addAll(asMaps(resultJson.get("appliedRules")));
            if ("partial".equals(resultJson.get("status"))) {
                incompleteProjectCount++;
            }
            dataGaps.addAll(asMaps(resultJson.get("dataGaps")));
            Map<String, Object> projectMetric = new LinkedHashMap<>();
            projectMetric.put("projectId", project.getId());
            projectMetric.put("projectCode", project.getProjectCode());
            projectMetric.put("projectName", project.getProjectName());
            projectMetric.put("status", resultJson.get("status"));
            projectMetric.put("metrics", resultJson.get("metrics"));
            projectMetrics.add(projectMetric);
            findings.addAll(asMaps(resultJson.get("findings")));
            sources.addAll(asMaps(analysis.getEvidenceJson().get("sources")));
            projectCount++;
        }
        result.put("status", incompleteProjectCount > 0 ? "partial" : "ready");
        result.put("summary", "已汇总" + projectCount + "个可见项目的成本和费用。"
                + (incompleteProjectCount > 0 ? "其中" + incompleteProjectCount
                        + "个项目合同金额缺失或非正数，合同金额占比指标无法计算；回款利润仍按已收金额减成本计算。"
                        : "已按既有规则完成分析，发现" + findings.size() + "项风险。"));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("visibleProjectCount", projectCount);
        metrics.put("incompleteProjectCount", incompleteProjectCount);
        metrics.put("analyzedProjectCount", projectCount - incompleteProjectCount);
        metrics.putAll(costTotals);
        metrics.put("expenseApplicationCount", expenseApplicationCount);
        result.put("metrics", metrics);
        result.put("dataGaps", dataGaps);
        result.put("projectMetrics", projectMetrics);
        result.put("findings", findings);
        result.put("sources", sources);
        result.put("appliedRules", new ArrayList<>(appliedRules));
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> asMaps(Object value) {
        if (!(value instanceof List)) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : (List<?>) value) {
            if (item instanceof Map) {
                result.add((Map<String, Object>) item);
            }
        }
        return result;
    }
}
