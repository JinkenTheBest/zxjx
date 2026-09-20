package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PLAN_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PLAN_NOT_APPROVED;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectOutsourcingPlanGateServiceImplTest extends BaseMockitoUnitTest {

    private static final Long PLAN_APPROVAL_ID = 20L;
    private static final Long PROJECT_ID = 10L;
    private static final String OUTSOURCING_PLAN_TYPE = "outsourcing";

    @InjectMocks
    private ProjectOutsourcingPlanGateServiceImpl service;

    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;

    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @AfterEach
    void clearDataPermissionContext() {
        DataPermissionContextHolder.clear();
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_visibleProjectIgnoresPlanApplicantPermission() {
        ProjectPlanApprovalDO visiblePlan = plan(PLAN_APPROVAL_ID, PROJECT_ID, OUTSOURCING_PLAN_TYPE,
                ProjectApprovalStatusEnum.APPROVED);
        ProjectPlanApprovalDO lockedPlan = plan(PLAN_APPROVAL_ID, PROJECT_ID, OUTSOURCING_PLAN_TYPE,
                ProjectApprovalStatusEnum.APPROVED);
        when(projectBaseMapper.selectByIdForApplication(PROJECT_ID)).thenAnswer(invocation -> {
            assertNull(DataPermissionContextHolder.get());
            return ProjectBaseDO.builder().id(PROJECT_ID).build();
        });
        when(planApprovalMapper.selectById(PLAN_APPROVAL_ID)).thenAnswer(invocation -> {
            assertNotNull(DataPermissionContextHolder.get());
            assertFalse(DataPermissionContextHolder.get().enable());
            return visiblePlan;
        });
        when(planApprovalMapper.selectByIdForUpdate(PLAN_APPROVAL_ID)).thenAnswer(invocation -> {
            assertNotNull(DataPermissionContextHolder.get());
            assertFalse(DataPermissionContextHolder.get().enable());
            return lockedPlan;
        });

        ProjectPlanApprovalDO result = service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID);

        assertSame(lockedPlan, result);
        assertNull(DataPermissionContextHolder.get());
        InOrder queryOrder = inOrder(projectBaseMapper, planApprovalMapper);
        queryOrder.verify(projectBaseMapper).selectByIdForApplication(PROJECT_ID);
        queryOrder.verify(planApprovalMapper).selectById(PLAN_APPROVAL_ID);
        queryOrder.verify(planApprovalMapper).selectByIdForUpdate(PLAN_APPROVAL_ID);
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_missingProjectRejectsEvenVisiblePlan() {
        lenient().when(planApprovalMapper.selectById(PLAN_APPROVAL_ID)).thenReturn(plan(
                PLAN_APPROVAL_ID, PROJECT_ID, OUTSOURCING_PLAN_TYPE, ProjectApprovalStatusEnum.APPROVED));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verify(projectBaseMapper).selectByIdForApplication(PROJECT_ID);
        verifyNoInteractions(planApprovalMapper);
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_missingPreReadFailsBeforeLock() {
        stubVisibleProject();

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verify(planApprovalMapper).selectById(PLAN_APPROVAL_ID);
        verify(planApprovalMapper, never()).selectByIdForUpdate(PLAN_APPROVAL_ID);
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_preReadWithDifferentIdFailsBeforeLock() {
        stubVisibleProject();
        when(planApprovalMapper.selectById(PLAN_APPROVAL_ID)).thenReturn(plan(
                PLAN_APPROVAL_ID + 1, PROJECT_ID, OUTSOURCING_PLAN_TYPE, ProjectApprovalStatusEnum.APPROVED));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verify(planApprovalMapper, never()).selectByIdForUpdate(PLAN_APPROVAL_ID);
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_preReadFromDifferentProjectFailsBeforeLock() {
        stubVisibleProject();
        when(planApprovalMapper.selectById(PLAN_APPROVAL_ID)).thenReturn(plan(
                PLAN_APPROVAL_ID, PROJECT_ID + 1, OUTSOURCING_PLAN_TYPE, ProjectApprovalStatusEnum.APPROVED));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verify(planApprovalMapper, never()).selectByIdForUpdate(PLAN_APPROVAL_ID);
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_preReadWithNonOutsourcingTypeFailsBeforeLock() {
        stubVisibleProject();
        when(planApprovalMapper.selectById(PLAN_APPROVAL_ID)).thenReturn(plan(
                PLAN_APPROVAL_ID, PROJECT_ID, "procurement", ProjectApprovalStatusEnum.APPROVED));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verify(planApprovalMapper, never()).selectByIdForUpdate(PLAN_APPROVAL_ID);
    }

    @ParameterizedTest
    @EnumSource(value = ProjectApprovalStatusEnum.class, names = "APPROVED", mode = EnumSource.Mode.EXCLUDE)
    void testValidateApprovedOutsourcingPlanForUpdate_preReadWithNonApprovedStatusFailsBeforeLock(
            ProjectApprovalStatusEnum status) {
        stubVisibleProject();
        when(planApprovalMapper.selectById(PLAN_APPROVAL_ID)).thenReturn(plan(
                PLAN_APPROVAL_ID, PROJECT_ID, OUTSOURCING_PLAN_TYPE, status));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_NOT_APPROVED);

        verify(planApprovalMapper, never()).selectByIdForUpdate(PLAN_APPROVAL_ID);
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_deletedOrMissingLockedPlanFails() {
        stubVisiblePlan();

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verifyReadThenLock();
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_lockedPlanWithDifferentIdFails() {
        stubVisibleThenLocked(plan(PLAN_APPROVAL_ID + 1, PROJECT_ID, OUTSOURCING_PLAN_TYPE,
                ProjectApprovalStatusEnum.APPROVED));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verifyReadThenLock();
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_crossProjectFails() {
        stubVisibleThenLocked(plan(PLAN_APPROVAL_ID, PROJECT_ID + 1, OUTSOURCING_PLAN_TYPE,
                ProjectApprovalStatusEnum.APPROVED));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verifyReadThenLock();
    }

    @Test
    void testValidateApprovedOutsourcingPlanForUpdate_nonOutsourcingTypeFails() {
        stubVisibleThenLocked(plan(PLAN_APPROVAL_ID, PROJECT_ID, "procurement",
                ProjectApprovalStatusEnum.APPROVED));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_INVALID);

        verifyReadThenLock();
    }

    @ParameterizedTest
    @EnumSource(value = ProjectApprovalStatusEnum.class, names = "APPROVED", mode = EnumSource.Mode.EXCLUDE)
    void testValidateApprovedOutsourcingPlanForUpdate_nonApprovedStatusFails(
            ProjectApprovalStatusEnum status) {
        stubVisibleThenLocked(plan(PLAN_APPROVAL_ID, PROJECT_ID, OUTSOURCING_PLAN_TYPE, status));

        assertServiceException(() -> service.validateApprovedOutsourcingPlanForUpdate(
                PLAN_APPROVAL_ID, PROJECT_ID), OUTSOURCING_PLAN_NOT_APPROVED);

        verifyReadThenLock();
    }

    private void stubVisiblePlan() {
        stubVisibleProject();
        when(planApprovalMapper.selectById(PLAN_APPROVAL_ID)).thenReturn(plan(
                PLAN_APPROVAL_ID, PROJECT_ID, OUTSOURCING_PLAN_TYPE, ProjectApprovalStatusEnum.APPROVED));
    }

    private void stubVisibleProject() {
        when(projectBaseMapper.selectByIdForApplication(PROJECT_ID)).thenReturn(ProjectBaseDO.builder().id(PROJECT_ID).build());
    }

    private void stubVisibleThenLocked(ProjectPlanApprovalDO lockedPlan) {
        stubVisiblePlan();
        when(planApprovalMapper.selectByIdForUpdate(PLAN_APPROVAL_ID)).thenReturn(lockedPlan);
    }

    private void verifyReadThenLock() {
        InOrder queryOrder = inOrder(projectBaseMapper, planApprovalMapper);
        queryOrder.verify(projectBaseMapper).selectByIdForApplication(PROJECT_ID);
        queryOrder.verify(planApprovalMapper).selectById(PLAN_APPROVAL_ID);
        queryOrder.verify(planApprovalMapper).selectByIdForUpdate(PLAN_APPROVAL_ID);
    }

    private ProjectPlanApprovalDO plan(Long id, Long projectId, String planType,
                                       ProjectApprovalStatusEnum status) {
        return ProjectPlanApprovalDO.builder()
                .id(id)
                .projectId(projectId)
                .planType(planType)
                .status(status.getStatus())
                .build();
    }

}
