package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.config.*;
import cn.iocoder.yudao.module.project.dal.mysql.config.*;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO;
import cn.iocoder.yudao.module.project.service.dashboard.ProjectDashboardService;
import org.springframework.mock.web.MockHttpServletResponse;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.usermodel.Workbook;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectReportQuantityQueryTest {
    @Test
    void departmentFilterSummariesUseVisibleHistoricalContribution() {
        ProjectReportExportRowRespVO department = row(1, "10", "3", "50").setDimension("部门");
        department.getAttributes().put("department_name", "原生产部");
        ProjectReportQueryRespVO result = service("work_hours", Arrays.asList(row(1, "10", "5", "50"), department))
                .queryReport(new ProjectReportQueryReqVO().setReportCode("work_hours").setFilters(Collections.singletonList(
                        new ProjectReportQueryReqVO.FilterReqVO().setFieldCode("department_name").setOperator("eq").setValue("原生产部"))));
        assertEquals(1, result.getRows().size());
        assertEquals("3", result.getRows().get(0).get("group_reported_qty"));
        assertEquals("1", result.getSummaryCards().stream().filter(c -> "报工数".equals(c.getTitle())).findFirst().get().getValue());
        assertEquals(1L, result.getSummaryCards().stream().filter(c -> "涉及项目".equals(c.getTitle())).findFirst().get().getValue());
    }

    @Test
    void exportMapsQuantityPrecisionAndKeepsAbsentFactsNull() {
        ProjectDashboardWorkHoursRespVO.ProjectWorkHoursRespVO task = new ProjectDashboardWorkHoursRespVO.ProjectWorkHoursRespVO();
        task.setProjectId(10L).setProjectName("项目甲").setProcessTaskId(9007199254740993L).setProcessName("加工")
                .setGroupReportedQty(new BigDecimal("1.23456789")).setReportCount(1L).setQuantityError("报工统计：历史目标缺失");
        ProjectDashboardService dashboard = mock(ProjectDashboardService.class);
        when(dashboard.getWorkHours()).thenReturn(new ProjectDashboardWorkHoursRespVO().setProjectWorkHoursList(Collections.singletonList(task)));
        ProjectReportExportServiceImpl service = new ProjectReportExportServiceImpl();
        ReflectionTestUtils.setField(service, "projectDashboardService", dashboard);
        ProjectReportExportResult result = service.exportReport(new ProjectReportExportReqVO().setReportCode("work_hours"));
        assertEquals("报工统计.xls", result.getFilename());
        ProjectReportExportRowRespVO row = result.getRows().get(0);
        assertEquals("1.23456789", row.getMetricValue());
        assertEquals("9007199254740993", row.getAttributes().get("process_task_id"));
        assertNull(row.getAttributes().get("target_qty"));
        assertEquals("报工统计：历史目标缺失", row.getAttributes().get("quantity_error"));
        assertFalse(row.getAttributes().containsKey("work_hours"));
    }

    @Test
    void spreadsheetKeepsEachProcessAndHasNoHoursColumns() throws Exception {
        ProjectReportQueryRespVO result = service("work_hours", Arrays.asList(row(1, "10", "2", "20"), row(2, "10", "8", "80")))
                .queryReport(new ProjectReportQueryReqVO().setReportCode("work_hours").setGroupBy(Collections.singletonList("project_name")));
        MockHttpServletResponse response = new MockHttpServletResponse();
        new ProjectReportExcelWriter().write(response, result, new ProjectReportExportReqVO().setReportCode("work_hours"));
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.getSheetAt(0);
            assertEquals(2, sheet.getLastRowNum());
            List<String> headings = new ArrayList<>();
            sheet.getRow(0).forEach(cell -> headings.add(cell.getStringCellValue()));
            assertTrue(headings.contains("工序累计已报量"));
            assertFalse(headings.stream().anyMatch(h -> h.contains("工时")));
            int processColumn = headings.indexOf("工序名称");
            assertEquals("工序1", sheet.getRow(1).getCell(processColumn).getStringCellValue());
            assertEquals("工序2", sheet.getRow(2).getCell(processColumn).getStringCellValue());
        }
    }

    @Test
    void groupingKeepsSeparateProcessTargetsAndProgress() {
        ProjectReportQueryServiceImpl service = service("work_hours", Arrays.asList(row(2, "10", "5", "50"), row(1, "20", "6", "30")));
        ProjectReportQueryRespVO result = service.queryReport(new ProjectReportQueryReqVO().setReportCode("work_hours")
                .setGroupBy(Collections.singletonList("project_name")));
        assertEquals(2, result.getRows().size());
        assertEquals(new HashSet<>(Arrays.asList("1", "2")), new HashSet<>(Arrays.asList(
                result.getRows().get(0).get("process_task_id"), result.getRows().get(1).get("process_task_id"))));
        assertEquals(2, result.getSections().get(0).getRows().size());
        assertEquals("报工统计", result.getReportName());
        assertTrue(result.getSections().get(0).getColumns().stream().anyMatch(c -> "target_qty".equals(c.getFieldCode())));
        assertFalse(result.getColumns().stream().anyMatch(c -> c.getTitle().contains("工时") || Boolean.TRUE.equals(c.getSummary())));
        assertFalse(result.getSummaryCards().stream().anyMatch(c -> "小时".equals(c.getUnit())));
        assertEquals(1L, result.getSummaryCards().stream().filter(c -> "涉及项目".equals(c.getTitle())).findFirst().get().getValue());
    }

    @Test
    void queryAndExportUseSameQuantityFilterAndSort() {
        ProjectReportQueryServiceImpl service = service("capacity_stats", Arrays.asList(row(1, "10", "2", "20"), row(2, "10", "8", "80")));
        ProjectReportExportReqVO request = new ProjectReportExportReqVO().setReportCode("capacity_stats")
                .setGroupBy(Collections.singletonList("project_name"))
                .setFilters(Collections.singletonList(new ProjectReportQueryReqVO.FilterReqVO().setFieldCode("task_progress_percent").setOperator("ge").setValue("50")))
                .setSorts(Collections.singletonList(new ProjectReportQueryReqVO.SortReqVO().setFieldCode("task_reported_qty").setOrder("desc")));
        ProjectReportQueryRespVO result = service.queryReport(request.toQueryRequest());
        assertEquals(1, result.getRows().size());
        assertEquals("2", result.getRows().get(0).get("process_task_id"));
        assertEquals("8", result.getRows().get(0).get("task_reported_qty"));
    }

    @Test
    void missingQuantityRemainsMissingWithVisibleError() {
        ProjectReportExportRowRespVO row = row(1, "10", null, null);
        row.getAttributes().put("quantity_error", "报工统计：历史数量缺失");
        ProjectReportQueryRespVO result = service("work_hours", Collections.singletonList(row))
                .queryReport(new ProjectReportQueryReqVO().setReportCode("work_hours"));
        assertNull(result.getSections().get(0).getRows().get(0).get("task_reported_qty"));
        assertEquals("报工统计：历史数量缺失", result.getSections().get(0).getRows().get(0).get("quantity_error"));
    }

    private ProjectReportQueryServiceImpl service(String code, List<ProjectReportExportRowRespVO> rows) {
        ProjectListViewDefMapper view = mock(ProjectListViewDefMapper.class);
        ProjectListColumnDefMapper columns = mock(ProjectListColumnDefMapper.class);
        ProjectReportExportService export = mock(ProjectReportExportService.class);
        ProjectListViewDefDO definition = new ProjectListViewDefDO();
        definition.setId(1L); definition.setViewCode(code); definition.setViewName("旧报表"); definition.setScene("report");
        when(view.selectByViewCode(code)).thenReturn(definition);
        ProjectListColumnDefDO name = new ProjectListColumnDefDO(); name.setFieldCode("project_name"); name.setVisible(true); name.setTitle("项目");
        ProjectListColumnDefDO amount = new ProjectListColumnDefDO(); amount.setFieldCode("metric_value"); amount.setVisible(true); amount.setTitle("工时"); amount.setSummary(true);
        when(columns.selectListByViewId(1L)).thenReturn(Arrays.asList(name, amount));
        if ("capacity_stats".equals(code)) rows.forEach(r -> r.setDimension("工序"));
        when(export.exportReport(any())).thenReturn(new ProjectReportExportResult("test.xls", "数据", rows));
        ProjectReportQueryServiceImpl service = new ProjectReportQueryServiceImpl();
        ReflectionTestUtils.setField(service, "projectListViewDefMapper", view);
        ReflectionTestUtils.setField(service, "projectListColumnDefMapper", columns);
        ReflectionTestUtils.setField(service, "projectReportExportService", export);
        ReflectionTestUtils.setField(service, "projectReportPresentationRegistry", new ProjectReportPresentationRegistry());
        return service;
    }

    private ProjectReportExportRowRespVO row(int id, String target, String reported, String progress) {
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("project_id", "10"); attrs.put("process_task_id", String.valueOf(id));
        attrs.put("process_name", "工序" + id); attrs.put("target_qty", target);
        attrs.put("group_reported_qty", reported); attrs.put("task_reported_qty", reported);
        attrs.put("task_progress_percent", progress); attrs.put("report_count", 1L);
        return new ProjectReportExportRowRespVO().setProjectName("项目甲").setProjectCode("XM-1")
                .setDimension("项目").setMetricValue(reported).setAttributes(attrs);
    }
}
