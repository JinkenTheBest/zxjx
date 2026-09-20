package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectDashboardReworkAssemblerTest {

    private final ProjectDashboardReworkAssembler assembler = new ProjectDashboardReworkAssembler();

    @Test
    void testBuildReworkStats_ignoresVoidedFactsAndUsesQuantityRate() {
        ProjectDashboardReworkRespVO result = assembler.buildReworkStats(Arrays.asList(
                acceptance(101L, 1L, ProjectAcceptanceTypeEnum.INITIAL.getType(),
                        ProjectAcceptanceStatusEnum.QUALIFIED.getStatus(), "10", "10", "0"),
                acceptance(102L, 2L, ProjectAcceptanceTypeEnum.INITIAL.getType(),
                        ProjectAcceptanceStatusEnum.MIXED.getStatus(), "10", "7", "3"),
                acceptance(103L, 3L, ProjectAcceptanceTypeEnum.INITIAL.getType(),
                        ProjectAcceptanceStatusEnum.UNQUALIFIED.getStatus(), "10", "0", "10"),
                acceptance(104L, 3L, ProjectAcceptanceTypeEnum.REINSPECTION.getType(),
                        ProjectAcceptanceStatusEnum.MIXED.getStatus(), "10", "6", "4"),
                acceptance(105L, 4L, ProjectAcceptanceTypeEnum.INITIAL.getType(),
                        ProjectAcceptanceStatusEnum.VOIDED.getStatus(), "99", "0", "99"),
                acceptance(106L, 999L, ProjectAcceptanceTypeEnum.INITIAL.getType(),
                        ProjectAcceptanceStatusEnum.QUALIFIED.getStatus(), "100", "100", "0")
        ), Arrays.asList(
                rework(201L, 2L, 1, ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(), "5"),
                rework(202L, 3L, 1, ProjectReworkStatusEnum.RECHECK_UNQUALIFIED.getStatus(), "12"),
                rework(203L, 3L, 2, ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(), "3"),
                rework(204L, 4L, 1, ProjectReworkStatusEnum.VOIDED.getStatus(), "50"),
                rework(205L, 999L, 1, ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(), "100")
        ), Arrays.asList(project(1L, "PJ-1"), project(2L, "PJ-2"), project(3L, "PJ-3"), project(4L, "PJ-4")));

        assertEquals(3L, result.getAcceptedProjectCount());
        assertEquals(2L, result.getReworkedProjectCount());
        assertDecimal("0.6667", result.getReworkRate());
        assertEquals(3L, result.getInitialAcceptanceCount());
        assertDecimal("30", result.getInitialBatchQty());
        assertDecimal("17", result.getQualifiedQty());
        assertDecimal("13", result.getUnqualifiedQty());
        assertDecimal("0.4333", result.getUnqualifiedQtyRate());
        assertEquals(3L, result.getReworkRecordCount());
        assertEquals(2L, result.getActiveReworkRecordCount());
        assertEquals(1L, result.getCompletedReworkCount());
        assertEquals(2, result.getMaxRoundNo());
        assertDecimal("20", result.getReworkCostAmount());
        assertEquals(3, result.getStatusList().size());
        assertEquals(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(),
                result.getStatusList().get(0).getStatus());
        assertEquals(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(),
                result.getStatusList().get(1).getStatus());
        assertEquals(ProjectReworkStatusEnum.RECHECK_UNQUALIFIED.getStatus(),
                result.getStatusList().get(2).getStatus());
        assertEquals(2, result.getProjectReworkList().size());
        assertEquals(3L, result.getProjectReworkList().get(0).getProjectId());
        assertEquals(2L, result.getProjectReworkList().get(0).getReworkRecordCount());
        assertEquals(2, result.getProjectReworkList().get(0).getMaxRoundNo());
    }

    private static ProjectAcceptanceRecordDO acceptance(Long id, Long projectId, String acceptanceType,
            String status, String batchQty, String qualifiedQty, String unqualifiedQty) {
        return ProjectAcceptanceRecordDO.builder()
                .id(id)
                .projectId(projectId)
                .acceptanceType(acceptanceType)
                .status(status)
                .batchQty(new BigDecimal(batchQty))
                .qualifiedQty(new BigDecimal(qualifiedQty))
                .unqualifiedQty(new BigDecimal(unqualifiedQty))
                .build();
    }

    private static ProjectReworkRecordDO rework(Long id, Long projectId, Integer roundNo,
            String status, String costAmount) {
        return ProjectReworkRecordDO.builder()
                .id(id)
                .projectId(projectId)
                .roundNo(roundNo)
                .status(status)
                .costAmount(new BigDecimal(costAmount))
                .build();
    }

    private static ProjectBaseDO project(Long id, String code) {
        return ProjectBaseDO.builder().id(id).projectCode(code).projectName(code + " name").build();
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
