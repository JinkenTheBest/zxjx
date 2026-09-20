package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectAiBusinessSummaryServiceTest {

    @Test
    void analyze_readsPermissionScopedProjectAndNormalReportQueriesOnly() {
        ProjectBaseMapper projectBaseMapper = mock(ProjectBaseMapper.class);
        ProjectWorkReportMapper workReportMapper = mock(ProjectWorkReportMapper.class);
        ProjectBaseDO project = ProjectBaseDO.builder().id(7L).status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .build();
        when(projectBaseMapper.selectListForDashboardSummary()).thenReturn(Collections.singletonList(project));
        when(workReportMapper.selectListForDashboardWorkHours(
                eq(ProjectWorkReportStatusEnum.NORMAL.getStatus()))).thenReturn(Collections.singletonList(
                ProjectWorkReportDO.builder().projectId(7L).build()));

        ProjectAiBusinessSummaryAnalyzer analyzer = new ProjectAiBusinessSummaryAnalyzer();
        ProjectAiBusinessSummaryService service = new ProjectAiBusinessSummaryService(
                projectBaseMapper, workReportMapper, analyzer);
        ProjectAiBusinessSummaryAnalyzer.SummaryResult result = service.analyze(LocalDate.of(2026, 8, 24));

        assertEquals(1L, result.getFacts().getVisibleProjectCount());
        verify(projectBaseMapper).selectListForDashboardSummary();
        verify(workReportMapper).selectListForDashboardWorkHours(ProjectWorkReportStatusEnum.NORMAL.getStatus());
        verifyNoMoreInteractions(projectBaseMapper, workReportMapper);
    }

}
