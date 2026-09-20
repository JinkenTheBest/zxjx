package cn.iocoder.yudao.module.project.service.ai.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiFailureMessages;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotApplicationService.REPORT_ANALYSIS_FAILED;

@Component
public class ProjectAiDashboardAssembler {

    private static final String STATUS_SUCCESS = "success";
    private static final String STATUS_PARTIAL = "partial";
    private static final String STATUS_FAILED = "failed";
    private static final String MANAGEMENT_ADVICE = "management-advice";
    private static final String MANAGEMENT_STATUS_SUCCESS = "SUCCESS";
    private static final String MANAGEMENT_STATUS_DEGRADED = "DEGRADED";
    private static final String MANAGEMENT_FAILURE_CODE = "AI_MANAGEMENT_SUGGESTION_UNAVAILABLE";
    private static final String SCOPE_LABEL = "当前数据权限范围";
    private static final int MAX_MANAGEMENT_FINDINGS = 20;

    private static final Map<String, String> SECTION_TITLES = sectionTitles();
    private static final Map<String, List<String>> SECTION_REPORT_CODES = sectionReportCodes();
    private static final Map<String, String> REPORT_TITLES = reportTitles();

    public ProjectAiDashboardRespVO assemble(ProjectAiAnalysisTaskDO task, ProjectAiAnalysisResultDO result) {
        Map<String, Object> resultJson = safeMap(result == null ? null : result.getResultJson());
        Map<String, Object> evidenceJson = safeMap(result == null ? null : result.getEvidenceJson());
        Map<String, Object> reports = safeMap(resultJson.get("reports"));
        Map<String, Object> evidenceReports = safeMap(evidenceJson.get("reports"));
        Map<String, Object> managementReport = safeMap(reports.get(MANAGEMENT_ADVICE));
        List<String> failedReports = stringList(resultJson.get("failedReports"));

        List<ProjectAiDashboardRespVO.Section> sections = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : SECTION_REPORT_CODES.entrySet()) {
            sections.add(assembleReportSection(task, entry.getKey(), entry.getValue(), reports,
                    evidenceReports, failedReports));
        }
        sections.add(assembleManagementSection(managementReport, countEvidenceSources(evidenceReports)));

        String status = task.getStatus();
        String errorMessage = result == null ? task.getErrorMessage() : null;
        if (!isManagementSuccess(managementReport) && STATUS_SUCCESS.equals(status)) {
            status = STATUS_PARTIAL;
            errorMessage = ProjectAiFailureMessages.describe(managementFailureCode(managementReport));
        }
        if (result != null) {
            List<String> issues = new ArrayList<>();
            for (ProjectAiDashboardRespVO.Section section : sections) {
                if (!STATUS_SUCCESS.equals(section.getStatus())) {
                    issues.add(section.getTitle() + "：" + section.getSummary());
                }
            }
            errorMessage = issues.isEmpty() ? null : String.join("；", issues);
            if (!issues.isEmpty() && STATUS_SUCCESS.equals(status)) status = STATUS_PARTIAL;
        }
        return new ProjectAiDashboardRespVO()
                .setRunId(String.valueOf(task.getId()))
                .setStatus(status)
                .setGeneratedAt(resolveGeneratedAt(task, result))
                .setScopeLabel(SCOPE_LABEL)
                .setRuleVersions(extractRuleVersions(reports))
                .setErrorMessage(errorMessage)
                .setSections(sections);
    }

    public List<ProjectAiDashboardSourceRespVO> assembleSources(Long runId, String sectionKey, String findingId,
            ProjectAiAnalysisResultDO result) {
        Map<String, Object> resultJson = safeMap(result.getResultJson());
        List<String> reportCodes = resolveFindingReportCodes(
                sectionKey, findingId, safeMap(resultJson.get("reports")));
        if (!SECTION_TITLES.containsKey(sectionKey)) {
            throw new IllegalArgumentException("Unsupported AI dashboard section: " + sectionKey);
        }
        if (reportCodes.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> evidenceReports = safeMap(safeMap(result.getEvidenceJson()).get("reports"));
        List<ProjectAiDashboardSourceRespVO> sources = new ArrayList<>();
        for (String reportCode : reportCodes) {
            Map<String, Object> reportEvidence = safeMap(evidenceReports.get(reportCode));
            for (Object rowValue : safeList(reportEvidence.get("rows"))) {
                Map<String, Object> row = safeMap(rowValue);
                int sourceIndex = sources.size();
                sources.add(new ProjectAiDashboardSourceRespVO()
                        .setId(runId + ":" + findingId + ":" + sourceIndex)
                        .setFindingId(findingId)
                        .setSourceType(reportCode)
                        .setSourceNo(firstText(row, "sourceNo", "projectCode", "sourceId", "dimension", "itemName"))
                        .setProjectId(text(row.get("projectId")))
                        .setProjectCode(text(row.get("projectCode")))
                        .setProjectName(text(row.get("projectName")))
                        .setLabel(firstText(row, "itemName", "projectName", "dimension", "reportName", "sourceType"))
                        .setValue(metricValue(row))
                        .setCapturedAt(result.getCreateTime()));
            }
        }
        return sources;
    }

    private ProjectAiDashboardRespVO.Section assembleReportSection(ProjectAiAnalysisTaskDO task,
            String sectionKey, List<String> reportCodes, Map<String, Object> reports,
            Map<String, Object> evidenceReports, List<String> failedReports) {
        List<String> summaries = new ArrayList<>();
        List<ProjectAiDashboardRespVO.Metric> metrics = new ArrayList<>();
        List<ProjectAiDashboardRespVO.Finding> findings = new ArrayList<>();
        int sourceCount = 0;
        int presentReports = 0;
        int failedCount = 0;
        boolean incomplete = false;
        for (String reportCode : reportCodes) {
            Map<String, Object> report = safeMap(reports.get(reportCode));
            int reportSourceCount = safeList(safeMap(evidenceReports.get(reportCode)).get("rows")).size();
            if (!report.isEmpty()) {
                presentReports++;
                addNonBlank(summaries, text(report.get("summary")));
                metrics.addAll(toMetrics(reportCode, safeMap(report.get("metrics"))));
                findings.addAll(toFindings(reportCode, safeList(report.get("findings")), reportSourceCount));
                incomplete |= STATUS_PARTIAL.equals(text(report.get("status")))
                        || STATUS_FAILED.equals(text(report.get("status")));
            }
            if (containsReportFailure(failedReports, reportCode)) {
                failedCount++;
            }
            sourceCount += reportSourceCount;
        }
        String status = sectionStatus(task.getStatus(), presentReports, failedCount);
        if (incomplete && STATUS_SUCCESS.equals(status)) status = STATUS_PARTIAL;
        for (String failure : failedReports) {
            if (failure.startsWith(sectionKey + ": ")) {
                status = presentReports == 0 ? STATUS_FAILED : STATUS_PARTIAL;
                addNonBlank(summaries, ProjectAiFailureMessages.describe(failure.substring(sectionKey.length() + 2)));
            }
        }
        if (summaries.isEmpty()) {
            summaries.add(presentReports == 0 ? "本次快照未包含该项分析结果，请重新分析。"
                    : findings.isEmpty() ? "本次分析已完成，未发现已配置规则范围内的异常。" : "请查看下方分析结论及来源。" );
        }
        return new ProjectAiDashboardRespVO.Section()
                .setKey(sectionKey)
                .setTitle(SECTION_TITLES.get(sectionKey))
                .setStatus(status)
                .setSummary(String.join(" ", summaries))
                .setMetrics(metrics)
                .setFindings(findings)
                .setSourceCount(sourceCount);
    }

    private ProjectAiDashboardRespVO.Section assembleManagementSection(
            Map<String, Object> managementReport, int sourceCount) {
        List<ProjectAiDashboardRespVO.Finding> findings = new ArrayList<>();
        boolean readable = isManagementReadable(managementReport);
        if (readable) {
            int index = 0;
            for (Object value : safeList(managementReport.get("suggestions"))) {
                Map<String, Object> suggestion = safeMap(value);
                findings.add(new ProjectAiDashboardRespVO.Finding()
                        .setId(MANAGEMENT_ADVICE + ":" + index++)
                        .setTitle(text(suggestion.get("actionCode")))
                        .setDetail(text(suggestion.get("text")))
                        .setLevel(text(suggestion.get("priority")))
                        .setSourceCount(sourceCount));
            }
        }
        boolean success = isManagementSuccess(managementReport);
        return new ProjectAiDashboardRespVO.Section()
                .setKey(MANAGEMENT_ADVICE)
                .setTitle(SECTION_TITLES.get(MANAGEMENT_ADVICE))
                .setStatus(success ? STATUS_SUCCESS : STATUS_PARTIAL)
                .setSummary(success ? findings.isEmpty() ? "本次分析依据不足以提出具体管理建议。" : "已基于本次结构化快照生成管理建议"
                        : ProjectAiFailureMessages.describe(managementFailureCode(managementReport)))
                .setFindings(findings)
                .setSourceCount(sourceCount);
    }

    private boolean isManagementSuccess(Map<String, Object> managementReport) {
        return MANAGEMENT_STATUS_SUCCESS.equals(text(managementReport.get("status")))
                && hasValidManagementSuggestions(managementReport.get("suggestions"));
    }

    private boolean isManagementReadable(Map<String, Object> managementReport) {
        String status = text(managementReport.get("status"));
        return (MANAGEMENT_STATUS_SUCCESS.equals(status) || MANAGEMENT_STATUS_DEGRADED.equals(status))
                && hasValidManagementSuggestions(managementReport.get("suggestions"));
    }

    private boolean hasValidManagementSuggestions(Object value) {
        if (!(value instanceof List)) {
            return false;
        }
        List<Object> suggestions = safeList(value);
        if (suggestions.size() > MAX_MANAGEMENT_FINDINGS) {
            return false;
        }
        for (Object item : suggestions) {
            Map<String, Object> suggestion = safeMap(item);
            if (text(suggestion.get("actionCode")).isEmpty()
                    || text(suggestion.get("priority")).isEmpty()
                    || text(suggestion.get("text")).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private String managementFailureCode(Map<String, Object> managementReport) {
        String failureCode = text(managementReport.get("failureCode"));
        return failureCode.startsWith("AI_") ? failureCode : MANAGEMENT_FAILURE_CODE;
    }

    private List<ProjectAiDashboardRespVO.Metric> toMetrics(String reportCode, Map<String, Object> values) {
        List<ProjectAiDashboardRespVO.Metric> metrics = new ArrayList<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            if (!isScalar(entry.getValue())) {
                continue;
            }
            metrics.add(new ProjectAiDashboardRespVO.Metric()
                    .setLabel(REPORT_TITLES.getOrDefault(reportCode, reportCode) + " · " + entry.getKey())
                    .setValue(text(entry.getValue())));
        }
        return metrics;
    }

    private List<ProjectAiDashboardRespVO.Finding> toFindings(
            String reportCode, List<Object> values, int sourceCount) {
        List<ProjectAiDashboardRespVO.Finding> findings = new ArrayList<>();
        int index = 0;
        for (Object value : values) {
            Map<String, Object> finding = safeMap(value);
            findings.add(new ProjectAiDashboardRespVO.Finding()
                    .setId(reportCode + ":" + index++)
                    .setTitle(text(finding.get("title")))
                    .setDetail(text(finding.get("description")))
                    .setLevel(text(finding.get("riskLevel")))
                    .setMetrics(toMetrics(reportCode, safeMap(finding.get("evidence"))))
                    .setSourceCount(sourceCount));
        }
        return findings;
    }

    private List<String> resolveFindingReportCodes(String sectionKey, String findingId,
            Map<String, Object> reports) {
        if (SECTION_REPORT_CODES.containsKey(sectionKey) && (sectionKey + ":summary").equals(findingId)) {
            return SECTION_REPORT_CODES.get(sectionKey);
        }
        if ("management-advice".equals(sectionKey)) {
            if (!hasFindingIndex(findingId, "management-advice", MAX_MANAGEMENT_FINDINGS)) {
                return Collections.emptyList();
            }
            List<String> reportCodes = new ArrayList<>();
            for (List<String> sectionReportCodes : SECTION_REPORT_CODES.values()) {
                reportCodes.addAll(sectionReportCodes);
            }
            return reportCodes;
        }
        List<String> sectionReportCodes = SECTION_REPORT_CODES.get(sectionKey);
        int separatorIndex = findingId == null ? -1 : findingId.lastIndexOf(':');
        if (sectionReportCodes == null || separatorIndex <= 0) {
            return Collections.emptyList();
        }
        String reportCode = findingId.substring(0, separatorIndex);
        int findingCount = safeList(safeMap(reports.get(reportCode)).get("findings")).size();
        if (!sectionReportCodes.contains(reportCode) || !hasFindingIndex(findingId, reportCode, findingCount)) {
            return Collections.emptyList();
        }
        return Collections.singletonList(reportCode);
    }

    private boolean hasFindingIndex(String findingId, String prefix, int findingCount) {
        if (findingId == null || !findingId.startsWith(prefix + ":")) {
            return false;
        }
        try {
            int index = Integer.parseInt(findingId.substring(prefix.length() + 1));
            return index >= 0 && index < findingCount;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private int countEvidenceSources(Map<String, Object> evidenceReports) {
        int sourceCount = 0;
        for (Object evidence : evidenceReports.values()) {
            sourceCount += safeList(safeMap(evidence).get("rows")).size();
        }
        return sourceCount;
    }

    private Map<String, String> extractRuleVersions(Map<String, Object> reports) {
        Map<String, String> versions = new LinkedHashMap<>();
        for (Map.Entry<String, Object> reportEntry : reports.entrySet()) {
            for (Object ruleValue : safeList(safeMap(reportEntry.getValue()).get("appliedRules"))) {
                Map<String, Object> rule = safeMap(ruleValue);
                String code = text(rule.get("code"));
                String version = text(rule.get("version"));
                if (!code.isEmpty() && !version.isEmpty()) {
                    versions.put(code, version);
                }
            }
        }
        return versions;
    }

    private String sectionStatus(String taskStatus, int presentReports, int failedCount) {
        if (STATUS_FAILED.equals(taskStatus) || presentReports == 0) {
            return STATUS_FAILED.equals(taskStatus) ? STATUS_FAILED : STATUS_PARTIAL;
        }
        return failedCount > 0 ? STATUS_PARTIAL : STATUS_SUCCESS;
    }

    private boolean containsReportFailure(List<String> failures, String reportCode) {
        return failures.contains(reportCode + ": " + REPORT_ANALYSIS_FAILED);
    }

    private LocalDateTime resolveGeneratedAt(ProjectAiAnalysisTaskDO task, ProjectAiAnalysisResultDO result) {
        if (result != null && result.getCreateTime() != null) {
            return result.getCreateTime();
        }
        return task.getUpdateTime() == null ? task.getCreateTime() : task.getUpdateTime();
    }

    private String metricValue(Map<String, Object> row) {
        if (!row.containsKey("metricValue")) {
            if ("labor".equals(text(row.get("costType")))) return text(row.get("workHours")) + " 小时";
            if (row.containsKey("amount")) return text(row.get("amount")) + " 元";
            if (row.containsKey("progressPercent")) return text(row.get("progressPercent")) + "%";
        }
        String value = text(row.get("metricValue"));
        String unit = text(row.get("metricUnit"));
        return unit.isEmpty() ? value : value + " " + unit;
    }

    private String firstText(Map<String, Object> values, String... keys) {
        for (String key : keys) {
            String value = text(values.get(key));
            if (!value.isEmpty()) {
                return value;
            }
        }
        return "";
    }

    private void addNonBlank(List<String> values, String value) {
        if (!value.isEmpty()) {
            values.add(value);
        }
    }

    private boolean isScalar(Object value) {
        return value == null || value instanceof CharSequence || value instanceof Number || value instanceof Boolean;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> safeMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : Collections.emptyMap();
    }

    @SuppressWarnings("unchecked")
    private List<Object> safeList(Object value) {
        return value instanceof List ? (List<Object>) value : Collections.emptyList();
    }

    private List<String> stringList(Object value) {
        List<String> result = new ArrayList<>();
        for (Object item : safeList(value)) {
            result.add(text(item));
        }
        return result;
    }

    private static Map<String, String> sectionTitles() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("project-summary", "项目经营摘要");
        result.put("cost-risk", "成本风险提醒");
        result.put("inventory-warning", "库存预警分析");
        result.put("expense-anomaly", "费用异常提示");
        result.put("management-advice", "管理建议");
        return Collections.unmodifiableMap(result);
    }

    private static Map<String, List<String>> sectionReportCodes() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        result.put("project-summary", Arrays.asList("overdue_projects", "project_progress", "project_status",
                "project_rank", "receipt_trend", "work_hours"));
        result.put("cost-risk", Arrays.asList("profit_rank", "cost_structure"));
        result.put("inventory-warning", Arrays.asList("material", "warning_list"));
        result.put("expense-anomaly", Collections.singletonList("expense"));
        return Collections.unmodifiableMap(result);
    }

    private static Map<String, String> reportTitles() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("overdue_projects", "逾期项目");
        result.put("project_progress", "项目进度");
        result.put("project_status", "项目状态");
        result.put("project_rank", "项目排行");
        result.put("receipt_trend", "回款趋势");
        result.put("work_hours", "工时");
        result.put("profit_rank", "利润排行");
        result.put("cost_structure", "成本结构");
        result.put("material", "物料");
        result.put("warning_list", "预警清单");
        result.put("expense", "费用");
        return Collections.unmodifiableMap(result);
    }

}
