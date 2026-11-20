package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectFulfillmentProgressServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFulfillmentProgressServiceImpl projectFulfillmentProgressService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Mock
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Mock
    private ProjectProductInboundItemMapper projectProductInboundItemMapper;
    @Mock
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Mock
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Mock
    private ProjectLifecycleService projectLifecycleService;

    @Test
    void testValidateInboundReady_groupsQuantitiesAndLocksAcceptanceIdsAscending() {
        stubProject(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.PARTIAL, "60.0000");
        when(projectAcceptanceRecordMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(acceptance(10L, 100L, ProjectAcceptanceResultEnum.QUALIFIED, "40.0000"));
        when(projectAcceptanceRecordMapper.selectByIdForUpdate(eq(20L)))
                .thenReturn(acceptance(20L, 100L, ProjectAcceptanceResultEnum.MIXED, "20.0000"));
        when(projectProductInboundItemMapper.sumConfirmedQtyByAcceptanceRecordIdForUpdate(eq(10L)))
                .thenReturn(BigDecimal.ZERO);
        when(projectProductInboundItemMapper.sumConfirmedQtyByAcceptanceRecordIdForUpdate(eq(20L)))
                .thenReturn(BigDecimal.ZERO);

        projectFulfillmentProgressService.validateInboundReady(100L, Arrays.asList(
                inboundItem(20L, "20.0000"),
                inboundItem(10L, "30.0000"),
                inboundItem(10L, "10.0000")));

        InOrder order = inOrder(projectBaseMapper, projectAcceptanceRecordMapper,
                projectProductInboundItemMapper);
        order.verify(projectBaseMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectAcceptanceRecordMapper).selectByIdForUpdate(eq(10L));
        order.verify(projectProductInboundItemMapper).sumConfirmedQtyByAcceptanceRecordIdForUpdate(eq(10L));
        order.verify(projectAcceptanceRecordMapper).selectByIdForUpdate(eq(20L));
        order.verify(projectProductInboundItemMapper).sumConfirmedQtyByAcceptanceRecordIdForUpdate(eq(20L));
    }

    @Test
    void testValidateInboundReady_sameAcceptanceLinesCannotExceedQualifiedQty() {
        stubCapacity("40.0000", BigDecimal.ZERO);

        assertServiceException(() -> projectFulfillmentProgressService.validateInboundReady(100L, Arrays.asList(
                        inboundItem(10L, "30.0000"), inboundItem(10L, "30.0000"))),
                PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
    }

    @Test
    void testValidateInboundReady_repairReworkingAllowsOnlyRemainingQualifiedQuantity() {
        stubProject(ProjectMainStatusEnum.REWORKING, ProjectAcceptanceProgressEnum.PARTIAL, "10.0000",
                ProjectTypeEnum.REPAIR);
        when(projectAcceptanceRecordMapper.selectByIdForUpdate(10L))
                .thenReturn(acceptance(10L, 100L, ProjectAcceptanceResultEnum.MIXED, "4.0000"));
        when(projectProductInboundItemMapper.sumConfirmedQtyByAcceptanceRecordIdForUpdate(10L))
                .thenReturn(new BigDecimal("1.0000"));

        projectFulfillmentProgressService.validateInboundReady(100L,
                Collections.singletonList(inboundItem(10L, "3.0000")));
        assertServiceException(() -> projectFulfillmentProgressService.validateInboundReady(100L,
                        Collections.singletonList(inboundItem(10L, "3.0001"))),
                PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
    }

    @Test
    void testValidateInboundReady_processingReworkingStillRejected() {
        stubProject(ProjectMainStatusEnum.REWORKING, ProjectAcceptanceProgressEnum.PARTIAL, "10.0000");

        assertServiceException(() -> projectFulfillmentProgressService.validateInboundReady(100L,
                        Collections.singletonList(inboundItem(10L, "1.0000"))),
                PROJECT_STATUS_PRECONDITION_FAILED);
        verifyNoInteractions(projectAcceptanceRecordMapper, projectProductInboundItemMapper);
    }

    @Test
    void testValidateInboundReady_confirmedDocumentsConsumeCapacity() {
        stubCapacity("40.0000", new BigDecimal("10.0000"));

        assertServiceException(() -> projectFulfillmentProgressService.validateInboundReady(100L,
                        Collections.singletonList(inboundItem(10L, "31.0000"))),
                PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
    }

    @Test
    void testValidateInboundReady_crossProjectAcceptanceRejected() {
        stubProject(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.PARTIAL, "40.0000");
        when(projectAcceptanceRecordMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(acceptance(10L, 999L, ProjectAcceptanceResultEnum.QUALIFIED, "40.0000"));

        assertServiceException(() -> projectFulfillmentProgressService.validateInboundReady(100L,
                        Collections.singletonList(inboundItem(10L, "1.0000"))),
                PRODUCT_INBOUND_ACCEPTANCE_INVALID);
        verify(projectProductInboundItemMapper, never())
                .sumConfirmedQtyByAcceptanceRecordIdForUpdate(any());
    }

    @Test
    void testValidateInboundReady_invalidQuantityRejectedBeforeLocks() {
        assertServiceException(() -> projectFulfillmentProgressService.validateInboundReady(100L,
                        Collections.singletonList(inboundItem(10L, "0.0000"))),
                PRODUCT_INBOUND_QUANTITY_INVALID);
        verify(projectBaseMapper, never()).selectByIdForUpdate(any());
        verify(projectAcceptanceRecordMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    void testValidateInboundReady_missingAcceptanceRejected() {
        assertServiceException(() -> projectFulfillmentProgressService.validateInboundReady(100L,
                        Collections.singletonList(inboundItem(null, "1.0000"))),
                PRODUCT_INBOUND_ACCEPTANCE_INVALID);
        verify(projectBaseMapper, never()).selectByIdForUpdate(any());
        verify(projectAcceptanceRecordMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    void testReconcile_partialAcceptanceKeepsFinalAcceptanceStage() {
        stubReconcile(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.PARTIAL,
                "100.0000", "40.0000", "0");

        projectFulfillmentProgressService.reconcileAfterInbound(100L, 30L);

        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    @Test
    void testReconcile_activeRectificationMovesProjectToReworking() {
        stubProject(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.PARTIAL, "100.0000");
        when(projectReworkRecordMapper.existsActiveRectificationByProjectId(eq(100L))).thenReturn(true);

        projectFulfillmentProgressService.reconcileAfterAcceptance(100L, 30L);

        assertLifecycleTransition(ProjectMainStatusEnum.REWORKING,
                "acceptance_fulfillment_reconcile", "验收后履约状态回算");
    }

    @Test
    void testReconcileAfterRework_lastRectificationFinishedReturnsPendingAcceptance() {
        stubProject(ProjectMainStatusEnum.REWORKING, ProjectAcceptanceProgressEnum.PARTIAL, "100.0000");
        when(projectReworkRecordMapper.existsActiveRectificationByProjectId(eq(100L))).thenReturn(false);

        projectFulfillmentProgressService.reconcileAfterRework(100L, 30L);

        assertLifecycleTransition(ProjectMainStatusEnum.PENDING_ACCEPTANCE,
                "rework_fulfillment_reconcile", "返修后履约状态回算");
    }

    @Test
    void testReconcile_completedAcceptanceWithoutInboundMovesPendingInbound() {
        stubReconcile(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.COMPLETED,
                "100.0000", "0", "0");

        projectFulfillmentProgressService.reconcileAfterAcceptance(100L, 30L);

        assertLifecycleTransition(ProjectMainStatusEnum.PENDING_INBOUND,
                "acceptance_fulfillment_reconcile", "验收后履约状态回算");
    }

    @Test
    void testReconcile_completedAcceptanceWithPartialInboundMovesPartialInbound() {
        stubReconcile(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.COMPLETED,
                "100.0000", "40.0000", "0");

        projectFulfillmentProgressService.reconcileAfterAcceptance(100L, 30L);

        assertLifecycleTransition(ProjectMainStatusEnum.PARTIAL_INBOUND,
                "acceptance_fulfillment_reconcile", "验收后履约状态回算");
    }

    @Test
    void testReconcile_fullInboundMovesPendingOutbound() {
        stubReconcile(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.COMPLETED,
                "100.0000", "100.0000", "0");

        projectFulfillmentProgressService.reconcileAfterInbound(100L, 30L);

        assertLifecycleTransition(ProjectMainStatusEnum.PENDING_OUTBOUND,
                "product_inbound_reconcile", "成品入库状态回算");
    }

    @Test
    void testReconcile_inboundReversalMovesBackToPartialInbound() {
        stubReconcile(ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectAcceptanceProgressEnum.COMPLETED,
                "100.0000", "40.0000", "0");

        projectFulfillmentProgressService.reconcileAfterInbound(100L, 30L);

        assertLifecycleTransition(ProjectMainStatusEnum.PARTIAL_INBOUND,
                "product_inbound_reconcile", "成品入库状态回算");
    }

    @Test
    void testReconcile_repairInboundReversalCannotUndercutAlreadyShippedQuantity() {
        stubProject(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.PARTIAL,
                "10.0000", ProjectTypeEnum.REPAIR);
        when(projectProductInboundMapper.sumConfirmedQtyByProjectIdForUpdate(100L))
                .thenReturn(new BigDecimal("3.0000"));
        when(projectProductOutboundMapper.sumConfirmedQtyByProjectIdForUpdate(100L))
                .thenReturn(new BigDecimal("4.0000"));

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectFulfillmentProgressService.reconcileAfterInbound(100L, 30L));

        assertEquals(PROJECT_STATUS_PRECONDITION_FAILED.getCode(), error.getCode());
        verifyNoInteractions(projectLifecycleService);
    }

    @Test
    void testReconcile_repairInboundReversalKeepsEnoughStockForEarlierShipment() {
        stubProject(ProjectMainStatusEnum.PARTIAL_OUTBOUND, ProjectAcceptanceProgressEnum.COMPLETED,
                "10.0000", ProjectTypeEnum.REPAIR);
        when(projectProductInboundMapper.sumConfirmedQtyByProjectIdForUpdate(100L))
                .thenReturn(new BigDecimal("4.0000"));
        when(projectProductOutboundMapper.sumConfirmedQtyByProjectIdForUpdate(100L))
                .thenReturn(new BigDecimal("4.0000"));

        projectFulfillmentProgressService.reconcileAfterInbound(100L, 30L);

        assertLifecycleTransition(ProjectMainStatusEnum.PARTIAL_INBOUND,
                "product_inbound_reconcile", "成品入库状态回算");
    }

    @Test
    void testReconcile_repairInboundUsesLockedReworkStateInsteadOfTransactionSnapshot() {
        stubProject(ProjectMainStatusEnum.REWORKING, ProjectAcceptanceProgressEnum.PARTIAL,
                "10.0000", ProjectTypeEnum.REPAIR);
        when(projectProductInboundMapper.sumConfirmedQtyByProjectIdForUpdate(100L))
                .thenReturn(new BigDecimal("4.0000"));
        when(projectProductOutboundMapper.sumConfirmedQtyByProjectIdForUpdate(100L))
                .thenReturn(new BigDecimal("2.0000"));

        projectFulfillmentProgressService.reconcileAfterInbound(100L, 30L);

        verifyNoInteractions(projectReworkRecordMapper, projectLifecycleService);
    }

    @Test
    void testReconcile_outboundConfirmationAndReversal() {
        stubReconcile(ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectAcceptanceProgressEnum.COMPLETED,
                "100.0000", "100.0000", "40.0000");
        projectFulfillmentProgressService.reconcileAfterOutbound(100L, 30L);
        assertLifecycleTransition(ProjectMainStatusEnum.PARTIAL_OUTBOUND,
                "product_outbound_reconcile", "成品出库状态回算");

        org.mockito.Mockito.reset(projectLifecycleService, projectBaseMapper,
                projectProductInboundMapper, projectProductOutboundMapper);
        stubReconcile(ProjectMainStatusEnum.DELIVERED, ProjectAcceptanceProgressEnum.COMPLETED,
                "100.0000", "100.0000", "40.0000");
        projectFulfillmentProgressService.reconcileAfterOutbound(100L, 30L);
        assertLifecycleTransition(ProjectMainStatusEnum.PARTIAL_OUTBOUND,
                "product_outbound_reconcile", "成品出库状态回算");
    }

    @Test
    void testReconcile_fullOutboundMovesDelivered() {
        stubReconcile(ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectAcceptanceProgressEnum.COMPLETED,
                "100.0000", "100.0000", "100.0000");

        projectFulfillmentProgressService.reconcileAfterOutbound(100L, 30L);

        assertLifecycleTransition(ProjectMainStatusEnum.DELIVERED,
                "product_outbound_reconcile", "成品出库状态回算");
    }

    @Test
    void testReconcile_nullOperatorFailsBeforeProjectLookupAndLifecycleTransition() {
        assertThrows(IllegalArgumentException.class,
                () -> projectFulfillmentProgressService.reconcileAfterAcceptance(100L, null));
        assertThrows(IllegalArgumentException.class,
                () -> projectFulfillmentProgressService.reconcileAfterInbound(100L, null));
        assertThrows(IllegalArgumentException.class,
                () -> projectFulfillmentProgressService.reconcileAfterOutbound(100L, null));
        assertThrows(IllegalArgumentException.class,
                () -> projectFulfillmentProgressService.reconcileAfterRework(100L, null));

        verifyNoInteractions(projectBaseMapper, projectAcceptanceRecordMapper, projectProductInboundItemMapper,
                projectProductInboundMapper, projectProductOutboundMapper, projectReworkRecordMapper,
                projectLifecycleService);
    }

    @Test
    void testValidateOutboundReady_rejectsBeforeOutboundStage() {
        stubProject(ProjectMainStatusEnum.PARTIAL_INBOUND, ProjectAcceptanceProgressEnum.COMPLETED, "100.0000");

        ServiceException error = assertThrows(ServiceException.class,
                () -> projectFulfillmentProgressService.validateOutboundReady(100L));
        assertEquals(PROJECT_STATUS_PRECONDITION_FAILED.getCode(), error.getCode());
        assertEquals("当前项目状态为“部分入库”，仅“待发货”或“部分发货”状态可确认出库，请先完成验收和成品入库",
                error.getMessage());
    }

    @Test
    void testValidateOutboundReady_repairAllowsShipmentAtEachPartialStage() {
        for (ProjectMainStatusEnum status : Arrays.asList(ProjectMainStatusEnum.PENDING_ACCEPTANCE,
                ProjectMainStatusEnum.REWORKING, ProjectMainStatusEnum.PARTIAL_INBOUND)) {
            stubProject(status, ProjectAcceptanceProgressEnum.PARTIAL, "10.0000", ProjectTypeEnum.REPAIR);

            projectFulfillmentProgressService.validateOutboundReady(100L);
        }
    }

    @Test
    void testValidateOutboundQuantity_repairReservesOnlyNetConfirmedInboundQuantity() {
        stubProject(ProjectMainStatusEnum.REWORKING, ProjectAcceptanceProgressEnum.PARTIAL, "10.0000",
                ProjectTypeEnum.REPAIR);
        when(projectProductInboundMapper.sumConfirmedQtyByProjectIdForUpdate(100L))
                .thenReturn(new BigDecimal("4.0000"));
        when(projectProductOutboundMapper.sumConfirmedQtyByProjectIdForUpdate(100L))
                .thenReturn(new BigDecimal("1.0000"));

        projectFulfillmentProgressService.validateOutboundQuantity(100L, new BigDecimal("3.0000"));
        ServiceException error = assertThrows(ServiceException.class,
                () -> projectFulfillmentProgressService.validateOutboundQuantity(100L, new BigDecimal("3.0001")));
        assertEquals(PROJECT_STATUS_PRECONDITION_FAILED.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("超过剩余可出库数量3"));
    }

    @Test
    void testLockProjectForUpdate_locksExistingProject() {
        stubProject(ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectAcceptanceProgressEnum.COMPLETED, "100.0000");

        projectFulfillmentProgressService.lockProjectForUpdate(100L);

        verify(projectBaseMapper).selectByIdForUpdate(eq(100L));
    }

    @Test
    void testLockProjectForUpdate_missingProjectFails() {
        assertServiceException(() -> projectFulfillmentProgressService.lockProjectForUpdate(100L),
                PROJECT_NOT_EXISTS);
        verify(projectBaseMapper).selectByIdForUpdate(eq(100L));
    }

    private void stubCapacity(String qualifiedQty, BigDecimal confirmedQty) {
        stubProject(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectAcceptanceProgressEnum.PARTIAL, "40.0000");
        when(projectAcceptanceRecordMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(acceptance(10L, 100L, ProjectAcceptanceResultEnum.QUALIFIED, qualifiedQty));
        when(projectProductInboundItemMapper.sumConfirmedQtyByAcceptanceRecordIdForUpdate(eq(10L)))
                .thenReturn(confirmedQty);
    }

    private void stubReconcile(ProjectMainStatusEnum status, ProjectAcceptanceProgressEnum acceptanceProgress,
            String productQty, String inboundQty, String outboundQty) {
        stubProject(status, acceptanceProgress, productQty);
        if (ProjectAcceptanceProgressEnum.COMPLETED.equals(acceptanceProgress)) {
            BigDecimal inbound = new BigDecimal(inboundQty);
            when(projectProductInboundMapper.sumConfirmedQtyByProjectIdForUpdate(eq(100L)))
                    .thenReturn(inbound);
            if (inbound.compareTo(new BigDecimal(productQty)) >= 0) {
                when(projectProductOutboundMapper.sumConfirmedQtyByProjectIdForUpdate(eq(100L)))
                        .thenReturn(new BigDecimal(outboundQty));
            }
        }
    }

    private void stubProject(ProjectMainStatusEnum status, ProjectAcceptanceProgressEnum acceptanceProgress,
            String productQty) {
        stubProject(status, acceptanceProgress, productQty, ProjectTypeEnum.PROCESS);
    }

    private void stubProject(ProjectMainStatusEnum status, ProjectAcceptanceProgressEnum acceptanceProgress,
            String productQty, ProjectTypeEnum projectType) {
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(ProjectBaseDO.builder()
                .id(100L)
                .projectType(projectType.getType())
                .status(status.getStatus())
                .acceptanceStatus(acceptanceProgress.getProgress())
                .productQty(new BigDecimal(productQty))
                .build());
    }

    private ProjectAcceptanceRecordDO acceptance(Long id, Long projectId,
            ProjectAcceptanceResultEnum result, String qualifiedQty) {
        String status = ProjectAcceptanceResultEnum.QUALIFIED.equals(result)
                ? ProjectAcceptanceStatusEnum.QUALIFIED.getStatus()
                : ProjectAcceptanceStatusEnum.MIXED.getStatus();
        return ProjectAcceptanceRecordDO.builder()
                .id(id)
                .projectId(projectId)
                .status(status)
                .result(result.getResult())
                .qualifiedQty(new BigDecimal(qualifiedQty))
                .build();
    }

    private ProjectProductInboundItemDO inboundItem(Long acceptanceRecordId, String qty) {
        return ProjectProductInboundItemDO.builder()
                .acceptanceRecordId(acceptanceRecordId)
                .qty(new BigDecimal(qty))
                .build();
    }

    private void assertLifecycleTransition(ProjectMainStatusEnum targetStatus, String actionType, String actionName) {
        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> captor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService).transition(captor.capture());
        assertEquals(100L, captor.getValue().getProjectId());
        assertEquals(targetStatus.getStatus(), captor.getValue().getTargetStatus());
        assertEquals(actionType, captor.getValue().getActionType());
        assertEquals(actionName, captor.getValue().getActionName());
        assertEquals(actionName, captor.getValue().getReason());
        assertEquals(30L, captor.getValue().getOperatorUserId());
    }

}
