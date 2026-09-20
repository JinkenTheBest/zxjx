package cn.iocoder.yudao.module.project.service.ai.dashboard;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRunRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourcePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotApplicationService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiDashboardServiceImplTest {

    private static final Long TENANT_ID = 164L;
    private static final Long USER_ID = 227L;
    private static final String SCOPE_KEY = "164:scope-hash";

    private ProjectAiSnapshotApplicationService snapshotApplicationService;
    private ProjectAiAnalysisTaskMapper taskMapper;
    private ProjectAiAnalysisResultMapper resultMapper;
    private PermissionCommonApi permissionApi;
    private ProjectAiDashboardServiceImpl service;

    @BeforeEach
    void setUp() {
        snapshotApplicationService = mock(ProjectAiSnapshotApplicationService.class);
        taskMapper = mock(ProjectAiAnalysisTaskMapper.class);
        resultMapper = mock(ProjectAiAnalysisResultMapper.class);
        permissionApi = mock(PermissionCommonApi.class);
        service = new ProjectAiDashboardServiceImpl(snapshotApplicationService, taskMapper, resultMapper,
                permissionApi, new ProjectAiDashboardAssembler());
    }

    @Test
    void shouldReturnLatestSnapshotAsFiveOrderedPersistedSections() {
        ProjectAiAnalysisTaskDO task = snapshotTask(101L, "success", SCOPE_KEY);
        ProjectAiAnalysisResultDO result = snapshotResult(101L);
        castMap(result.getResultJson().get("reports")).put("management-advice",
                managementAdvice("SUCCESS", null, "Review delayed projects"));
        when(taskMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.singletonList(task));
        when(resultMapper.selectListByTaskId(101L)).thenReturn(Collections.singletonList(result));

        try (MockedStatic<SecurityFrameworkUtils> security = authenticatedUser();
             MockedStatic<TenantContextHolder> tenant = tenantContext()) {
            ProjectAiDashboardRespVO dashboard = service.getLatest();

            assertEquals("101", dashboard.getRunId());
            assertEquals("success", dashboard.getStatus());
            assertEquals(Arrays.asList("project-summary", "cost-risk", "inventory-warning",
                            "expense-anomaly", "management-advice"),
                    dashboard.getSections().stream().map(section -> section.getKey())
                            .collect(Collectors.toList()));
            assertEquals("Review delayed projects", dashboard.getSections().get(4).getFindings().get(0).getDetail());
            assertEquals(2, dashboard.getSections().get(0).getSourceCount());
            assertEquals("project_progress:0", dashboard.getSections().get(0).getFindings().get(0).getId());
            assertEquals(2, dashboard.getSections().get(0).getFindings().get(0).getSourceCount());
            assertEquals(2, dashboard.getSections().get(4).getFindings().get(0).getSourceCount());
        }
    }

    @Test
    void shouldReusePersistedManagementAdviceForRepeatedLatestAndRunReads() {
        ProjectAiAnalysisTaskDO task = snapshotTask(105L, "success", SCOPE_KEY);
        ProjectAiAnalysisResultDO result = snapshotResult(105L);
        castMap(result.getResultJson().get("reports")).put("management-advice",
                managementAdvice("SUCCESS", null, "Persisted advice"));
        when(taskMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.singletonList(task));
        when(taskMapper.selectById(105L)).thenReturn(task);
        when(resultMapper.selectListByTaskId(105L)).thenReturn(Collections.singletonList(result));

        try (MockedStatic<SecurityFrameworkUtils> security = authenticatedUser();
             MockedStatic<TenantContextHolder> tenant = tenantContext()) {
            ProjectAiDashboardRespVO latestFirst = service.getLatest();
            ProjectAiDashboardRespVO latestSecond = service.getLatest();
            ProjectAiDashboardRunRespVO runFirst = service.getRun(105L);
            ProjectAiDashboardRunRespVO runSecond = service.getRun(105L);

            assertEquals("Persisted advice", latestFirst.getSections().get(4).getFindings().get(0).getDetail());
            assertEquals("Persisted advice", latestSecond.getSections().get(4).getFindings().get(0).getDetail());
            assertEquals("Persisted advice", runFirst.getDashboard().getSections().get(4).getFindings().get(0)
                    .getDetail());
            assertEquals("Persisted advice", runSecond.getDashboard().getSections().get(4).getFindings().get(0)
                    .getDetail());
        }
    }

    @Test
    void shouldExposeFixedPartialStateForDegradedPersistedManagementAdviceWithoutModelCall() {
        ProjectAiAnalysisTaskDO task = snapshotTask(106L, "success", SCOPE_KEY);
        ProjectAiAnalysisResultDO result = snapshotResult(106L);
        castMap(result.getResultJson().get("reports")).put("management-advice",
                managementAdvice("DEGRADED", "AI_MANAGEMENT_SUGGESTION_UNAVAILABLE", null));
        when(taskMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.singletonList(task));
        when(resultMapper.selectListByTaskId(106L)).thenReturn(Collections.singletonList(result));

        try (MockedStatic<SecurityFrameworkUtils> security = authenticatedUser();
             MockedStatic<TenantContextHolder> tenant = tenantContext()) {
            ProjectAiDashboardRespVO dashboard = service.getLatest();

            assertEquals("partial", dashboard.getStatus());
            assertEquals("partial", dashboard.getSections().get(4).getStatus());
            assertEquals("AI_MANAGEMENT_SUGGESTION_UNAVAILABLE", dashboard.getSections().get(4).getSummary());
        }
    }

    @Test
    void shouldExposeFixedPartialStateForLegacySnapshotWithoutManagementAdvice() {
        ProjectAiAnalysisTaskDO task = snapshotTask(107L, "success", SCOPE_KEY);
        ProjectAiAnalysisResultDO result = snapshotResult(107L);
        when(taskMapper.selectById(107L)).thenReturn(task);
        when(resultMapper.selectListByTaskId(107L)).thenReturn(Collections.singletonList(result));

        try (MockedStatic<SecurityFrameworkUtils> security = authenticatedUser();
             MockedStatic<TenantContextHolder> tenant = tenantContext()) {
            ProjectAiDashboardRunRespVO run = service.getRun(107L);

            assertEquals("partial", run.getStatus());
            assertEquals("partial", run.getDashboard().getSections().get(4).getStatus());
            assertEquals("AI_MANAGEMENT_SUGGESTION_UNAVAILABLE",
                    run.getDashboard().getSections().get(4).getSummary());
        }
    }

    @Test
    void shouldRefreshThroughRegisteredSnapshotApplicationServiceAndReturnRun() {
        ProjectAiAnalysisTaskDO task = snapshotTask(102L, "running", SCOPE_KEY);
        when(snapshotApplicationService.refreshCurrentUser(any(LocalDate.class))).thenReturn(task);

        ProjectAiDashboardRunRespVO run = service.refresh();

        assertEquals("102", run.getRunId());
        assertEquals("running", run.getStatus());
        verify(snapshotApplicationService).refreshCurrentUser(any(LocalDate.class));
    }

    @Test
    void shouldMarkSectionPartialFromCurrentSnapshotFailureMarker() {
        ProjectAiAnalysisTaskDO task = snapshotTask(104L, "partial", SCOPE_KEY);
        ProjectAiAnalysisResultDO result = snapshotResult(104L);
        castMap(result.getResultJson().get("reports")).put("management-advice",
                managementAdvice("SUCCESS", null, "Persisted advice"));
        result.getResultJson().put("failedReports",
                Collections.singletonList("expense: REPORT_ANALYSIS_FAILED"));
        when(taskMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.singletonList(task));
        when(resultMapper.selectListByTaskId(104L)).thenReturn(Collections.singletonList(result));

        try (MockedStatic<SecurityFrameworkUtils> security = authenticatedUser();
             MockedStatic<TenantContextHolder> tenant = tenantContext()) {
            ProjectAiDashboardRespVO dashboard = service.getLatest();

            assertEquals("partial", dashboard.getSections().get(3).getStatus());
        }
    }

    @Test
    void shouldRejectRunOutsideCurrentDataScopeAsNotFound() {
        when(taskMapper.selectById(103L)).thenReturn(snapshotTask(103L, "success", "164:other-scope"));

        try (MockedStatic<SecurityFrameworkUtils> security = authenticatedUser();
             MockedStatic<TenantContextHolder> tenant = tenantContext()) {
            ServiceException exception = assertThrows(ServiceException.class, () -> service.getRun(103L));
            assertEquals(1_050_900_000, exception.getCode());
        }
    }

    @Test
    void shouldPageOnlyPersistedSourcesForTheAuthorizedRunAndSection() {
        ProjectAiAnalysisTaskDO task = snapshotTask(101L, "success", SCOPE_KEY);
        when(taskMapper.selectById(101L)).thenReturn(task);
        when(resultMapper.selectListByTaskId(101L)).thenReturn(Collections.singletonList(snapshotResult(101L)));
        ProjectAiDashboardSourcePageReqVO reqVO = new ProjectAiDashboardSourcePageReqVO()
                .setRunId(101L).setSectionKey("project-summary").setFindingId("project_progress:0");
        reqVO.setPageNo(2);
        reqVO.setPageSize(1);

        try (MockedStatic<SecurityFrameworkUtils> security = authenticatedUser();
             MockedStatic<TenantContextHolder> tenant = tenantContext()) {
            PageResult<ProjectAiDashboardSourceRespVO> page = service.getSourcePage(reqVO);

            assertEquals(2L, page.getTotal());
            assertEquals(1, page.getList().size());
            assertEquals("P-002", page.getList().get(0).getProjectCode());
            assertEquals("project_progress:0", page.getList().get(0).getFindingId());
            assertNotNull(page.getList().get(0).getId());
        }
    }

    @Test
    void shouldNotReturnSourcesWhenFindingDoesNotBelongToRequestedSection() {
        ProjectAiAnalysisTaskDO task = snapshotTask(101L, "success", SCOPE_KEY);
        when(taskMapper.selectById(101L)).thenReturn(task);
        when(resultMapper.selectListByTaskId(101L)).thenReturn(Collections.singletonList(snapshotResult(101L)));
        ProjectAiDashboardSourcePageReqVO reqVO = new ProjectAiDashboardSourcePageReqVO()
                .setRunId(101L).setSectionKey("project-summary").setFindingId("expense:0");

        try (MockedStatic<SecurityFrameworkUtils> security = authenticatedUser();
             MockedStatic<TenantContextHolder> tenant = tenantContext()) {
            PageResult<ProjectAiDashboardSourceRespVO> page = service.getSourcePage(reqVO);

            assertEquals(0L, page.getTotal());
            assertEquals(Collections.emptyList(), page.getList());
        }
    }

    private MockedStatic<SecurityFrameworkUtils> authenticatedUser() {
        MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class);
        security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(USER_ID);
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO();
        permission.setAll(false);
        permission.setSelf(true);
        permission.setDeptIds(Collections.singleton(10L));
        when(permissionApi.getDeptDataPermission(USER_ID)).thenReturn(permission);
        when(snapshotApplicationService.buildSnapshotScope(TENANT_ID, USER_ID, permission))
                .thenReturn(new ProjectAiSnapshotApplicationService.SnapshotScope(TENANT_ID, USER_ID, SCOPE_KEY));
        return security;
    }

    private MockedStatic<TenantContextHolder> tenantContext() {
        MockedStatic<TenantContextHolder> tenant = mockStatic(TenantContextHolder.class);
        tenant.when(TenantContextHolder::getRequiredTenantId).thenReturn(TENANT_ID);
        return tenant;
    }

    private ProjectAiAnalysisTaskDO snapshotTask(Long id, String status, String scopeKey) {
        ProjectAiAnalysisTaskDO task = ProjectAiAnalysisTaskDO.builder()
                .id(id).bizType("ai_analysis").bizId(0L).triggerType("manual_refresh")
                .scopeKey(scopeKey).snapshotDate(LocalDate.of(2026, 8, 25)).status(status).build();
        task.setCreateTime(LocalDateTime.of(2026, 8, 25, 9, 0));
        task.setUpdateTime(LocalDateTime.of(2026, 8, 25, 9, 1));
        return task;
    }

    private ProjectAiAnalysisResultDO snapshotResult(Long taskId) {
        Map<String, Object> projectReport = report("Visible projects 2", Arrays.asList(
                source("P-001", "Project One", "80.00"),
                source("P-002", "Project Two", "40.00")));
        projectReport.put("findings", Collections.singletonList(finding(
                "report_summary_generated", "normal", "Project progress summarized")));
        Map<String, Object> reports = new LinkedHashMap<>();
        reports.put("project_progress", projectReport);
        reports.put("cost_structure", report("Cost remains controlled", Collections.emptyList()));
        reports.put("material", report("Inventory warning found", Collections.emptyList()));
        reports.put("expense", report("Expense facts generated", Collections.emptyList()));
        Map<String, Object> resultJson = new LinkedHashMap<>();
        resultJson.put("snapshotDate", "2026-08-25");
        resultJson.put("scopeKey", SCOPE_KEY);
        resultJson.put("reports", reports);
        resultJson.put("failedReports", Collections.emptyList());

        Map<String, Object> evidenceReports = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : reports.entrySet()) {
            Map<String, Object> report = castMap(entry.getValue());
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("reportCode", entry.getKey());
            evidence.put("rows", report.get("rows"));
            evidenceReports.put(entry.getKey(), evidence);
        }
        Map<String, Object> evidenceJson = new LinkedHashMap<>();
        evidenceJson.put("reports", evidenceReports);

        ProjectAiAnalysisResultDO result = ProjectAiAnalysisResultDO.builder()
                .id(501L).taskId(taskId).bizType("ai_analysis").bizId(0L)
                .summary("AI snapshot reports success=4, failed=0")
                .resultJson(resultJson).evidenceJson(evidenceJson).modelName("snapshot-lifecycle-v1").build();
        result.setCreateTime(LocalDateTime.of(2026, 8, 25, 9, 1));
        return result;
    }

    private Map<String, Object> report(String summary, List<Map<String, Object>> rows) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("summary", summary);
        report.put("metrics", Collections.singletonMap("rowCount", rows.size()));
        report.put("findings", Collections.emptyList());
        report.put("rows", rows);
        return report;
    }

    private Map<String, Object> source(String projectCode, String projectName, String metricValue) {
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("reportName", "Project progress");
        source.put("projectCode", projectCode);
        source.put("projectName", projectName);
        source.put("metricName", "Progress");
        source.put("metricValue", metricValue);
        source.put("metricUnit", "%");
        return source;
    }

    private Map<String, Object> finding(String type, String riskLevel, String title) {
        Map<String, Object> finding = new LinkedHashMap<>();
        finding.put("type", type);
        finding.put("riskLevel", riskLevel);
        finding.put("title", title);
        finding.put("description", title);
        finding.put("evidence", Collections.singletonMap("rowCount", 2));
        return finding;
    }

    private Map<String, Object> managementAdvice(String status, String failureCode, String text) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("status", status);
        report.put("modelName", status.equals("SUCCESS") ? "qwen3.7-plus" : null);
        report.put("failureCode", failureCode);
        if (text == null) {
            report.put("suggestions", Collections.emptyList());
        } else {
            Map<String, Object> suggestion = new LinkedHashMap<>();
            suggestion.put("actionCode", "REVIEW_PROGRESS");
            suggestion.put("priority", "high");
            suggestion.put("text", text);
            report.put("suggestions", Collections.singletonList(suggestion));
        }
        return report;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        return (Map<String, Object>) value;
    }

}
