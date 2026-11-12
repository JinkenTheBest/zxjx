package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardOverdueRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectDashboardProjectAssemblerTest {

    @Test
    void overdueListAndCountExcludeTerminalProjectsAndKeepWarranty() {
        LocalDate today = LocalDate.of(2026, 11, 12);
        LocalDate yesterday = today.minusDays(1);
        String opened = ProjectMainStatusEnum.OPENED.getStatus();
        List<ProjectBaseDO> projects = Arrays.asList(
                project(1L, opened, yesterday),
                project(2L, ProjectMainStatusEnum.WARRANTY.getStatus(), today.minusDays(6)),
                project(3L, ProjectMainStatusEnum.COMPLETED.getStatus(), yesterday),
                project(4L, ProjectMainStatusEnum.CANCELLED.getStatus(), yesterday),
                project(5L, ProjectMainStatusEnum.VOIDED.getStatus(), yesterday),
                project(6L, ProjectProcessStatusEnum.FINISHED.getStatus(), yesterday),
                project(7L, ProjectProcessStatusEnum.CANCELED.getStatus(), yesterday),
                project(8L, opened, today),
                project(9L, opened, today.plusDays(1)),
                project(10L, opened, null));

        ProjectDashboardProjectAssembler assembler = new ProjectDashboardProjectAssembler();
        ProjectDashboardOverdueRespVO result = assembler.buildOverdueProjects(projects, today);

        assertEquals(2L, result.getOverdueCount());
        assertEquals(2L, assembler.countOverdueProjects(projects, today));
        assertEquals(Arrays.asList(2L, 1L), result.getOverdueProjectList().stream()
                .map(ProjectDashboardOverdueRespVO.OverdueProjectRespVO::getProjectId)
                .collect(Collectors.toList()));
        assertEquals(Arrays.asList(6L, 1L), result.getOverdueProjectList().stream()
                .map(ProjectDashboardOverdueRespVO.OverdueProjectRespVO::getOverdueDays)
                .collect(Collectors.toList()));
    }

    private ProjectBaseDO project(Long id, String status, LocalDate planFinishDate) {
        return ProjectBaseDO.builder().id(id).status(status).planFinishDate(planFinishDate).build();
    }

}
