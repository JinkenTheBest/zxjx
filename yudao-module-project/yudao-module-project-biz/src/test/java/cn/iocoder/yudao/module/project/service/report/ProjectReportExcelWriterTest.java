package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectReportExcelWriterTest {

    @Test
    void exportsGrossMarginAsAPercentageAndZeroAmountAsADash() throws Exception {
        ProjectReportQueryRespVO report = new ProjectReportQueryRespVO()
                .setReportCode("profit-rank").setReportName("项目利润分析")
                .setColumns(Collections.singletonList(new ProjectReportQueryRespVO.ColumnRespVO()
                        .setFieldCode("profit_rate").setTitle("毛利率")))
                .setRows(Arrays.asList(Collections.singletonMap("profit_rate", new BigDecimal("0.4000")),
                        Collections.singletonMap("profit_rate", null)));
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ProjectReportExcelWriter().write(response, report, new ProjectReportExportReqVO());

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals("40.00%", workbook.getSheetAt(0).getRow(1).getCell(6).getStringCellValue());
            assertEquals("—", workbook.getSheetAt(0).getRow(2).getCell(6).getStringCellValue());
        }
    }

    @Test
    void keepsDownloadHeadersWhenWorkbookCommitsResponse() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse() {
            @Override
            public void addHeader(String name, String value) {
                if (!isCommitted()) {
                    super.addHeader(name, value);
                }
            }

            @Override
            public void setContentType(String contentType) {
                if (!isCommitted()) {
                    super.setContentType(contentType);
                }
            }
        };
        // Force the servlet response to commit while the Excel writer is streaming.
        response.setBufferSize(1);
        ProjectReportQueryRespVO report = new ProjectReportQueryRespVO()
                .setReportName("Report")
                .setColumns(Collections.emptyList())
                .setRows(Collections.emptyList());

        new ProjectReportExcelWriter().write(response, report, new ProjectReportExportReqVO());

        assertTrue(response.isCommitted());
        assertEquals("attachment;filename=Report.xlsx", response.getHeader("Content-Disposition"));
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;charset=UTF-8",
                response.getContentType());
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals("Report", workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
        }
    }
}
