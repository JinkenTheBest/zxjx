package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectDashboardCapacityAssemblerTest {

    private final ProjectDashboardCapacityAssembler assembler = new ProjectDashboardCapacityAssembler();

    @Test
    void testBuildCapacity_groupsTaskAndNormalWorkReportFactsByProcess() {
        ProjectDashboardCapacityRespVO result = assembler.buildCapacity(Arrays.asList(
                task(1L, "WELD", "Welding", ProjectProcessStatusEnum.FINISHED.getStatus()),
                task(2L, "WELD", "Welding", ProjectProcessStatusEnum.IN_PROGRESS.getStatus()),
                task(3L, "PAINT", "Painting", ProjectProcessStatusEnum.FINISHED.getStatus())
        ), Arrays.asList(
                report(1L, "8", ProjectWorkReportStatusEnum.NORMAL.getStatus()),
                report(2L, "4", ProjectWorkReportStatusEnum.NORMAL.getStatus()),
                report(3L, "6", ProjectWorkReportStatusEnum.NORMAL.getStatus()),
                report(3L, "100", ProjectWorkReportStatusEnum.REVOKED.getStatus()),
                report(999L, "7", ProjectWorkReportStatusEnum.NORMAL.getStatus())
        ));

        assertEquals(3L, result.getTaskCount());
        assertEquals(2L, result.getFinishedTaskCount());
        assertEquals(3L, result.getReportCount());
        assertDecimal("18", result.getWorkHours());
        assertEquals(2, result.getProcessList().size());

        ProjectDashboardCapacityRespVO.ProcessCapacityRespVO painting = result.getProcessList().get(0);
        assertEquals("PAINT", painting.getProcessCode());
        assertEquals(1L, painting.getTaskCount());
        assertEquals(1L, painting.getFinishedTaskCount());
        assertEquals(1L, painting.getReportCount());
        assertDecimal("6", painting.getWorkHours());

        ProjectDashboardCapacityRespVO.ProcessCapacityRespVO welding = result.getProcessList().get(1);
        assertEquals("WELD", welding.getProcessCode());
        assertEquals(2L, welding.getTaskCount());
        assertEquals(1L, welding.getFinishedTaskCount());
        assertEquals(2L, welding.getReportCount());
        assertDecimal("12", welding.getWorkHours());
    }

    private static ProjectProcessTaskDO task(Long id, String code, String name, String status) {
        return ProjectProcessTaskDO.builder().id(id).processCode(code).processName(name).status(status).build();
    }

    private static ProjectWorkReportDO report(Long taskId, String hours, String status) {
        return ProjectWorkReportDO.builder().processTaskId(taskId).workHours(new BigDecimal(hours)).status(status).build();
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
