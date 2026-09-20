package cn.iocoder.yudao.module.project.controller.admin.report;

import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;
import cn.iocoder.yudao.module.project.service.report.ProjectReportDefService;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExportResult;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExportService;
import cn.iocoder.yudao.module.project.service.report.ProjectReportQueryService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectReportControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReportController projectReportController;

    @Mock
    private ProjectReportExportService projectReportExportService;
    @Mock
    private ProjectReportDefService projectReportDefService;
    @Mock
    private ProjectReportQueryService projectReportQueryService;

    @Test
    void testExportReport_writesExcelResponse() throws Exception {
        ProjectReportExportReqVO reqVO = new ProjectReportExportReqVO().setReportCode("expense");
        java.util.List<ProjectReportExportRowRespVO> rows = Collections.singletonList(
                new ProjectReportExportRowRespVO().setReportName("费用统计").setMetricValue("100.00"));
        ProjectReportExportResult exportResult = new ProjectReportExportResult("费用统计.xls", "数据", rows);
        when(projectReportExportService.exportReport(eq(reqVO))).thenReturn(exportResult);
        MockHttpServletResponse response = new MockHttpServletResponse();

        try (MockedStatic<ExcelUtils> excelUtils = mockStatic(ExcelUtils.class)) {
            projectReportController.export(reqVO, response);

            verify(projectReportExportService).exportReport(eq(reqVO));
            excelUtils.verify(() -> ExcelUtils.write(eq(response), eq("费用统计.xls"), eq("数据"),
                    eq(ProjectReportExportRowRespVO.class), eq(rows)));
        }
    }

    @Test
    void testCreateReportDef() {
        ProjectReportDefSaveReqVO reqVO = saveReqVO();
        when(projectReportDefService.createReportDef(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectReportController.createReportDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectReportDefService).createReportDef(eq(reqVO));
    }

    @Test
    void testUpdateReportDef() {
        ProjectReportDefSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectReportController.updateReportDef(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectReportDefService).updateReportDef(eq(reqVO));
    }

    @Test
    void testGetReportDefPage() {
        ProjectReportDefPageReqVO reqVO = new ProjectReportDefPageReqVO().setObjectCode("project_base");
        ProjectReportDefRespVO reportDef = new ProjectReportDefRespVO()
                .setId(100L)
                .setObjectCode("project_base")
                .setReportCode("project_income_cost_report")
                .setReportName("Project Income Cost Report");
        when(projectReportDefService.getReportDefPage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(reportDef), 1L));

        CommonResult<PageResult<ProjectReportDefRespVO>> result = projectReportController.getReportDefPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("project_income_cost_report", result.getData().getList().get(0).getReportCode());
        verify(projectReportDefService).getReportDefPage(eq(reqVO));
    }

    @Test
    void testQueryReport() {
        ProjectReportQueryReqVO reqVO = new ProjectReportQueryReqVO().setReportCode("project-rank");
        ProjectReportQueryRespVO respVO = new ProjectReportQueryRespVO()
                .setReportCode("project-rank")
                .setReportName("Project Rank")
                .setTotal(1L)
                .setRows(Collections.singletonList(Collections.singletonMap("project_code", "PJ-001")));
        when(projectReportQueryService.queryReport(eq(reqVO))).thenReturn(respVO);

        CommonResult<ProjectReportQueryRespVO> result = projectReportController.queryReport(reqVO);

        assertTrue(result.isSuccess());
        assertEquals("project-rank", result.getData().getReportCode());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("PJ-001", result.getData().getRows().get(0).get("project_code"));
        verify(projectReportQueryService).queryReport(eq(reqVO));
    }

    private ProjectReportDefSaveReqVO saveReqVO() {
        return new ProjectReportDefSaveReqVO()
                .setObjectCode("project_base")
                .setReportCode("project_income_cost_report")
                .setReportName("Project Income Cost Report")
                .setOwnerType(0)
                .setDefaultFlag(true)
                .setPageSize(50);
    }

}
