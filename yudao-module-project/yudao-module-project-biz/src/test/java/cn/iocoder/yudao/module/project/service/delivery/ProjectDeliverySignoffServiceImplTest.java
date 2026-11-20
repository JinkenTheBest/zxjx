package cn.iocoder.yudao.module.project.service.delivery;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.attachment.ProjectAttachmentRecordService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DELIVERY_SIGNOFF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DELIVERY_SIGNOFF_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DELIVERY_SIGNOFF_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectDeliverySignoffServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectDeliverySignoffServiceImpl projectDeliverySignoffService;

    @Mock
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    @Mock
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectLifecycleService projectLifecycleService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @Mock
    private ProjectAttachmentRecordService projectAttachmentRecordService;

    @BeforeEach
    void setUpTenantContext() {
        TenantContextHolder.setTenantId(164L);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void testCreateSignoff_createsPendingWithoutEarlyLinkage() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(100L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));
        Long id = projectDeliverySignoffService.createSignoff(30L, reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectDeliverySignoffDO> signoffCaptor =
                ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectDeliverySignoffMapper).insert(signoffCaptor.capture());
        verify(projectCustomIndexService).refreshIndex(eq("project_delivery_signoff"), eq(100L),
                eq(reqVO.getCustomData()));
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectDeliverySignoffDO signoff = signoffCaptor.getValue();
        assertEquals(ProjectDeliverySignoffStatusEnum.PENDING.getStatus(), signoff.getStatus());
        assertEquals("QS-001", signoff.getSignoffNo());
        assertEquals(10L, signoff.getProjectId());
        assertEquals(20L, signoff.getOutboundId());
        assertEquals(LocalDate.of(2026, 7, 9), signoff.getWarrantyStartDate());
        assertEquals(LocalDate.of(2027, 7, 8), signoff.getWarrantyEndDate());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_delivery_signoff", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals(10L, log.getProjectId());
        assertEquals("delivery_signoff", log.getActionType());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(reqVO.getRemark(), log.getRemark());
        assertEquals(Boolean.FALSE, log.getBeforeSnapshot().get("signoffExists"));
        assertEquals(20L, log.getBeforeSnapshot().get("outboundId"));
        assertEquals(ProjectOutboundStatusEnum.CONFIRMED.getStatus(),
                log.getBeforeSnapshot().get("outboundStatus"));
        assertEquals(ProjectDeliverySignoffStatusEnum.PENDING.getStatus(),
                log.getBeforeSnapshot().get("outboundSignoffStatus"));
        assertEquals("原出库备注", log.getBeforeSnapshot().get("outboundRemark"));
        assertEquals(ProjectMainStatusEnum.DELIVERED.getStatus(),
                log.getBeforeSnapshot().get("projectStatus"));
        assertEquals(Boolean.TRUE, log.getAfterSnapshot().get("signoffExists"));
        assertEquals(100L, log.getAfterSnapshot().get("signoffId"));
        assertEquals("QS-001", log.getAfterSnapshot().get("signoffNo"));
        assertEquals(ProjectDeliverySignoffStatusEnum.PENDING.getStatus(),
                log.getAfterSnapshot().get("signoffStatus"));
        assertEquals(20L, log.getAfterSnapshot().get("outboundId"));
        assertEquals(ProjectOutboundStatusEnum.CONFIRMED.getStatus(),
                log.getAfterSnapshot().get("outboundStatus"));
        assertEquals(ProjectDeliverySignoffStatusEnum.PENDING.getStatus(),
                log.getAfterSnapshot().get("outboundSignoffStatus"));
        assertEquals("原出库备注", log.getAfterSnapshot().get("outboundRemark"));
        assertEquals(ProjectMainStatusEnum.DELIVERED.getStatus(),
                log.getAfterSnapshot().get("projectStatus"));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectLifecycleService);
    }

    @Test
    void testUpdateSignoff_pendingPreservesStatusAndLogsSnapshot() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setId(100L);
        reqVO.setSignoffNo("QS-UPDATED");
        reqVO.setRemark("修改签收信息");
        ProjectDeliverySignoffDO existing = pendingSignoff();
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(existing);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(existing);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.selectBySignoffNo(eq("QS-UPDATED"))).thenReturn(null);
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);

        projectDeliverySignoffService.updateSignoff(30L, reqVO);

        ArgumentCaptor<ProjectDeliverySignoffDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectDeliverySignoffMapper).updateById(updateCaptor.capture());
        verify(projectCustomIndexService).refreshIndex(eq("project_delivery_signoff"), eq(100L),
                eq(reqVO.getCustomData()));
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertEquals(ProjectDeliverySignoffStatusEnum.PENDING.getStatus(), updateCaptor.getValue().getStatus());
        assertEquals("QS-UPDATED", updateCaptor.getValue().getSignoffNo());
        assertEquals("delivery_signoff_update", logCaptor.getValue().getActionType());
        assertEquals(ProjectDeliverySignoffStatusEnum.PENDING.getStatus(),
                logCaptor.getValue().getBeforeSnapshot().get("signoffStatus"));
        assertEquals(ProjectDeliverySignoffStatusEnum.PENDING.getStatus(),
                logCaptor.getValue().getAfterSnapshot().get("signoffStatus"));
        verifyNoInteractions(projectLifecycleService);
    }

    @Test
    void testConfirmSignoff_pendingCompletesOutboundAndWarrantyTransition() {
        ProjectDeliverySignoffDO pending = pendingSignoff();
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pending);
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pending);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectListByProjectIdAndStatus(eq(10L), any()))
                .thenReturn(Collections.emptyList());
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);

        projectDeliverySignoffService.confirmSignoff(30L, 100L, "客户确认");

        ArgumentCaptor<ProjectDeliverySignoffDO> signoffCaptor =
                ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        ArgumentCaptor<ProjectProductOutboundDO> outboundCaptor =
                ArgumentCaptor.forClass(ProjectProductOutboundDO.class);
        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> lifecycleCaptor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectDeliverySignoffMapper).updateById(signoffCaptor.capture());
        verify(projectProductOutboundMapper).updateById(outboundCaptor.capture());
        verify(projectLifecycleService).transition(lifecycleCaptor.capture());
        assertEquals(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus(), signoffCaptor.getValue().getStatus());
        assertEquals(ProjectOutboundStatusEnum.SIGNED.getStatus(), outboundCaptor.getValue().getStatus());
        assertEquals(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus(),
                outboundCaptor.getValue().getSignoffStatus());
        assertEquals(ProjectMainStatusEnum.WARRANTY.getStatus(), lifecycleCaptor.getValue().getTargetStatus());
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmSignoff_repairBatchSignsWithoutAdvancingProjectWhileDeliveryIncomplete() {
        ProjectDeliverySignoffDO pending = pendingSignoff();
        when(projectDeliverySignoffMapper.selectById(100L)).thenReturn(pending);
        when(projectDeliverySignoffMapper.selectByIdForUpdate(100L)).thenReturn(pending);
        when(projectBaseMapper.selectByIdForUpdate(10L)).thenReturn(repairProject(ProjectMainStatusEnum.REWORKING));
        when(projectProductOutboundMapper.selectByIdForUpdate(20L)).thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);

        projectDeliverySignoffService.confirmSignoff(30L, 100L, "首批签收");

        ArgumentCaptor<ProjectDeliverySignoffDO> signoffCaptor = ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        ArgumentCaptor<ProjectProductOutboundDO> outboundCaptor = ArgumentCaptor.forClass(ProjectProductOutboundDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor = ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectDeliverySignoffMapper).updateById(signoffCaptor.capture());
        verify(projectProductOutboundMapper).updateById(outboundCaptor.capture());
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertEquals(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus(), signoffCaptor.getValue().getStatus());
        assertEquals(ProjectOutboundStatusEnum.SIGNED.getStatus(), outboundCaptor.getValue().getStatus());
        assertEquals(ProjectMainStatusEnum.REWORKING.getStatus(), logCaptor.getValue().getAfterSnapshot().get("projectStatus"));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectLifecycleService);
    }

    @Test
    void testConfirmSignoff_deliveredRepairWaitsForOtherOutboundSignoffBeforeWarranty() {
        ProjectDeliverySignoffDO pending = pendingSignoff();
        when(projectDeliverySignoffMapper.selectById(100L)).thenReturn(pending);
        when(projectDeliverySignoffMapper.selectByIdForUpdate(100L)).thenReturn(pending);
        when(projectBaseMapper.selectByIdForUpdate(10L)).thenReturn(repairProject(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(20L)).thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        ProjectProductOutboundDO other = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        other.setId(21L);
        when(projectProductOutboundMapper.selectListByProjectIdAndStatus(10L, Arrays.asList(
                ProjectOutboundStatusEnum.CONFIRMED.getStatus(), ProjectOutboundStatusEnum.DELIVERED.getStatus())))
                .thenReturn(Collections.singletonList(other));

        projectDeliverySignoffService.confirmSignoff(30L, 100L, "分批签收");

        ArgumentCaptor<ProjectProductOutboundDO> outboundCaptor = ArgumentCaptor.forClass(ProjectProductOutboundDO.class);
        verify(projectProductOutboundMapper).updateById(outboundCaptor.capture());
        assertEquals(20L, outboundCaptor.getValue().getId());
        assertEquals(ProjectOutboundStatusEnum.SIGNED.getStatus(), outboundCaptor.getValue().getStatus());
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectLifecycleService);
    }

    @Test
    void testConfirmSignoff_repeatedSignedIsIdempotentWithoutSideEffects() {
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(signedSignoff());
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(signedSignoff());

        projectDeliverySignoffService.confirmSignoff(30L, 100L, "重复确认");

        verify(projectDeliverySignoffMapper, never()).updateById(any(ProjectDeliverySignoffDO.class));
        verifyNoInteractions(projectBaseMapper, projectProductOutboundMapper, projectCustomIndexService,
                projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCancelSignoff_pendingVoidsWithoutOutboundOrProjectMutation() {
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pendingSignoff());
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pendingSignoff());
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);

        projectDeliverySignoffService.cancelSignoff(30L, 100L, "客户取消");

        ArgumentCaptor<ProjectDeliverySignoffDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        verify(projectDeliverySignoffMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectDeliverySignoffStatusEnum.VOIDED.getStatus(), updateCaptor.getValue().getStatus());
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService);
        verify(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCancelSignoff_repeatedVoidedIsIdempotentWithoutSideEffects() {
        ProjectDeliverySignoffDO cancelled = pendingSignoff();
        cancelled.setStatus(ProjectDeliverySignoffStatusEnum.VOIDED.getStatus());
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(cancelled);
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(cancelled);

        projectDeliverySignoffService.cancelSignoff(30L, 100L, null);

        verify(projectDeliverySignoffMapper, never()).updateById(any(ProjectDeliverySignoffDO.class));
        verifyNoInteractions(projectBaseMapper, projectProductOutboundMapper, projectCustomIndexService,
                projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testUpdateSignoff_rejectsParentMismatchBeforeWrite() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setId(100L);
        reqVO.setProjectId(999L);
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pendingSignoff());
        when(projectBaseMapper.selectByIdForUpdate(eq(999L)))
                .thenReturn(ProjectBaseDO.builder().id(999L).status(ProjectMainStatusEnum.DELIVERED.getStatus()).build());
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pendingSignoff());

        assertServiceException(() -> projectDeliverySignoffService.updateSignoff(30L, reqVO),
                DELIVERY_SIGNOFF_STATUS_INVALID);

        verify(projectDeliverySignoffMapper, never()).updateById(any(ProjectDeliverySignoffDO.class));
        verifyNoInteractions(projectProductOutboundMapper, projectCustomIndexService, projectLifecycleService,
                projectOperationLogService);
    }

    @Test
    void testConfirmSignoff_outboundUpdateFailureStopsWarrantyAndLogSideEffects() {
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pendingSignoff());
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pendingSignoff());
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(0);

        assertThrows(IllegalStateException.class,
                () -> projectDeliverySignoffService.confirmSignoff(30L, 100L, "确认失败回滚"));

        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testConfirmSignoff_projectLinkageFailureStopsLifecycleAndLogSideEffects() {
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pendingSignoff());
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pendingSignoff());
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.selectListByProjectIdAndStatus(eq(10L), any()))
                .thenReturn(Collections.emptyList());
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(0);

        assertThrows(IllegalStateException.class,
                () -> projectDeliverySignoffService.confirmSignoff(30L, 100L, "确认时项目联动失败"));

        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCreateSignoff_rejectsForgedAttachmentWithoutBusinessWrites() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setAttachmentUrls(Collections.singletonList("https://files.example.com/forged.jpg"));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        when(projectAttachmentRecordService.list(eq("project_product_outbound"), eq(20L)))
                .thenReturn(Collections.emptyList());

        assertThrows(ServiceException.class, () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCreateSignoff_rejectsCrossProjectOrLogicallyDeletedFormalAttachment() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setAttachmentUrls(Collections.singletonList("https://files.example.com/formal.jpg"));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        ProjectAttachmentRecordDO deletedAttachment = attachmentRecord(
                10L, 164L, "https://files.example.com/formal.jpg");
        deletedAttachment.setDeleted(true);
        when(projectAttachmentRecordService.list(eq("project_product_outbound"), eq(20L)))
                .thenReturn(Arrays.asList(
                        attachmentRecord(999L, 164L, "https://files.example.com/formal.jpg"),
                        deletedAttachment));

        assertThrows(ServiceException.class, () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
    }

    @Test
    void testCreateSignoff_acceptsFormalAttachmentFromSameProject() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setAttachmentUrls(Collections.singletonList("https://files.example.com/formal.jpg?signature=temp"));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        when(projectAttachmentRecordService.list(eq("project_product_outbound"), eq(20L)))
                .thenReturn(Collections.singletonList(
                        attachmentRecord(10L, 164L, "https://files.example.com/formal.jpg")));
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(107L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);

        assertEquals(107L, projectDeliverySignoffService.createSignoff(30L, reqVO));
    }

    @Test
    void testUpdateSignoff_usesProjectSignoffOutboundLockOrder() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setId(100L);
        reqVO.setSignoffNo("QS-UPDATED");
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pendingSignoff());
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(repairProject(ProjectMainStatusEnum.PARTIAL_INBOUND));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pendingSignoff());
        when(projectDeliverySignoffMapper.selectBySignoffNo(eq("QS-UPDATED"))).thenReturn(null);
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);

        projectDeliverySignoffService.updateSignoff(30L, reqVO);

        InOrder lockOrder = inOrder(projectBaseMapper, projectDeliverySignoffMapper,
                projectProductOutboundMapper);
        lockOrder.verify(projectBaseMapper).selectByIdForUpdate(10L);
        lockOrder.verify(projectDeliverySignoffMapper).selectByIdForUpdate(100L);
        lockOrder.verify(projectProductOutboundMapper).selectByIdForUpdate(20L);
    }

    @Test
    void testConfirmSignoff_usesProjectSignoffOutboundLockOrder() {
        ProjectDeliverySignoffDO pending = pendingSignoff();
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pending);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pending);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.selectListByProjectIdAndStatus(eq(10L), any()))
                .thenReturn(Collections.emptyList());
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);

        projectDeliverySignoffService.confirmSignoff(30L, 100L, "确认");

        InOrder lockOrder = inOrder(projectBaseMapper, projectDeliverySignoffMapper,
                projectProductOutboundMapper);
        lockOrder.verify(projectBaseMapper).selectByIdForUpdate(10L);
        lockOrder.verify(projectDeliverySignoffMapper).selectByIdForUpdate(100L);
        lockOrder.verify(projectProductOutboundMapper).selectByIdForUpdate(20L);
    }

    @Test
    void testCancelSignoff_usesProjectSignoffOutboundLockOrder() {
        ProjectDeliverySignoffDO pending = pendingSignoff();
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pending);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(repairProject(ProjectMainStatusEnum.PARTIAL_OUTBOUND));
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pending);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenReturn(1);

        projectDeliverySignoffService.cancelSignoff(30L, 100L, "取消");

        InOrder lockOrder = inOrder(projectBaseMapper, projectDeliverySignoffMapper,
                projectProductOutboundMapper);
        lockOrder.verify(projectBaseMapper).selectByIdForUpdate(10L);
        lockOrder.verify(projectDeliverySignoffMapper).selectByIdForUpdate(100L);
        lockOrder.verify(projectProductOutboundMapper).selectByIdForUpdate(20L);
    }

    @Test
    void testMutationMethodsDeclareSpringRollbackForCheckedDownstreamFailure() throws Exception {
        for (String methodName : Arrays.asList("createSignoff", "updateSignoff", "confirmSignoff", "cancelSignoff")) {
            Method method = Arrays.stream(ProjectDeliverySignoffServiceImpl.class.getMethods())
                    .filter(candidate -> candidate.getName().equals(methodName))
                    .findFirst().orElseThrow(AssertionError::new);
            Transactional transactional = method.getAnnotation(Transactional.class);
            assertTrue(transactional != null, methodName + " must be transactional");
            assertTrue(Arrays.asList(transactional.rollbackFor()).contains(Exception.class),
                    methodName + " must roll back checked downstream failures");
        }
    }

    @Test
    void testStatusMatrix_rejectsIllegalTerminalTransitions() {
        ProjectDeliverySignoffDO signed = signedSignoff();
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(signed);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(signed);
        assertServiceException(() -> projectDeliverySignoffService.cancelSignoff(30L, 100L, "取消"),
                DELIVERY_SIGNOFF_STATUS_INVALID);

        ProjectDeliverySignoffDO voided = pendingSignoff();
        voided.setId(101L);
        voided.setStatus(ProjectDeliverySignoffStatusEnum.VOIDED.getStatus());
        when(projectDeliverySignoffMapper.selectById(eq(101L))).thenReturn(voided);
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(101L))).thenReturn(voided);
        assertServiceException(() -> projectDeliverySignoffService.confirmSignoff(30L, 101L, "确认"),
                DELIVERY_SIGNOFF_STATUS_INVALID);
    }

    @Test
    void testStatusMatrix_updateAllowsOnlyPending() {
        for (String status : Arrays.asList(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus(),
                ProjectDeliverySignoffStatusEnum.VOIDED.getStatus())) {
            ProjectDeliverySignoffDO existing = pendingSignoff();
            existing.setStatus(status);
            when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(existing);
            when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                    .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
            when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                    .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
            when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(existing);

            ProjectDeliverySignoffSaveReqVO request = signoffReq();
            request.setId(100L);
            assertServiceException(() -> projectDeliverySignoffService.updateSignoff(30L, request),
                    DELIVERY_SIGNOFF_STATUS_INVALID);
        }
        verify(projectDeliverySignoffMapper, never()).updateById(any(ProjectDeliverySignoffDO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCreateSignoff_rejectsCrossTenantFormalAttachmentWithoutWrites() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setAttachmentUrls(Collections.singletonList("https://files.example.com/formal.jpg"));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        ProjectAttachmentRecordDO crossTenantRecord = new ProjectAttachmentRecordDO();
        crossTenantRecord.setProjectId(10L);
        crossTenantRecord.setTenantId(165L);
        crossTenantRecord.setFileUrl("https://files.example.com/formal.jpg");
        when(projectAttachmentRecordService.list(eq("project_product_outbound"), eq(20L)))
                .thenReturn(Collections.singletonList(crossTenantRecord));

        assertThrows(ServiceException.class, () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCreateSignoff_rejectsFormalAttachmentWhenTenantContextMissingWithoutWrites() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setAttachmentUrls(Collections.singletonList("https://files.example.com/formal.jpg"));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        TenantContextHolder.clear();

        assertThrows(ServiceException.class, () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        verifyNoInteractions(projectAttachmentRecordService);
        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testUpdateSignoff_rejectsLogicallyDeletedFormalAttachmentWithoutWrites() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setId(100L);
        reqVO.setAttachmentUrls(Collections.singletonList("https://files.example.com/formal.jpg"));
        ProjectAttachmentRecordDO deletedAttachment = attachmentRecord(
                10L, 164L, "https://files.example.com/formal.jpg");
        deletedAttachment.setDeleted(true);
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pendingSignoff());
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pendingSignoff());
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectAttachmentRecordService.list(eq("project_product_outbound"), eq(20L)))
                .thenReturn(Collections.singletonList(deletedAttachment));

        assertThrows(ServiceException.class, () -> projectDeliverySignoffService.updateSignoff(30L, reqVO));

        verify(projectDeliverySignoffMapper, never()).updateById(any(ProjectDeliverySignoffDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testConfirmSignoff_rejectsCrossTenantFormalAttachmentWithoutWrites() {
        ProjectDeliverySignoffDO pending = pendingSignoff();
        pending.setAttachmentUrls(Collections.singletonList("https://files.example.com/formal.jpg"));
        ProjectAttachmentRecordDO crossTenantRecord = attachmentRecord(
                10L, 165L, "https://files.example.com/formal.jpg");
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenReturn(pending);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenReturn(pending);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.DELIVERED));
        when(projectAttachmentRecordService.list(eq("project_product_outbound"), eq(20L)))
                .thenReturn(Collections.singletonList(crossTenantRecord));

        assertThrows(ServiceException.class,
                () -> projectDeliverySignoffService.confirmSignoff(30L, 100L, "确认"));

        verify(projectDeliverySignoffMapper, never()).updateById(any(ProjectDeliverySignoffDO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testConfirmAndCancelRace_hasEventBarrierAndSingleTerminalWinner() throws Exception {
        ProjectDeliverySignoffDO shared = pendingSignoff();
        ReentrantLock aggregateLock = new ReentrantLock();
        CountDownLatch initialReads = new CountDownLatch(2);
        CountDownLatch releaseReads = new CountDownLatch(1);
        when(projectDeliverySignoffMapper.selectById(eq(100L))).thenAnswer(invocation -> {
            initialReads.countDown();
            if (!initialReads.await(2, TimeUnit.SECONDS) || !releaseReads.await(2, TimeUnit.SECONDS)) {
                throw new AssertionError("signoff event barrier timed out");
            }
            return ProjectDeliverySignoffDO.builder().id(shared.getId()).projectId(shared.getProjectId())
                    .outboundId(shared.getOutboundId()).status(shared.getStatus()).signoffNo(shared.getSignoffNo())
                    .signoffDate(shared.getSignoffDate()).build();
        });
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenAnswer(invocation -> {
                    aggregateLock.lock();
                    return project(ProjectMainStatusEnum.DELIVERED);
                });
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenAnswer(invocation -> {
                    aggregateLock.lock();
                    return outbound(ProjectOutboundStatusEnum.DELIVERED);
                });
        when(projectDeliverySignoffMapper.selectByIdForUpdate(eq(100L))).thenAnswer(invocation -> {
            aggregateLock.lock();
            return ProjectDeliverySignoffDO.builder().id(shared.getId()).projectId(shared.getProjectId())
                    .outboundId(shared.getOutboundId()).status(shared.getStatus()).signoffNo(shared.getSignoffNo())
                    .signoffDate(shared.getSignoffDate()).build();
        });
        when(projectDeliverySignoffMapper.updateById(any(ProjectDeliverySignoffDO.class))).thenAnswer(invocation -> {
            ProjectDeliverySignoffDO update = invocation.getArgument(0);
            synchronized (shared) {
                if (!ProjectDeliverySignoffStatusEnum.PENDING.getStatus().equals(shared.getStatus())) {
                    unlockAggregate(aggregateLock);
                    return 0;
                }
                shared.setStatus(update.getStatus());
                unlockAggregate(aggregateLock);
                return 1;
            }
        });
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectProductOutboundMapper.selectListByProjectIdAndStatus(eq(10L), any()))
                .thenReturn(Collections.singletonList(outbound(ProjectOutboundStatusEnum.DELIVERED)));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> confirm = executor.submit(() -> projectDeliverySignoffService.confirmSignoff(30L, 100L, "确认"));
            Future<?> cancel = executor.submit(() -> projectDeliverySignoffService.cancelSignoff(30L, 100L, "取消"));
            assertTrue(initialReads.await(2, TimeUnit.SECONDS), "both actions must cross the read barrier");
            releaseReads.countDown();
            awaitFuture(confirm);
            awaitFuture(cancel);
            assertTrue(Arrays.asList(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus(),
                    ProjectDeliverySignoffStatusEnum.VOIDED.getStatus()).contains(shared.getStatus()));
        } finally {
            executor.shutdownNow();
        }
    }

    private void awaitFuture(Future<?> future) throws Exception {
        try {
            future.get(2, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            assertTrue(ex.getCause() instanceof ServiceException
                            || ex.getCause() instanceof IllegalStateException,
                    "losing concurrent action must fail as a visible state conflict");
        } catch (TimeoutException ex) {
            throw new AssertionError("concurrent signoff action deadlocked", ex);
        }
    }

    private void unlockAggregate(ReentrantLock aggregateLock) {
        aggregateLock.unlock();
        aggregateLock.unlock();
        aggregateLock.unlock();
    }

    @Test
    void testCreateSignoff_defaultsWarrantyToSixMonthsFromOutboundDate() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setWarrantyStartDate(null);
        reqVO.setWarrantyEndDate(null);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        ProjectProductOutboundDO outbound = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        outbound.setOutboundDate(LocalDate.of(2026, 7, 8));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L))).thenReturn(outbound);
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(107L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));

        assertEquals(107L, projectDeliverySignoffService.createSignoff(30L, reqVO));

        assertEquals(LocalDate.of(2026, 7, 8), reqVO.getWarrantyStartDate());
        assertEquals(LocalDate.of(2027, 1, 7), reqVO.getWarrantyEndDate());
        ArgumentCaptor<ProjectDeliverySignoffDO> signoffCaptor =
                ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        verify(projectDeliverySignoffMapper).insert(signoffCaptor.capture());
        assertEquals(reqVO.getWarrantyStartDate(), signoffCaptor.getValue().getWarrantyStartDate());
        assertEquals(reqVO.getWarrantyEndDate(), signoffCaptor.getValue().getWarrantyEndDate());
    }

    @Test
    void testCreateSignoff_defaultsWarrantyAcrossLeapYearMonthEnd() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setSignoffDate(LocalDate.of(2023, 8, 31));
        reqVO.setWarrantyStartDate(null);
        reqVO.setWarrantyEndDate(null);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        ProjectProductOutboundDO outbound = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        outbound.setOutboundDate(LocalDate.of(2023, 8, 31));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L))).thenReturn(outbound);
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(108L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));

        projectDeliverySignoffService.createSignoff(30L, reqVO);

        assertEquals(LocalDate.of(2023, 8, 31), reqVO.getWarrantyStartDate());
        assertEquals(LocalDate.of(2024, 2, 28), reqVO.getWarrantyEndDate());
    }

    @Test
    void testCreateSignoff_rejectsMissingOutboundDate() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        ProjectProductOutboundDO outbound = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        outbound.setOutboundDate(null);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L))).thenReturn(outbound);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        assertEquals("出库单缺少出库日期: outboundId=20", failure.getMessage());
        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
    }

    @Test
    void testCreateSignoff_rejectsWarrantyStartBeforeOutboundDate() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setWarrantyStartDate(LocalDate.of(2026, 7, 7));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));

        ServiceException failure = assertThrows(ServiceException.class,
                () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        assertEquals("质保开始日期不能早于出库日期", failure.getMessage());
        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
    }

    @Test
    void testCreateSignoff_rejectsSignoffBeforeOutboundDate() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        ProjectProductOutboundDO outbound = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        outbound.setOutboundDate(LocalDate.of(2026, 7, 10));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L))).thenReturn(outbound);

        assertThrows(ServiceException.class,
                () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
    }

    @Test
    void testCreateSignoff_rejectsWarrantyEndBeforeStart() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setWarrantyStartDate(LocalDate.of(2026, 7, 10));
        reqVO.setWarrantyEndDate(LocalDate.of(2026, 7, 9));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        ProjectProductOutboundDO outbound = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        outbound.setOutboundDate(LocalDate.of(2026, 7, 8));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L))).thenReturn(outbound);

        assertThrows(ServiceException.class,
                () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
    }

    @Test
    void testCreateSignoff_rejectsIncompleteWarrantyRange() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setWarrantyEndDate(null);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        ProjectProductOutboundDO outbound = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        outbound.setOutboundDate(LocalDate.of(2026, 7, 8));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L))).thenReturn(outbound);

        assertThrows(ServiceException.class,
                () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
    }

    @Test
    void testCreateSignoff_multipleOutboundsRemainPendingUntilExplicitConfirmation() {
        ProjectDeliverySignoffSaveReqVO firstReqVO = signoffReq();
        ProjectDeliverySignoffSaveReqVO secondReqVO = signoffReq();
        secondReqVO.setSignoffNo("QS-002");
        secondReqVO.setOutboundId(21L);
        ProjectProductOutboundDO firstOutbound = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        ProjectProductOutboundDO secondOutbound = outbound(ProjectOutboundStatusEnum.CONFIRMED);
        secondOutbound.setId(21L);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED), project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L))).thenReturn(firstOutbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(21L))).thenReturn(secondOutbound);
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(100L + signoff.getOutboundId());
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));
        assertEquals(120L, projectDeliverySignoffService.createSignoff(30L, firstReqVO));
        assertEquals(121L, projectDeliverySignoffService.createSignoff(30L, secondReqVO));

        ArgumentCaptor<ProjectDeliverySignoffDO> signoffCaptor =
                ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        verify(projectDeliverySignoffMapper, times(2)).insert(signoffCaptor.capture());
        assertTrue(signoffCaptor.getAllValues().stream()
                .allMatch(signoff -> ProjectDeliverySignoffStatusEnum.PENDING.getStatus()
                        .equals(signoff.getStatus())));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectLifecycleService);
    }

    @Test
    void testCreateSignoff_normalizesSignoffNoAnd500SupplementaryCodePointRemark() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        String normalizedRemark = String.join("", Collections.nCopies(500, "\uD83D\uDD27"));
        reqVO.setSignoffNo("  QS-001  ");
        reqVO.setRemark("  " + normalizedRemark + "  ");
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(101L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);

        assertEquals(101L, projectDeliverySignoffService.createSignoff(30L, reqVO));

        ArgumentCaptor<ProjectDeliverySignoffDO> signoffCaptor =
                ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectDeliverySignoffMapper).selectBySignoffNo("QS-001");
        verify(projectDeliverySignoffMapper).insert(signoffCaptor.capture());
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertEquals("QS-001", signoffCaptor.getValue().getSignoffNo());
        assertEquals(normalizedRemark, signoffCaptor.getValue().getRemark());
        assertEquals(normalizedRemark, logCaptor.getValue().getReason());
        assertEquals(normalizedRemark, logCaptor.getValue().getRemark());
        assertEquals("QS-001", logCaptor.getValue().getBeforeSnapshot().get("signoffNo"));
        assertEquals("QS-001", logCaptor.getValue().getAfterSnapshot().get("signoffNo"));
        assertEquals(normalizedRemark, logCaptor.getValue().getAfterSnapshot().get("signoffRemark"));
        assertEquals("原出库备注", logCaptor.getValue().getAfterSnapshot().get("outboundRemark"));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectLifecycleService);
    }

    @Test
    void testCreateSignoff_nullRemarkAllowed() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        reqVO.setRemark(null);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(102L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);

        assertEquals(102L, projectDeliverySignoffService.createSignoff(30L, reqVO));

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertNull(logCaptor.getValue().getReason());
        assertNull(logCaptor.getValue().getRemark());
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectLifecycleService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testCreateSignoff_afterSnapshotDoesNotShareMutableRequestContainers() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        List<String> attachmentUrls = new ArrayList<>(Arrays.asList("file-a", "file-b"));
        List<String> tags = new ArrayList<>(Collections.singletonList("signed"));
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("tags", tags);
        reqVO.setAttachmentUrls(attachmentUrls);
        reqVO.setCustomData(customData);
        when(projectAttachmentRecordService.list(eq("project_product_outbound"), eq(20L)))
                .thenReturn(Arrays.asList(
                        attachmentRecord(10L, 164L, "file-a"),
                        attachmentRecord(10L, 164L, "file-b")));
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(103L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);

        projectDeliverySignoffService.createSignoff(30L, reqVO);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        attachmentUrls.add("file-c");
        tags.add("mutated");
        customData.put("late", true);
        Map<String, Object> afterSnapshot = logCaptor.getValue().getAfterSnapshot();
        assertEquals(Arrays.asList("file-a", "file-b"), afterSnapshot.get("signoffAttachmentUrls"));
        Map<String, Object> snapshotCustomData =
                (Map<String, Object>) afterSnapshot.get("signoffCustomData");
        assertEquals(Collections.singletonList("signed"), snapshotCustomData.get("tags"));
        assertEquals(false, snapshotCustomData.containsKey("late"));
    }

    @Test
    void testCreateSignoff_cyclicCustomDataFailsWithoutSuccessLog() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("self", customData);
        reqVO.setCustomData(customData);
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(103L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        assertEquals("Delivery signoff snapshot contains a cyclic container", failure.getMessage());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCreateSignoff_normalized501SupplementaryCodePointRemarkFailsBeforeLookupOrSideEffects() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        String remark = String.join("", Collections.nCopies(501, "\uD83D\uDD27"));
        reqVO.setRemark("  " + remark + "  ");

        assertThrows(ServiceException.class, () -> projectDeliverySignoffService.createSignoff(30L, reqVO));

        verifyNoInteractions(projectDeliverySignoffMapper, projectBaseMapper, projectProductOutboundMapper,
                projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCreateSignoff_locksProjectBeforeOutboundAndChecksExistingSignoff() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        when(projectDeliverySignoffMapper.selectSignedByOutboundId(eq(20L)))
                .thenReturn(ProjectDeliverySignoffDO.builder().id(99L).build());

        assertServiceException(() -> projectDeliverySignoffService.createSignoff(30L, reqVO),
                DELIVERY_SIGNOFF_STATUS_INVALID);

        InOrder readOrder = inOrder(projectBaseMapper, projectProductOutboundMapper,
                projectDeliverySignoffMapper);
        readOrder.verify(projectBaseMapper).selectByIdForUpdate(10L);
        readOrder.verify(projectProductOutboundMapper).selectByIdForUpdate(20L);
        readOrder.verify(projectDeliverySignoffMapper).selectSignedByOutboundId(20L);
        verify(projectBaseMapper, never()).selectById(any());
        verify(projectProductOutboundMapper, never()).selectById(any());
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCreateSignoff_insertZeroFailsBeforeRemainingSideEffects() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        when(projectDeliverySignoffMapper.insert(any(ProjectDeliverySignoffDO.class))).thenReturn(0);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectDeliverySignoffService.createSignoff(30L, reqVO));
        assertEquals("客户签收记录写入影响行数异常: actualRows=0", exception.getMessage());

        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCreateSignoff_insertTwoRowsFailsBeforeRemainingSideEffects() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        when(projectDeliverySignoffMapper.insert(any(ProjectDeliverySignoffDO.class))).thenReturn(2);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectDeliverySignoffService.createSignoff(30L, reqVO));
        assertEquals("客户签收记录写入影响行数异常: actualRows=2", exception.getMessage());

        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verifyNoInteractions(projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testCreateSignoff_rejectsProjectNotDelivered() {
        ProjectBaseDO process = project(ProjectMainStatusEnum.PARTIAL_OUTBOUND);
        process.setProjectType(ProjectTypeEnum.PROCESS.getType());
        when(projectBaseMapper.selectByIdForUpdate(eq(10L))).thenReturn(process);

        assertServiceException(() -> projectDeliverySignoffService.createSignoff(30L, signoffReq()),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectDeliverySignoffMapper, never()).insert(any(ProjectDeliverySignoffDO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
    }

    @Test
    void testCreateSignoff_repairAllowsConfirmedOutboundBeforeAcceptanceFinishes() {
        when(projectBaseMapper.selectByIdForUpdate(10L))
                .thenReturn(repairProject(ProjectMainStatusEnum.PENDING_ACCEPTANCE));
        when(projectProductOutboundMapper.selectByIdForUpdate(20L)).thenReturn(outbound(ProjectOutboundStatusEnum.CONFIRMED));
        doAnswer(invocation -> {
            ProjectDeliverySignoffDO signoff = invocation.getArgument(0);
            signoff.setId(100L);
            return 1;
        }).when(projectDeliverySignoffMapper).insert(any(ProjectDeliverySignoffDO.class));

        assertEquals(100L, projectDeliverySignoffService.createSignoff(30L, signoffReq()));

        ArgumentCaptor<ProjectDeliverySignoffDO> signoffCaptor = ArgumentCaptor.forClass(ProjectDeliverySignoffDO.class);
        verify(projectDeliverySignoffMapper).insert(signoffCaptor.capture());
        assertEquals(20L, signoffCaptor.getValue().getOutboundId());
        assertEquals(ProjectDeliverySignoffStatusEnum.PENDING.getStatus(), signoffCaptor.getValue().getStatus());
    }

    @Test
    void testCreateSignoff_outboundNotExists() {
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));

        assertServiceException(() -> projectDeliverySignoffService.createSignoff(30L, signoffReq()),
                PRODUCT_OUTBOUND_NOT_EXISTS);
    }

    @Test
    void testCreateSignoff_duplicateSignoffNo() {
        when(projectDeliverySignoffMapper.selectBySignoffNo(eq("QS-001")))
                .thenReturn(ProjectDeliverySignoffDO.builder().id(99L).build());

        assertServiceException(() -> projectDeliverySignoffService.createSignoff(30L, signoffReq()),
                DELIVERY_SIGNOFF_NO_DUPLICATE);
    }

    @Test
    void testCreateSignoff_outboundAlreadySigned() {
        ProjectDeliverySignoffSaveReqVO reqVO = signoffReq();
        when(projectBaseMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(project(ProjectMainStatusEnum.DELIVERED));
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(outbound(ProjectOutboundStatusEnum.SIGNED));

        assertServiceException(() -> projectDeliverySignoffService.createSignoff(30L, reqVO),
                DELIVERY_SIGNOFF_STATUS_INVALID);
    }

    @Test
    void testValidateDeliverySignoff_notExists() {
        assertServiceException(() -> projectDeliverySignoffService.validateDeliverySignoff(100L),
                DELIVERY_SIGNOFF_NOT_EXISTS);
    }

    @Test
    void testGetDeliverySignoffPage() {
        ProjectDeliverySignoffPageReqVO pageReqVO = new ProjectDeliverySignoffPageReqVO();
        PageResult<ProjectDeliverySignoffDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectDeliverySignoffDO.builder().id(100L).build()), 1L);
        when(projectDeliverySignoffMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectDeliverySignoffDO> result =
                projectDeliverySignoffService.getDeliverySignoffPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    private ProjectDeliverySignoffSaveReqVO signoffReq() {
        ProjectDeliverySignoffSaveReqVO reqVO = new ProjectDeliverySignoffSaveReqVO();
        reqVO.setSignoffNo("QS-001");
        reqVO.setProjectId(10L);
        reqVO.setOutboundId(20L);
        reqVO.setCustomerName("客户A");
        reqVO.setSignoffUser("张三");
        reqVO.setSignoffDate(LocalDate.of(2026, 7, 9));
        reqVO.setWarrantyStartDate(LocalDate.of(2026, 7, 9));
        reqVO.setWarrantyEndDate(LocalDate.of(2027, 7, 8));
        reqVO.setRemark("客户已签收");
        return reqVO;
    }

    private ProjectDeliverySignoffDO pendingSignoff() {
        return ProjectDeliverySignoffDO.builder()
                .id(100L)
                .signoffNo("QS-001")
                .projectId(10L)
                .outboundId(20L)
                .signoffDate(LocalDate.of(2026, 7, 9))
                .status(ProjectDeliverySignoffStatusEnum.PENDING.getStatus())
                .warrantyStartDate(LocalDate.of(2026, 7, 9))
                .warrantyEndDate(LocalDate.of(2027, 7, 8))
                .remark("原签收备注")
                .build();
    }

    private ProjectDeliverySignoffDO signedSignoff() {
        return ProjectDeliverySignoffDO.builder()
                .id(100L)
                .signoffNo("QS-001")
                .projectId(10L)
                .outboundId(20L)
                .signoffDate(LocalDate.of(2026, 7, 9))
                .status(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus())
                .warrantyStartDate(LocalDate.of(2026, 7, 9))
                .warrantyEndDate(LocalDate.of(2027, 7, 8))
                .remark("原签收备注")
                .build();
    }

    private ProjectBaseDO project(ProjectMainStatusEnum status) {
        return ProjectBaseDO.builder()
                .id(10L)
                .status(status.getStatus())
                .build();
    }

    private ProjectBaseDO repairProject(ProjectMainStatusEnum status) {
        ProjectBaseDO project = project(status);
        project.setProjectType(ProjectTypeEnum.REPAIR.getType());
        return project;
    }

    private ProjectAttachmentRecordDO attachmentRecord(Long projectId, Long tenantId, String fileUrl) {
        ProjectAttachmentRecordDO record = ProjectAttachmentRecordDO.builder()
                .projectId(projectId)
                .fileUrl(fileUrl)
                .build();
        record.setTenantId(tenantId);
        return record;
    }

    private ProjectProductOutboundDO outbound(ProjectOutboundStatusEnum status) {
        return ProjectProductOutboundDO.builder()
                .id(20L)
                .projectId(10L)
                .outboundDate(LocalDate.of(2026, 7, 8))
                .status(status.getStatus())
                .signoffStatus(ProjectDeliverySignoffStatusEnum.PENDING.getStatus())
                .remark("原出库备注")
                .build();
    }

}
