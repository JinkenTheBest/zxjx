package cn.iocoder.yudao.module.project.controller.admin.progress;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.progress.vo.ProjectProgressRecordRespVO;
import cn.iocoder.yudao.module.project.controller.admin.progress.vo.ProjectProgressRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.progress.ProjectProgressRecordDO;
import cn.iocoder.yudao.module.project.service.progress.ProjectProgressRecordService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProgressRecordControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProgressRecordController projectProgressRecordController;

    @Mock
    private ProjectProgressRecordService projectProgressRecordService;

    @Test
    void testCreateProgressRecord() {
        ProjectProgressRecordSaveReqVO createReqVO = saveReqVO();
        when(projectProgressRecordService.createProgressRecord(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectProgressRecordController.createProgressRecord(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testGetProgressTimeline() {
        ProjectProgressRecordDO record = progressRecordDO(100L);
        when(projectProgressRecordService.getProgressTimeline(eq(10L)))
                .thenReturn(Collections.singletonList(record));

        CommonResult<List<ProjectProgressRecordRespVO>> result =
                projectProgressRecordController.getProgressTimeline(10L);

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().size());
        assertEquals(100L, result.getData().get(0).getId());
        assertEquals(10L, result.getData().get(0).getProjectId());
        assertEquals(LocalDate.of(2026, 7, 1), result.getData().get(0).getReportDate());
        assertBigDecimal("35.5000", result.getData().get(0).getProgressPercent());
        assertEquals(Collections.singletonList("site-1.jpg"), result.getData().get(0).getAttachmentUrls());
        verify(projectProgressRecordService).getProgressTimeline(eq(10L));
    }

    private ProjectProgressRecordSaveReqVO saveReqVO() {
        ProjectProgressRecordSaveReqVO reqVO = new ProjectProgressRecordSaveReqVO();
        reqVO.setProjectId(10L);
        reqVO.setReportDate(LocalDate.of(2026, 7, 1));
        reqVO.setProgressPercent(new BigDecimal("35.5000"));
        reqVO.setProjectStatus("in_progress");
        reqVO.setContent("Progress update");
        reqVO.setAttachmentUrls(Collections.singletonList("site-1.jpg"));
        return reqVO;
    }

    private ProjectProgressRecordDO progressRecordDO(Long id) {
        return ProjectProgressRecordDO.builder()
                .id(id)
                .projectId(10L)
                .reportDate(LocalDate.of(2026, 7, 1))
                .progressPercent(new BigDecimal("35.5000"))
                .projectStatus("in_progress")
                .content("Progress update")
                .attachmentUrls(Collections.singletonList("site-1.jpg"))
                .build();
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
