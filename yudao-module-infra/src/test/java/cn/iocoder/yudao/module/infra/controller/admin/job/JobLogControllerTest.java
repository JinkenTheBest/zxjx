package cn.iocoder.yudao.module.infra.controller.admin.job;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.controller.admin.job.vo.log.JobLogPageReqVO;
import cn.iocoder.yudao.module.infra.service.job.JobLogService;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.servlet.ServletOutputStream;
import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

class JobLogControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private JobLogController controller;
    @Mock
    private JobLogService jobLogService;

    @Test
    void exportJobLogExcel_downloadsXlsxWorkbook() throws Exception {
        JobLogPageReqVO request = new JobLogPageReqVO();
        MockHttpServletResponse response = new MockHttpServletResponse() {
            @Override
            public ServletOutputStream getOutputStream() {
                assertEquals("attachment;filename=" + HttpUtils.encodeUtf8("任务日志.xlsx"),
                        getHeader("Content-Disposition"));
                assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", getContentType());
                return super.getOutputStream();
            }
        };
        when(jobLogService.getJobLogPage(request)).thenReturn(PageResult.empty());

        controller.exportJobLogExcel(request, response);

        assertEquals(PageParam.PAGE_SIZE_NONE, request.getPageSize());
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals("日志编号", workbook.getSheet("数据").getRow(0).getCell(0).getStringCellValue());
        }
    }

}
