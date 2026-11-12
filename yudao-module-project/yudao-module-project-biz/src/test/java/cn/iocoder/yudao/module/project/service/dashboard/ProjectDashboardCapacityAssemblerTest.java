package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService.Summary;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectDashboardCapacityAssemblerTest {

    private final ProjectDashboardCapacityAssembler assembler = new ProjectDashboardCapacityAssembler();

    @Test
    void testBuildCapacity_groupsTaskAndNormalWorkReportFactsByProcess() {
        Map<Long, Summary> quantities = new HashMap<>();
        quantities.put(1L, new Summary(new BigDecimal("8"), new BigDecimal("2"), null));
        quantities.put(2L, new Summary(new BigDecimal("4"), new BigDecimal("6"), null));
        quantities.put(3L, new Summary(new BigDecimal("6"), new BigDecimal("4"), null));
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
        ), quantities, Collections.emptyMap());

        assertEquals(3L, result.getTaskCount());
        assertEquals(2L, result.getFinishedTaskCount());
        assertEquals(3L, result.getReportCount());
        org.junit.jupiter.api.Assertions.assertNull(result.getWorkHours());
        assertEquals(3, result.getProcessList().size());

        ProjectDashboardCapacityRespVO.ProcessCapacityRespVO painting = result.getProcessList().get(2);
        assertEquals("PAINT", painting.getProcessCode());
        assertEquals(1L, painting.getTaskCount());
        assertEquals(1L, painting.getFinishedTaskCount());
        assertEquals(1L, painting.getReportCount());
        assertDecimal("6", painting.getGroupReportedQty());
        assertDecimal("60", painting.getTaskProgressPercent());

        ProjectDashboardCapacityRespVO.ProcessCapacityRespVO welding = result.getProcessList().get(0);
        assertEquals("WELD", welding.getProcessCode());
        assertEquals(1L, welding.getTaskCount());
        assertEquals(1L, welding.getFinishedTaskCount());
        assertEquals(1L, welding.getReportCount());
        assertDecimal("8", welding.getGroupReportedQty());
        assertDecimal("80", welding.getTaskProgressPercent());
        assertDecimal("4", result.getProcessList().get(1).getTaskReportedQty());
        assertEquals(0L, result.getProcessList().get(1).getFinishedTaskCount());
    }

    private static ProjectProcessTaskDO task(Long id, String code, String name, String status) {
        return ProjectProcessTaskDO.builder().id(id).projectId(10L).targetQty(new BigDecimal("10"))
                .processCode(code).processName(name).status(status).build();
    }

    private static ProjectWorkReportDO report(Long taskId, String quantity, String status) {
        return ProjectWorkReportDO.builder().projectId(10L).processTaskId(taskId)
                .completedQty(new BigDecimal(quantity)).status(status).build();
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
