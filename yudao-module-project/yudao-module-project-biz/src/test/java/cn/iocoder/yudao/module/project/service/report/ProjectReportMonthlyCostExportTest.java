package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.config.*;
import cn.iocoder.yudao.module.project.dal.mysql.config.*;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import org.springframework.mock.web.MockHttpServletResponse;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.HashMap;
import cn.iocoder.yudao.module.project.service.dashboard.ProjectDashboardService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectReportMonthlyCostExportTest {
    @Test void exportsNaturalMonthCostsSeparatelyFromExistingCutoffMetrics() {
        LocalDate date=LocalDate.of(2026,10,12);
        ProjectDashboardService dashboard=mock(ProjectDashboardService.class);
        ProjectDashboardMonthlyCutoffRespVO result=new ProjectDashboardMonthlyCutoffRespVO().setAsOfDate(date)
            .setPeriodStart(LocalDate.of(2026,9,26)).setPeriodEnd(date).setReconstructionMode("current_state_approximation")
            .setOrderProjectCount(1L).setOrderAmount(BigDecimal.ONE)
            .setCostPeriodStart(date.withDayOfMonth(1)).setCostPeriodEnd(date.withDayOfMonth(31))
            .setMonthlyProjectCostAmount(new BigDecimal("24.00"))
            .setMonthlyProjectCosts(Collections.singletonList(new ProjectDashboardMonthlyCutoffRespVO.MonthlyProjectCost().setProjectName("项目一").setCustomerName("客户甲").setAmount(new BigDecimal("24.00"))))
            .setMonthlyCustomerCosts(Collections.singletonList(new ProjectDashboardMonthlyCutoffRespVO.MonthlyCustomerCost().setCustomerName("客户甲").setAmount(new BigDecimal("24.00"))));
        when(dashboard.getMonthlyCutoff(date)).thenReturn(result);
        ProjectReportExportServiceImpl service=new ProjectReportExportServiceImpl();
        ReflectionTestUtils.setField(service,"projectDashboardService",dashboard);
        ProjectReportExportResult exported=service.exportReport(new ProjectReportExportReqVO().setReportCode("monthly_cutoff").setAsOfDate(date));
        assertEquals(4, exported.getRows().size());
        assertTrue(exported.getRows().stream().noneMatch(row -> row.getMetricName().contains("回款")));
        assertEquals(1, exported.getRows().stream().filter(row -> "自然月成本".equals(row.getDimension()) && "24.00".equals(row.getMetricValue())).count());
        assertEquals("24.00", exported.getRows().stream().filter(row -> "自然月成本".equals(row.getDimension())).findFirst().get().getAttributes().get("amount"));
        assertEquals(1, exported.getRows().stream().filter(row -> "项目成本".equals(row.getDimension()) && "项目一".equals(row.getProjectName())).count());
        assertEquals(1, exported.getRows().stream().filter(row -> "客户成本".equals(row.getDimension()) && "客户甲".equals(row.getAttributes().get("customer_name"))).count());
    }
    @Test void queryAndExcelKeepMonthlyProjectRowsSeparateWhenGrouped() throws Exception {
        ProjectListViewDefMapper views=mock(ProjectListViewDefMapper.class);
        ProjectListColumnDefMapper columns=mock(ProjectListColumnDefMapper.class);
        ProjectReportExportService export=mock(ProjectReportExportService.class);
        ProjectListViewDefDO definition=new ProjectListViewDefDO();
        definition.setId(1L); definition.setViewCode("monthly_cutoff"); definition.setViewName("月度经营"); definition.setScene("report");
        when(views.selectByViewCode("monthly_cutoff")).thenReturn(definition);
        ProjectListColumnDefDO col=new ProjectListColumnDefDO(); col.setFieldCode("project_name"); col.setVisible(true); col.setTitle("项目");
        when(columns.selectListByViewId(1L)).thenReturn(Collections.singletonList(col));
        ProjectReportExportRowRespVO first=projectRow("项目一","10.00"), second=projectRow("项目二","14.00");
        when(export.exportReport(any())).thenReturn(new ProjectReportExportResult("test.xls","数据",Arrays.asList(first,second)));
        ProjectReportQueryServiceImpl service=new ProjectReportQueryServiceImpl();
        ReflectionTestUtils.setField(service,"projectListViewDefMapper",views); ReflectionTestUtils.setField(service,"projectListColumnDefMapper",columns);
        ReflectionTestUtils.setField(service,"projectReportExportService",export);
        ReflectionTestUtils.setField(service,"projectReportPresentationRegistry",new ProjectReportPresentationRegistry());
        ProjectReportQueryRespVO response=service.queryReport(new ProjectReportQueryReqVO().setReportCode("monthly_cutoff").setGroupBy(Collections.singletonList("project_name")));
        assertEquals(2, response.getRows().size());
        assertTrue(response.getSummaryCards().isEmpty(), "筛选后的明细没有合计行时不能显示虚假的零值");
        assertEquals(2, response.getSections().get(0).getRows().size());
        MockHttpServletResponse http=new MockHttpServletResponse();
        new ProjectReportExcelWriter().write(http,response,new ProjectReportExportReqVO().setReportCode("monthly_cutoff"));
        try (org.apache.poi.ss.usermodel.Workbook workbook=WorkbookFactory.create(new ByteArrayInputStream(http.getContentAsByteArray()))) {
            assertEquals(2, workbook.getSheetAt(0).getLastRowNum());
        }
    }
    private ProjectReportExportRowRespVO projectRow(String name,String amount) {
        java.util.Map<String,Object> attributes=new HashMap<>(); attributes.put("amount",new BigDecimal(amount)); attributes.put("customer_name","客户甲");
        return new ProjectReportExportRowRespVO().setDimension("项目成本").setProjectName(name).setMetricValue(amount).setAttributes(attributes);
    }
}
