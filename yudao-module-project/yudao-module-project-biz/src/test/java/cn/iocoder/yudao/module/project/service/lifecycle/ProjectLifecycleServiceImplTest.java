package cn.iocoder.yudao.module.project.service.lifecycle;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_TRANSITION_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectLifecycleServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectLifecycleServiceImpl projectLifecycleService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Spy
    private ProjectLifecycleTransitionPolicy projectLifecycleTransitionPolicy;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testTransition_success_updatesStatusAndWritesLog() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .projectCode("PJ-001")
                .projectName("测试项目")
                .status(ProjectMainStatusEnum.DRAFT.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.OPENED.getStatus())
                .actionType("open")
                .actionName("开单")
                .operatorUserId(10L)
                .operatorDeptId(20L)
                .build();

        projectLifecycleService.transition(reqDTO);

        verify(projectBaseMapper).selectByIdForUpdate(eq(100L));
        verify(projectBaseMapper, never()).selectById(eq(100L));
        verify(projectLifecycleTransitionPolicy).validate(eq(project), eq(reqDTO));
        ArgumentCaptor<ProjectBaseDO> updateCaptor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(updateCaptor.capture());
        assertEquals(100L, updateCaptor.getValue().getId());
        assertEquals(ProjectMainStatusEnum.OPENED.getStatus(), updateCaptor.getValue().getStatus());

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals(100L, log.getProjectId());
        assertEquals("open", log.getActionType());
        assertEquals("开单", log.getActionName());
        assertEquals(ProjectMainStatusEnum.DRAFT.getStatus(), log.getBeforeSnapshot().get("status"));
        assertEquals(ProjectMainStatusEnum.OPENED.getStatus(), log.getAfterSnapshot().get("status"));
    }

    @Test
    void testTransition_projectNotExists() {
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.OPENED.getStatus())
                .actionType("open")
                .actionName("开单")
                .build();

        assertServiceException(() -> projectLifecycleService.transition(reqDTO), PROJECT_NOT_EXISTS);
        verify(projectBaseMapper).selectByIdForUpdate(eq(100L));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testTransition_rejectsDispatchBeforeTechnicalConfirmed() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .status(ProjectMainStatusEnum.OPENED.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.DISPATCHED.getStatus())
                .actionType("dispatch")
                .actionName("派工")
                .build();

        assertServiceException(() -> projectLifecycleService.transition(reqDTO), PROJECT_STATUS_TRANSITION_INVALID);
        verify(projectLifecycleTransitionPolicy).validate(eq(project), eq(reqDTO));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testTransition_rejectsInboundBeforeAcceptanceQualified() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .status(ProjectMainStatusEnum.PRODUCING.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.PENDING_INBOUND.getStatus())
                .actionType("inbound")
                .actionName("入库")
                .build();

        assertServiceException(() -> projectLifecycleService.transition(reqDTO), PROJECT_STATUS_TRANSITION_INVALID);
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testTransition_voidWithoutReasonRejected() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .status(ProjectMainStatusEnum.OPENED.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.VOIDED.getStatus())
                .actionType("void")
                .actionName("作废")
                .reason(" ")
                .build();

        assertServiceException(() -> projectLifecycleService.transition(reqDTO), PROJECT_STATUS_PRECONDITION_FAILED);
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testTransitionForProcessFlow_success_usesProcessFlowPersistence() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .projectCode("PJ-001")
                .projectName("测试项目")
                .status(ProjectMainStatusEnum.DISPATCHED.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForProcessFlowForUpdate(eq(100L))).thenReturn(project);
        when(projectBaseMapper.updateStatusForProcessFlow(eq(100L),
                eq(ProjectMainStatusEnum.PRODUCING.getStatus()))).thenReturn(1);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.PRODUCING.getStatus())
                .actionType("start_production")
                .actionName("开始生产")
                .operatorUserId(10L)
                .build();

        projectLifecycleService.transitionForProcessFlow(reqDTO);

        verify(projectBaseMapper).selectByIdForProcessFlowForUpdate(eq(100L));
        verify(projectBaseMapper, never()).selectByIdForUpdate(eq(100L));
        verify(projectLifecycleTransitionPolicy).validate(eq(project), eq(reqDTO));
        verify(projectBaseMapper).updateStatusForProcessFlow(eq(100L),
                eq(ProjectMainStatusEnum.PRODUCING.getStatus()));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testTransition_zeroAffectedRowsFailsWithoutSuccessLog() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .status(ProjectMainStatusEnum.DRAFT.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(0);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.OPENED.getStatus())
                .actionType("open")
                .actionName("开单")
                .operatorUserId(10L)
                .build();

        assertServiceException(() -> projectLifecycleService.transition(reqDTO),
                PROJECT_STATUS_TRANSITION_INVALID);

        verify(projectBaseMapper).updateById(any(ProjectBaseDO.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testTransition_moreThanOneAffectedRowFailsWithoutSuccessLog() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .status(ProjectMainStatusEnum.DRAFT.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(2);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.OPENED.getStatus())
                .actionType("open")
                .actionName("开单")
                .operatorUserId(10L)
                .build();

        assertServiceException(() -> projectLifecycleService.transition(reqDTO),
                PROJECT_STATUS_TRANSITION_INVALID);

        verify(projectBaseMapper).updateById(any(ProjectBaseDO.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

}
