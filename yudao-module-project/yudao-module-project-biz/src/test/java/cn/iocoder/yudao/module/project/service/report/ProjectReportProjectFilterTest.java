package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.*;
import cn.iocoder.yudao.module.project.dal.mysql.config.*;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.dashboard.ProjectDashboardServiceImpl;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockHttpServletResponse;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectReportProjectFilterTest {
    private final ProjectCostLedgerMapper costs = mock(ProjectCostLedgerMapper.class);
    private final ProjectDashboardServiceImpl dashboard = new ProjectDashboardServiceImpl();
    private final ProjectReportExportServiceImpl exporter = new ProjectReportExportServiceImpl();

    ProjectReportProjectFilterTest() {
        ProjectBaseMapper projects = mock(ProjectBaseMapper.class);
        when(projects.selectListForDashboardExpenseProjects(anyCollection())).thenAnswer(call -> {
            List<ProjectBaseDO> result = new ArrayList<>();
            for (Long id : (Collection<Long>) call.getArgument(0)) {
                result.add(ProjectBaseDO.builder().id(id).projectCode("P" + id).projectName("同名项目").build());
            }
            return result;
        });
        ReflectionTestUtils.setField(dashboard, "projectCostLedgerMapper", costs);
        ReflectionTestUtils.setField(dashboard, "projectBaseMapper", projects);
        ReflectionTestUtils.setField(exporter, "projectDashboardService", dashboard);
        when(costs.selectListForDashboardCostStructure()).thenReturn(Arrays.asList(
                row(1L, "cost_apply", "freight", "10.12"),
                row(1L, "material_requisition", "material", "20.34"),
                row(2L, "material_requisition", "material", "80.55")));
    }

    @Test void expenseFiltersBeforeBothProjectAndTypeAggregation() {
        cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO result = dashboard.getExpense(null, null, 1L);
        assertEquals(new BigDecimal("30.46"), result.getTotalAmount());
        assertEquals(1L, result.getApplyCount());
        assertEquals(1, result.getProjectExpenseList().size());
        assertEquals(1L, result.getProjectExpenseList().get(0).getProjectId());
        assertEquals(2, result.getCostTypeExpenseList().size());
        assertEquals(new BigDecimal("30.46"), result.getCostTypeExpenseList().stream().map(r -> r.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test void structureKeepsSelectedProjectCategoriesAndSources() {
        cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCostStructureRespVO result = dashboard.getCostStructure(null, null, 1L);
        assertEquals(new BigDecimal("30.46"), result.getTotalCostAmount());
        assertEquals(2L, result.getLedgerCount());
        assertEquals(2, result.getCostTypeStructureList().size());
        assertEquals(2, result.getSourceTypeStructureList().size());
        assertEquals(new BigDecimal("30.46"), result.getSourceTypeStructureList().stream().map(r -> r.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test void clearingSelectionRestoresAllAndInvisibleProjectReturnsEmpty() {
        assertEquals(new BigDecimal("111.01"), dashboard.getExpense().getTotalAmount());
        assertEquals(2, dashboard.getExpense().getProjectExpenseList().size());
        assertEquals(new BigDecimal("111.01"), dashboard.getCostStructure().getTotalCostAmount());
        assertTrue(dashboard.getExpense(null, null, 99L).getProjectExpenseList().isEmpty());
        assertTrue(dashboard.getCostStructure(null, null, 99L).getSourceTypeStructureList().isEmpty());
    }

    @Test void projectAndMonthAreAppliedTogether() {
        LocalDate start = LocalDate.of(2026, 11, 1), end = start.plusMonths(1);
        when(costs.selectListForDashboardCostPeriod(start, end)).thenReturn(Arrays.asList(
                row(1L, "material_requisition", "material", "5.25"), row(2L, "material_requisition", "material", "100")));
        for (String code : Arrays.asList("expense", "cost-structure")) {
            ProjectReportExportResult result = exporter.exportReport(new ProjectReportExportReqVO().setReportCode(code)
                    .setProjectId(1L).setStartMonth("2026-11").setEndMonth("2026-11"));
            assertEquals(2, result.getRows().size());
            assertTrue(result.getRows().stream().allMatch(r -> "5.25".equals(r.getMetricValue())));
        }
        verify(costs, times(2)).selectListForDashboardCostPeriod(start, end);
        verify(costs, never()).selectListForDashboardCostStructure();
    }

    @Test void queryAndExcelCarrySameProjectAndKeepCategoryRows() throws Exception {
        for (String code : Arrays.asList("expense", "cost_structure")) {
            ProjectReportQueryServiceImpl query = queryService(code);
            ProjectReportExportReqVO request = new ProjectReportExportReqVO().setReportCode(code).setProjectId(2L);
            assertEquals(2L, request.toQueryRequest().getProjectId());
            ProjectReportQueryRespVO result = query.queryReport(request.toQueryRequest());
            assertEquals(2, result.getRows().size());
            assertEquals(2, result.getSections().size());
            assertTrue(result.getRows().stream().allMatch(row -> new BigDecimal("80.55").compareTo(new BigDecimal(String.valueOf(row.get("amount")))) == 0));
            MockHttpServletResponse response = new MockHttpServletResponse();
            new ProjectReportExcelWriter().write(response, result, request);
            try (org.apache.poi.ss.usermodel.Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                assertEquals(2, workbook.getSheetAt(0).getLastRowNum());
            }
        }
    }

    @Test void invalidOrUnsupportedSelectionDoesNotSilentlyIgnoreProject() {
        assertThrows(ServiceException.class, () -> exporter.exportReport(new ProjectReportExportReqVO().setReportCode("expense").setProjectId(0L)));
        assertThrows(ServiceException.class, () -> exporter.exportReport(new ProjectReportExportReqVO().setReportCode("material").setProjectId(1L)));
        verifyNoInteractions(costs);
    }

    private ProjectReportQueryServiceImpl queryService(String code) {
        ProjectListViewDefMapper views = mock(ProjectListViewDefMapper.class);
        ProjectListColumnDefMapper columns = mock(ProjectListColumnDefMapper.class);
        ProjectListViewDefDO definition = new ProjectListViewDefDO();
        definition.setId(1L); definition.setViewCode(code); definition.setViewName("费用报表"); definition.setScene("report");
        when(views.selectByViewCode(code)).thenReturn(definition);
        ProjectListColumnDefDO column = new ProjectListColumnDefDO();
        column.setFieldCode("amount"); column.setVisible(true); column.setTitle("金额");
        when(columns.selectListByViewId(1L)).thenReturn(Collections.singletonList(column));
        ProjectReportQueryServiceImpl query = new ProjectReportQueryServiceImpl();
        ReflectionTestUtils.setField(query, "projectListViewDefMapper", views);
        ReflectionTestUtils.setField(query, "projectListColumnDefMapper", columns);
        ReflectionTestUtils.setField(query, "projectReportExportService", exporter);
        ReflectionTestUtils.setField(query, "projectReportPresentationRegistry", new ProjectReportPresentationRegistry());
        return query;
    }

    private ProjectCostLedgerDO row(Long id, String source, String type, String amount) {
        return ProjectCostLedgerDO.builder().projectId(id).sourceType(source).costType(type).amount(new BigDecimal(amount)).build();
    }
}
