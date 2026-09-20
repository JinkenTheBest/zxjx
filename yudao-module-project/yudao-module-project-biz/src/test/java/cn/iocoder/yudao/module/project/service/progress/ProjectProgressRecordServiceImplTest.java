package cn.iocoder.yudao.module.project.service.progress;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.progress.vo.ProjectProgressRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.progress.ProjectProgressRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.progress.ProjectProgressRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROGRESS_RECORD_PERCENT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProgressRecordServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProgressRecordServiceImpl projectProgressRecordService;

    @Mock
    private ProjectProgressRecordMapper projectProgressRecordMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @Test
    void testCreateProgressRecord_successUpdatesProjectProgressAndStatus() {
        ProjectProgressRecordSaveReqVO createReqVO = createReqVO();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectBaseDO.builder().id(10L).build());
        doAnswer(invocation -> {
            ProjectProgressRecordDO record = invocation.getArgument(0);
            record.setId(100L);
            return 1;
        }).when(projectProgressRecordMapper).insert(any(ProjectProgressRecordDO.class));

        Long recordId = projectProgressRecordService.createProgressRecord(createReqVO);

        assertEquals(100L, recordId);
        ArgumentCaptor<ProjectProgressRecordDO> recordCaptor = ArgumentCaptor.forClass(ProjectProgressRecordDO.class);
        verify(projectProgressRecordMapper).insert(recordCaptor.capture());
        assertEquals(10L, recordCaptor.getValue().getProjectId());
        assertEquals(LocalDate.of(2026, 7, 1), recordCaptor.getValue().getReportDate());
        assertBigDecimal("35.5000", recordCaptor.getValue().getProgressPercent());
        assertEquals("in_progress", recordCaptor.getValue().getProjectStatus());
        assertEquals(Collections.singletonList("现场照片-1.jpg"), recordCaptor.getValue().getAttachmentUrls());

        ArgumentCaptor<ProjectBaseDO> projectCaptor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(projectCaptor.capture());
        assertEquals(10L, projectCaptor.getValue().getId());
        assertBigDecimal("35.5000", projectCaptor.getValue().getProgressPercent());
        assertEquals("in_progress", projectCaptor.getValue().getStatus());
    }

    @Test
    void testCreateProgressRecord_projectNotExists() {
        ProjectProgressRecordSaveReqVO createReqVO = createReqVO();

        assertServiceException(() -> projectProgressRecordService.createProgressRecord(createReqVO),
                PROJECT_NOT_EXISTS);
    }

    @Test
    void testCreateProgressRecord_progressPercentInvalid() {
        ProjectProgressRecordSaveReqVO createReqVO = createReqVO();
        createReqVO.setProgressPercent(new BigDecimal("100.0001"));

        assertServiceException(() -> projectProgressRecordService.createProgressRecord(createReqVO),
                PROGRESS_RECORD_PERCENT_INVALID);
    }

    @Test
    void testGetProgressTimeline() {
        Long projectId = 10L;
        List<ProjectProgressRecordDO> timeline = Arrays.asList(
                ProjectProgressRecordDO.builder().id(100L).projectId(projectId)
                        .reportDate(LocalDate.of(2026, 7, 1)).build(),
                ProjectProgressRecordDO.builder().id(101L).projectId(projectId)
                        .reportDate(LocalDate.of(2026, 7, 2)).build());
        when(projectProgressRecordMapper.selectTimelineByProjectId(eq(projectId))).thenReturn(timeline);

        List<ProjectProgressRecordDO> result = projectProgressRecordService.getProgressTimeline(projectId);

        assertPojoEquals(timeline, result);
    }

    private ProjectProgressRecordSaveReqVO createReqVO() {
        ProjectProgressRecordSaveReqVO reqVO = new ProjectProgressRecordSaveReqVO();
        reqVO.setProjectId(10L);
        reqVO.setReportDate(LocalDate.of(2026, 7, 1));
        reqVO.setProgressPercent(new BigDecimal("35.5000"));
        reqVO.setProjectStatus("in_progress");
        reqVO.setContent("拆解完成，准备装配");
        reqVO.setProblemDesc("无");
        reqVO.setHandleMeasure("按计划推进");
        reqVO.setNextPlan("装配");
        reqVO.setAttachmentUrls(Collections.singletonList("现场照片-1.jpg"));
        return reqVO;
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
