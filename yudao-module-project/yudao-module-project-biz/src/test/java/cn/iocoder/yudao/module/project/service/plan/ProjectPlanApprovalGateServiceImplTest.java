package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectPlanApprovalGateServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectPlanApprovalGateServiceImpl projectPlanApprovalGateService;

    @Mock
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;

    @Test
    void testValidateApprovedPlan_nullAssociationAllowedWithoutQuery() {
        assertDoesNotThrow(() -> projectPlanApprovalGateService.validateApprovedPlan(10L, null));

        verifyNoInteractions(projectPlanApprovalMapper);
    }

    @Test
    void testValidateApprovedPlan_approvedSameProjectAllowed() {
        when(projectPlanApprovalMapper.selectById(eq(20L))).thenAnswer(invocation -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return plan(10L, ProjectApprovalStatusEnum.APPROVED.getStatus());
        });

        assertDoesNotThrow(() -> projectPlanApprovalGateService.validateApprovedPlan(10L, 20L));
        assertNull(DataPermissionContextHolder.get());
    }

    @Test
    void testValidateApprovedPlan_missingPlanFails() {
        assertThrows(ServiceException.class,
                () -> projectPlanApprovalGateService.validateApprovedPlan(10L, 20L));
        assertNull(DataPermissionContextHolder.get());
    }

    @Test
    void testValidateApprovedPlan_crossProjectFails() {
        when(projectPlanApprovalMapper.selectById(eq(20L))).thenReturn(plan(11L,
                ProjectApprovalStatusEnum.APPROVED.getStatus()));

        assertThrows(ServiceException.class,
                () -> projectPlanApprovalGateService.validateApprovedPlan(10L, 20L));
    }

    @Test
    void testValidateApprovedPlan_nonApprovedStatusesFail() {
        List<ProjectApprovalStatusEnum> statuses = Arrays.asList(
                ProjectApprovalStatusEnum.DRAFT,
                ProjectApprovalStatusEnum.PROCESSING,
                ProjectApprovalStatusEnum.REJECTED,
                ProjectApprovalStatusEnum.WITHDRAWN,
                ProjectApprovalStatusEnum.VOIDED);
        for (ProjectApprovalStatusEnum status : statuses) {
            when(projectPlanApprovalMapper.selectById(eq(20L))).thenReturn(plan(10L, status.getStatus()));

            assertThrows(ServiceException.class,
                    () -> projectPlanApprovalGateService.validateApprovedPlan(10L, 20L), status.name());
        }
    }

    private ProjectPlanApprovalDO plan(Long projectId, String status) {
        return ProjectPlanApprovalDO.builder()
                .id(20L)
                .projectId(projectId)
                .status(status)
                .build();
    }

}
