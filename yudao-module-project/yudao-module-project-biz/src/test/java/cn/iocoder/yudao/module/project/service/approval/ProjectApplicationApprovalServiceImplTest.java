package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectApplicationApprovalServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectApplicationApprovalServiceImpl projectApplicationApprovalService;

    @Mock
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Mock
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Mock
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Mock
    private ProjectMaterialRequisitionService projectMaterialRequisitionService;
    @Mock
    private ProjectCostLedgerService projectCostLedgerService;
    @Mock
    private ProjectStatsService projectStatsService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testApproveCostApply_successConfirmsCreatesLedgerAndRecalculatesStats() {
        String processInstanceId = "process-1";
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L)
                .projectId(20L)
                .applyNo("CA-001")
                .amount(new BigDecimal("1234567890123456.78"))
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .build();
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId))).thenReturn(costApply);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);

        projectApplicationApprovalService.approveCostApply(processInstanceId, 30L, "费用合理");

        ArgumentCaptor<ProjectCostApplyDO> updateCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        ArgumentCaptor<ProjectCostApplyDO> ledgerSourceCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectCostApplyMapper, projectCostLedgerService, projectStatsService,
                projectOperationLogService);
        order.verify(projectCostApplyMapper).updateById(updateCaptor.capture());
        order.verify(projectCostLedgerService).createFromCostApply(ledgerSourceCaptor.capture());
        order.verify(projectStatsService).recalculateAll(eq(20L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verify(projectCostApplyMapper, never()).selectByProcessInstanceId(any());
        assertEquals(10L, updateCaptor.getValue().getId());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), updateCaptor.getValue().getApprovalStatus());
        assertEquals(processInstanceId, updateCaptor.getValue().getProcessInstanceId());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), ledgerSourceCaptor.getValue().getApprovalStatus());
        assertEquals(0, new BigDecimal("1234567890123456.78")
                .compareTo(ledgerSourceCaptor.getValue().getAmount()));
        assertApprovalLog(logCaptor.getValue(), "project_cost_apply", "cost_apply_approve", 10L, 20L, 30L,
                "费用合理", null, "applyNo", "CA-001", ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                ProjectApprovalStatusEnum.CONFIRMED.getStatus());
    }

    @Test
    void testApproveCostApply_alreadyApprovedConvergesToConfirmed() {
        String processInstanceId = "process-1";
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L)
                .projectId(20L)
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus())
                .build();
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId))).thenReturn(costApply);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);

        projectApplicationApprovalService.approveCostApply(processInstanceId, 30L, null);

        ArgumentCaptor<ProjectCostApplyDO> updateCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), updateCaptor.getValue().getApprovalStatus());
        ArgumentCaptor<ProjectCostApplyDO> ledgerSourceCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostLedgerService).createFromCostApply(ledgerSourceCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), ledgerSourceCaptor.getValue().getApprovalStatus());
        verify(projectStatsService).recalculateAll(eq(20L));
    }

    @Test
    void testApproveCostApply_alreadyConfirmedReturnsWithoutSideEffects() {
        String processInstanceId = "process-1";
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L)
                .projectId(20L)
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                .build();
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId))).thenReturn(costApply);

        projectApplicationApprovalService.approveCostApply(processInstanceId, 30L, null);

        verify(projectCostApplyMapper).selectByProcessInstanceIdForUpdate(eq(processInstanceId));
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verifyNoInteractions(projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @Test
    void testApproveCostApply_rejectedStatusInvalid() {
        String processInstanceId = "process-1";
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectCostApplyDO.builder()
                .id(10L)
                .approvalStatus(ProjectApprovalStatusEnum.REJECTED.getStatus())
                .build());

        assertServiceException(() -> projectApplicationApprovalService.approveCostApply(processInstanceId, 30L,
                        null),
                COST_APPLY_STATUS_INVALID);
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verify(projectCostLedgerService, never()).createFromCostApply(any(ProjectCostApplyDO.class));
        verify(projectStatsService, never()).recalculateAll(any());
        verify(projectOperationLogService, never()).createOperationLog(any());
    }

    @Test
    void testApproveCostApply_notExists() {
        assertServiceException(() -> projectApplicationApprovalService.approveCostApply("process-404", 30L, null),
                COST_APPLY_NOT_EXISTS);
    }

    @Test
    void testApproveCostApply_operatorMissingFailsBeforeLookupAndSideEffects() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectApplicationApprovalService.approveCostApply("process-1", null, null));

        assertEquals("operatorUserId cannot be null", exception.getMessage());
        verifyNoInteractions(projectCostApplyMapper, projectCostLedgerService, projectStatsService,
                projectOperationLogService);
    }

    @Test
    void testApproveCostApply_originalReasonTooLongFailsBeforeLookupAndSideEffects() {
        String originalReason = String.join("", Collections.nCopies(501, "😀"));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectApplicationApprovalService.approveCostApply("process-1", 30L, originalReason));

        assertEquals("reason cannot exceed 500 characters", exception.getMessage());
        verifyNoInteractions(projectCostApplyMapper, projectCostLedgerService, projectStatsService,
                projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testApproveCostApply_updateNonSingleThrowsBeforeSideEffects(int actualRows) {
        String processInstanceId = "process-1";
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectCostApplyDO.builder()
                        .id(10L)
                        .projectId(20L)
                        .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                        .build());
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectApplicationApprovalService.approveCostApply(processInstanceId, 30L,
                "费用合理"), "approveCostApply.updateStatus", actualRows);

        verify(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));
        verifyNoInteractions(projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @Test
    void testApproveCostApply_ledgerFailureDoesNotCreateLog() {
        String processInstanceId = "process-1";
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L)
                .projectId(20L)
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .build();
        RuntimeException failure = new RuntimeException("ledger failed");
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId))).thenReturn(costApply);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        doThrow(failure).when(projectCostLedgerService).createFromCostApply(eq(costApply));

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> projectApplicationApprovalService.approveCostApply(processInstanceId, 30L, "费用合理"));

        assertSame(failure, actual);
        verifyNoInteractions(projectStatsService, projectOperationLogService);
    }

    @Test
    void testApproveCostApply_statsFailureDoesNotCreateLog() {
        String processInstanceId = "process-1";
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(10L)
                .projectId(20L)
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .build();
        RuntimeException failure = new RuntimeException("stats failed");
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId))).thenReturn(costApply);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        doThrow(failure).when(projectStatsService).recalculateAll(eq(20L));

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> projectApplicationApprovalService.approveCostApply(processInstanceId, 30L, "费用合理"));

        assertSame(failure, actual);
        verify(projectCostLedgerService).createFromCostApply(eq(costApply));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testRejectCostApply_successMarksRejectedOnly() {
        String processInstanceId = "process-1";
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectCostApplyDO.builder()
                .id(10L)
                .projectId(20L)
                .applyNo("CA-001")
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .build());
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);

        projectApplicationApprovalService.rejectCostApply(processInstanceId, 30L, "预算超限");

        ArgumentCaptor<ProjectCostApplyDO> updateCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectCostApplyMapper, projectOperationLogService);
        order.verify(projectCostApplyMapper).updateById(updateCaptor.capture());
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verify(projectCostApplyMapper, never()).selectByProcessInstanceId(any());
        assertEquals(10L, updateCaptor.getValue().getId());
        assertEquals(ProjectApprovalStatusEnum.REJECTED.getStatus(), updateCaptor.getValue().getApprovalStatus());
        assertEquals(processInstanceId, updateCaptor.getValue().getProcessInstanceId());
        assertApprovalLog(logCaptor.getValue(), "project_cost_apply", "cost_apply_reject", 10L, 20L, 30L,
                "预算超限", null, "applyNo", "CA-001", ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                ProjectApprovalStatusEnum.REJECTED.getStatus());
        verify(projectCostLedgerService, never()).createFromCostApply(any(ProjectCostApplyDO.class));
        verify(projectStatsService, never()).recalculateAll(any());
    }

    @Test
    void testRejectCostApply_alreadyRejectedIsIdempotent() {
        String processInstanceId = "process-1";
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectCostApplyDO.builder()
                .id(10L)
                .approvalStatus(ProjectApprovalStatusEnum.REJECTED.getStatus())
                .build());

        projectApplicationApprovalService.rejectCostApply(processInstanceId, 30L, "预算超限");

        verify(projectCostApplyMapper).selectByProcessInstanceIdForUpdate(eq(processInstanceId));
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verifyNoInteractions(projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @Test
    void testRejectCostApply_confirmedStatusInvalid() {
        String processInstanceId = "process-1";
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectCostApplyDO.builder()
                        .id(10L)
                        .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                        .build());

        assertServiceException(() -> projectApplicationApprovalService.rejectCostApply(processInstanceId, 30L,
                "预算超限"), COST_APPLY_STATUS_INVALID);

        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verifyNoInteractions(projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testRejectCostApply_updateNonSingleThrowsBeforeLog(int actualRows) {
        String processInstanceId = "process-1";
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectCostApplyDO.builder()
                        .id(10L)
                        .projectId(20L)
                        .processInstanceId(processInstanceId)
                        .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                        .build());
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectApplicationApprovalService.rejectCostApply(processInstanceId, 30L,
                "预算超限"), "rejectCostApply.updateStatus", actualRows);

        verify(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));
        verifyNoInteractions(projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @Test
    void testRejectCostApply_originalReason500EmojiCodePointsAllowed() {
        String processInstanceId = "process-1";
        String originalReason = String.join("", Collections.nCopies(500, "😀"));
        when(projectCostApplyMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectCostApplyDO.builder()
                        .id(10L)
                        .projectId(20L)
                        .processInstanceId(processInstanceId)
                        .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                        .build());
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);

        projectApplicationApprovalService.rejectCostApply(processInstanceId, 30L, originalReason);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertEquals(originalReason, logCaptor.getValue().getReason());
    }

    @Test
    void testRejectCostApply_operatorMissingFailsBeforeLookupAndSideEffects() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectApplicationApprovalService.rejectCostApply("process-1", null, "预算超限"));

        assertEquals("operatorUserId cannot be null", exception.getMessage());
        verifyNoInteractions(projectCostApplyMapper, projectCostLedgerService, projectStatsService,
                projectOperationLogService);
    }

    @Test
    void testRejectCostApply_blankReasonFailsBeforeLookupAndSideEffects() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectApplicationApprovalService.rejectCostApply("process-1", 30L, "  "));

        assertEquals("reason cannot be blank", exception.getMessage());
        verifyNoInteractions(projectCostApplyMapper, projectCostLedgerService, projectStatsService,
                projectOperationLogService);
    }

    @Test
    void testApproveMaterialRequisition_successDeductsStockCreatesLedgerAndRecalculatesStats() {
        String processInstanceId = "process-2";
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(30L)
                .projectId(20L)
                .requisitionNo("MR-001")
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .build();
        List<ProjectMaterialRequisitionItemDO> items = Collections.singletonList(
                ProjectMaterialRequisitionItemDO.builder().id(40L).requisitionId(30L).build());
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(30L))).thenReturn(items);

        projectApplicationApprovalService.approveMaterialRequisition(processInstanceId, 30L, "同意领料");

        ArgumentCaptor<ProjectMaterialRequisitionDO> ledgerSourceCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectMaterialRequisitionService, projectMaterialRequisitionItemMapper,
                projectCostLedgerService, projectStatsService, projectOperationLogService);
        order.verify(projectMaterialRequisitionService).approveMaterialRequisition(eq(30L));
        order.verify(projectMaterialRequisitionItemMapper).selectListByRequisitionId(eq(30L));
        order.verify(projectCostLedgerService).createFromMaterialRequisition(ledgerSourceCaptor.capture(), eq(items));
        order.verify(projectStatsService).recalculateAll(eq(20L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verify(projectMaterialRequisitionMapper, never()).selectByProcessInstanceId(any());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), ledgerSourceCaptor.getValue().getApprovalStatus());
        assertApprovalLog(logCaptor.getValue(), "project_material_requisition", "material_requisition_approve",
                30L, 20L, 30L, "同意领料", null, "requisitionNo", "MR-001",
                ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                ProjectApprovalStatusEnum.CONFIRMED.getStatus());
    }

    @Test
    void testApproveMaterialRequisition_alreadyApprovedConvergesToConfirmedAndRunsIdempotentEffects() {
        String processInstanceId = "process-2";
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(30L)
                .projectId(20L)
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus())
                .build();
        List<ProjectMaterialRequisitionItemDO> items = Collections.singletonList(
                ProjectMaterialRequisitionItemDO.builder().id(40L).requisitionId(30L).build());
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(requisition);
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionId(eq(30L))).thenReturn(items);

        projectApplicationApprovalService.approveMaterialRequisition(processInstanceId, 30L, null);

        verify(projectMaterialRequisitionService).approveMaterialRequisition(eq(30L));
        ArgumentCaptor<ProjectMaterialRequisitionDO> ledgerSourceCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(projectCostLedgerService).createFromMaterialRequisition(ledgerSourceCaptor.capture(), eq(items));
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), ledgerSourceCaptor.getValue().getApprovalStatus());
        verify(projectStatsService).recalculateAll(eq(20L));
    }

    @Test
    void testApproveMaterialRequisition_alreadyConfirmedReturnsWithoutSideEffects() {
        String processInstanceId = "process-2";
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(30L)
                .projectId(20L)
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                .build();
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(requisition);

        projectApplicationApprovalService.approveMaterialRequisition(processInstanceId, 30L, null);

        verify(projectMaterialRequisitionMapper).selectByProcessInstanceIdForUpdate(eq(processInstanceId));
        verifyNoInteractions(projectMaterialRequisitionItemMapper, projectMaterialRequisitionService,
                projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @Test
    void testApproveMaterialRequisition_rejectedStatusInvalid() {
        String processInstanceId = "process-2";
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(30L)
                        .approvalStatus(ProjectApprovalStatusEnum.REJECTED.getStatus())
                        .build());

        assertServiceException(() -> projectApplicationApprovalService.approveMaterialRequisition(processInstanceId,
                        30L, null),
                MATERIAL_REQUISITION_STATUS_INVALID);
        verify(projectMaterialRequisitionService, never()).approveMaterialRequisition(any());
        verify(projectCostLedgerService, never()).createFromMaterialRequisition(any(), any());
        verify(projectStatsService, never()).recalculateAll(any());
        verify(projectOperationLogService, never()).createOperationLog(any());
    }

    @Test
    void testApproveMaterialRequisition_notExists() {
        assertServiceException(() -> projectApplicationApprovalService.approveMaterialRequisition("process-404",
                        30L, null),
                MATERIAL_REQUISITION_NOT_EXISTS);
    }

    @Test
    void testApproveMaterialRequisition_operatorMissingFailsBeforeLookupAndSideEffects() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectApplicationApprovalService.approveMaterialRequisition("process-2", null, null));

        assertEquals("operatorUserId cannot be null", exception.getMessage());
        verifyNoInteractions(projectMaterialRequisitionMapper, projectMaterialRequisitionItemMapper,
                projectMaterialRequisitionService, projectCostLedgerService, projectStatsService,
                projectOperationLogService);
    }

    @Test
    void testApproveMaterialRequisition_domainServiceFailureDoesNotCreateLog() {
        String processInstanceId = "process-2";
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .id(30L)
                .projectId(20L)
                .processInstanceId(processInstanceId)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .build();
        RuntimeException failure = new RuntimeException("material approval failed");
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(requisition);
        doThrow(failure).when(projectMaterialRequisitionService).approveMaterialRequisition(eq(30L));

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> projectApplicationApprovalService.approveMaterialRequisition(processInstanceId, 30L,
                        "同意领料"));

        assertSame(failure, actual);
        verifyNoInteractions(projectMaterialRequisitionItemMapper, projectCostLedgerService,
                projectStatsService, projectOperationLogService);
    }

    @Test
    void testRejectMaterialRequisition_successMarksRejectedOnly() {
        String processInstanceId = "process-2";
        String businessReason = String.join("", Collections.nCopies(1000, "领"));
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(30L)
                        .projectId(20L)
                        .requisitionNo("MR-001")
                        .reason(businessReason)
                        .processInstanceId(processInstanceId)
                        .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                        .build());
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);

        projectApplicationApprovalService.rejectMaterialRequisition(processInstanceId, 30L, "用途不符");

        ArgumentCaptor<ProjectMaterialRequisitionDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectMaterialRequisitionMapper, projectOperationLogService);
        order.verify(projectMaterialRequisitionMapper).updateById(updateCaptor.capture());
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verify(projectMaterialRequisitionMapper, never()).selectByProcessInstanceId(any());
        assertEquals(30L, updateCaptor.getValue().getId());
        assertEquals(ProjectApprovalStatusEnum.REJECTED.getStatus(), updateCaptor.getValue().getApprovalStatus());
        assertEquals(processInstanceId, updateCaptor.getValue().getProcessInstanceId());
        assertApprovalLog(logCaptor.getValue(), "project_material_requisition", "material_requisition_reject",
                30L, 20L, 30L, "用途不符", null, "requisitionNo", "MR-001",
                ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                ProjectApprovalStatusEnum.REJECTED.getStatus());
        assertEquals(businessReason, logCaptor.getValue().getBeforeSnapshot().get("reason"));
        assertEquals(businessReason, logCaptor.getValue().getAfterSnapshot().get("reason"));
        verify(projectMaterialRequisitionService, never()).approveMaterialRequisition(any());
        verify(projectCostLedgerService, never()).createFromMaterialRequisition(any(), any());
        verify(projectStatsService, never()).recalculateAll(any());
    }

    @Test
    void testRejectMaterialRequisition_alreadyRejectedIsIdempotent() {
        String processInstanceId = "process-2";
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(30L)
                        .approvalStatus(ProjectApprovalStatusEnum.REJECTED.getStatus())
                        .build());

        projectApplicationApprovalService.rejectMaterialRequisition(processInstanceId, 30L, "用途不符");

        verify(projectMaterialRequisitionMapper).selectByProcessInstanceIdForUpdate(eq(processInstanceId));
        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(projectMaterialRequisitionItemMapper, projectMaterialRequisitionService,
                projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @Test
    void testRejectMaterialRequisition_confirmedStatusInvalid() {
        String processInstanceId = "process-2";
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(30L)
                        .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                        .build());

        assertServiceException(() -> projectApplicationApprovalService.rejectMaterialRequisition(processInstanceId,
                30L, "用途不符"), MATERIAL_REQUISITION_STATUS_INVALID);

        verify(projectMaterialRequisitionMapper, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(projectMaterialRequisitionItemMapper, projectMaterialRequisitionService,
                projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testRejectMaterialRequisition_updateNonSingleThrowsBeforeLog(int actualRows) {
        String processInstanceId = "process-2";
        when(projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(eq(processInstanceId)))
                .thenReturn(ProjectMaterialRequisitionDO.builder()
                        .id(30L)
                        .projectId(20L)
                        .processInstanceId(processInstanceId)
                        .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                        .build());
        when(projectMaterialRequisitionMapper.updateById(any(ProjectMaterialRequisitionDO.class)))
                .thenReturn(actualRows);

        assertPersistenceFailure(() -> projectApplicationApprovalService.rejectMaterialRequisition(processInstanceId,
                30L, "用途不符"), "rejectMaterialRequisition.updateStatus", actualRows);

        verify(projectMaterialRequisitionMapper).updateById(any(ProjectMaterialRequisitionDO.class));
        verifyNoInteractions(projectMaterialRequisitionItemMapper, projectMaterialRequisitionService,
                projectCostLedgerService, projectStatsService, projectOperationLogService);
    }

    @Test
    void testRejectMaterialRequisition_operatorMissingFailsBeforeLookupAndSideEffects() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectApplicationApprovalService.rejectMaterialRequisition("process-2", null, "用途不符"));

        assertEquals("operatorUserId cannot be null", exception.getMessage());
        verifyNoInteractions(projectMaterialRequisitionMapper, projectMaterialRequisitionItemMapper,
                projectMaterialRequisitionService, projectCostLedgerService, projectStatsService,
                projectOperationLogService);
    }

    @Test
    void testRejectMaterialRequisition_blankReasonFailsBeforeLookupAndSideEffects() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> projectApplicationApprovalService.rejectMaterialRequisition("process-2", 30L, "\t"));

        assertEquals("reason cannot be blank", exception.getMessage());
        verifyNoInteractions(projectMaterialRequisitionMapper, projectMaterialRequisitionItemMapper,
                projectMaterialRequisitionService, projectCostLedgerService, projectStatsService,
                projectOperationLogService);
    }

    private void assertPersistenceFailure(Runnable action, String operation, int actualRows) {
        IllegalStateException failure = assertThrows(IllegalStateException.class, action::run);
        assertEquals("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=1", failure.getMessage());
    }

    private void assertApprovalLog(ProjectOperationLogCreateReqDTO log, String objectCode, String actionType,
            Long bizId, Long projectId, Long operatorUserId, String reason, String remark, String businessNoKey,
            String businessNo, String beforeStatus, String afterStatus) {
        assertEquals(objectCode, log.getObjectCode());
        assertEquals(actionType, log.getActionType());
        assertEquals(bizId, log.getBizId());
        assertEquals(projectId, log.getProjectId());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertEquals(reason, log.getReason());
        assertEquals(remark, log.getRemark());
        assertEquals(bizId, log.getBeforeSnapshot().get("id"));
        assertEquals(bizId, log.getAfterSnapshot().get("id"));
        assertEquals(projectId, log.getBeforeSnapshot().get("projectId"));
        assertEquals(projectId, log.getAfterSnapshot().get("projectId"));
        assertEquals(businessNo, log.getBeforeSnapshot().get(businessNoKey));
        assertEquals(businessNo, log.getAfterSnapshot().get(businessNoKey));
        assertEquals(beforeStatus, log.getBeforeSnapshot().get("approvalStatus"));
        assertEquals(afterStatus, log.getAfterSnapshot().get("approvalStatus"));
    }

}
