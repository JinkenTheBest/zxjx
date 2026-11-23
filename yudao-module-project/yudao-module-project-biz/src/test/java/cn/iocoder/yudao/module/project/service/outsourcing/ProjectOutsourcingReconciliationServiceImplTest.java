package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueLotFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptServiceFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOutputCostAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationChargeMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationLossMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostReqDTO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostResultDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectOutsourcingReconciliationServiceImplTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 920078L;
    private static final Long RECONCILIATION_ID = 100L;
    private static final Long ORDER_ID = 200L;
    private static final Long PROJECT_ID = 300L;
    private static final Long INPUT_ITEM_ID = 401L;
    private static final Long OUTPUT_ITEM_ID = 402L;
    private static final Long LOSS_ID = 500L;
    private static final Long FIFO_SOURCE_LEDGER_ID = 600L;
    private static final Long LOSS_OUT_LEDGER_ID = 700L;
    private static final Long OPERATOR_ID = 800L;

    @InjectMocks
    private ProjectOutsourcingReconciliationServiceImpl service;
    @Mock private ProjectOutsourcingReconciliationMapper reconciliationMapper;
    @Mock private ProjectOutsourcingReconciliationChargeMapper chargeMapper;
    @Mock private ProjectOutsourcingReconciliationLossMapper lossMapper;
    @Mock private ProjectOutsourcingReconciliationCancelSnapshotMapper cancelSnapshotMapper;
    @Mock private ProjectOutsourcingOrderMapper orderMapper;
    @Mock private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Mock private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Mock private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Mock private ProjectOutsourcingOutputCostAllocationMapper outputCostAllocationMapper;
    @Mock private ProjectOutsourcingVirtualOutflowAllocationMapper virtualAllocationMapper;
    @Mock private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Mock private ProjectOutsourcingReconciliationDedupCoordinator dedupCoordinator;
    @Mock private ProjectOutsourcingReconciliationPostingPlanner postingPlanner;
    @Mock private ProjectOutsourcingAllocationService allocationService;
    @Mock private ProjectStockBatchPostingService stockPostingService;
    @Mock private ProjectStockLedgerMapper stockLedgerMapper;
    @Mock private ProjectCostLedgerPostingService costPostingService;
    @Mock private ProjectCostLedgerMapper costLedgerMapper;
    @Mock private ProjectOperationLogMapper operationLogMapper;
    @Mock private ProjectOutsourcingStatePolicy statePolicy;
    @Mock private ProjectOutsourcingRequestHasher requestHasher;
    @Mock private ProjectOperationLogService operationLogService;
    @Spy private ProjectOutsourcingSettlementCalculator calculator =
            new ProjectOutsourcingSettlementCalculator();
    @Spy private ProjectOutsourcingReconciliationPolicy reconciliationPolicy =
            new ProjectOutsourcingReconciliationPolicy();
    @Spy private ProjectOutsourcingReconciliationSnapshotAssembler snapshotAssembler =
            new ProjectOutsourcingReconciliationSnapshotAssembler();

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        lenient().when(requestHasher.hash(any())).thenReturn("stable-hash");
        lenient().when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingCommandDedupDO.class).setId(900L);
            return 1;
        });
        lenient().when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(1);
        ProjectOutsourcingCommandDedupDO pending = ProjectOutsourcingCommandDedupDO.builder()
                .id(900L).status("PENDING").build();
        lenient().when(dedupCoordinator.beginAction(any(), any(), any(), any(), any())).thenReturn(pending);
        lenient().when(dedupCoordinator.beginCreate(any(), any())).thenReturn(pending);
        lenient().when(dedupCoordinator.beginUpdate(any(), any())).thenReturn(pending);
        lenient().when(dedupCoordinator.isCompleted(any())).thenReturn(false);
        lenient().when(orderMapper.selectById(ORDER_ID)).thenReturn(order("PARTIALLY_RECEIVED"));
        lenient().when(postingPlanner.prepare(any(), any(), anyList(), anyList(), anyList(), any(), any(), anyList(), any()))
                .thenAnswer(invocation -> new ProjectOutsourcingReconciliationPostingPlanner(
                        allocationService, calculator).prepare(
                        invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
                        invocation.getArgument(3), invocation.getArgument(4), invocation.getArgument(5),
                        invocation.getArgument(6), invocation.getArgument(7), invocation.getArgument(8)));
        ReflectionTestUtils.setField(service, "ledgerCoordinator",
                new ProjectOutsourcingReconciliationLedgerCoordinator(stockPostingService, stockLedgerMapper,
                        costPostingService, costLedgerMapper, allocationService));
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void confirm_freezesFifoSourceButUsesDistinctLossOutLedgerAndPostsThreeCostTypes() {
        arrangeConfirm();

        service.confirmReconciliation(RECONCILIATION_ID, action("confirm-recon"), OPERATOR_ID);

        ArgumentCaptor<ProjectOutsourcingVirtualOutflowAllocationDO> allocation =
                ArgumentCaptor.forClass(ProjectOutsourcingVirtualOutflowAllocationDO.class);
        verify(virtualAllocationMapper).insert(allocation.capture());
        assertEquals(FIFO_SOURCE_LEDGER_ID, allocation.getValue().getSourceStockLedgerId());
        assertEquals(LOSS_ID, allocation.getValue().getOutflowItemId());

        ArgumentCaptor<ProjectStockBatchPostReqDTO> stockBatch =
                ArgumentCaptor.forClass(ProjectStockBatchPostReqDTO.class);
        verify(stockPostingService).postBatch(stockBatch.capture());
        assertEquals("OSRC:100:500:LOSS:P",
                stockBatch.getValue().getMutations().get(0).getIdempotencyKey());
        assertEquals(null, stockBatch.getValue().getMutations().get(0).getReverseSourceLedgerId());

        ArgumentCaptor<ProjectCostLedgerPostReqDTO> costs =
                ArgumentCaptor.forClass(ProjectCostLedgerPostReqDTO.class);
        verify(costPostingService, org.mockito.Mockito.times(3)).post(costs.capture());
        assertEquals(Arrays.asList("outsourcing_service", "outsourcing_loss", "outsourcing_adjustment"),
                Arrays.asList(costs.getAllValues().get(0).getCostType(), costs.getAllValues().get(1).getCostType(),
                        costs.getAllValues().get(2).getCostType()));
        verify(reconciliationMapper).markConfirmed(eq(RECONCILIATION_ID), any(), any(), any(), any(), any(),
                any(), eq("confirm-recon"), eq(OPERATOR_ID), any());
        ArgumentCaptor<cn.iocoder.yudao.module.project.dal.dataobject.outsourcing
                .ProjectOutsourcingReconciliationCancelSnapshotDO> snapshot = ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.project.dal.dataobject.outsourcing
                        .ProjectOutsourcingReconciliationCancelSnapshotDO.class);
        verify(cancelSnapshotMapper).insert(snapshot.capture());
        assertEquals(OUTPUT_ITEM_ID, snapshot.getValue().getOrderItemId());
        assertEquals(TENANT_ID, snapshot.getValue().getTenantId());
        assertEquals(0, BigDecimal.ONE.compareTo(snapshot.getValue().getCancelledQuantityDelta()));
        verify(orderItemMapper).applyCancelledQuantity(
                OUTPUT_ITEM_ID, BigDecimal.ZERO, new BigDecimal("1.0000"));
    }

    @Test
    void getDetail_returnsNullForInvisibleReconciliation() {
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(null);

        assertNull(service.getReconciliationDetail(RECONCILIATION_ID));
    }

    @Test
    void create_rejectsInvisibleOrderBeforeStartingDedup() {
        when(orderMapper.selectById(ORDER_ID)).thenReturn(null);

        assertServiceException(() -> service.createReconciliation(
                createRequest("hidden-create"), OPERATOR_ID), OUTSOURCING_ORDER_NOT_EXISTS);

        verify(orderMapper).selectById(ORDER_ID);
        verifyNoInteractions(dedupCoordinator);
    }

    @Test
    void update_rejectsInvisibleReconciliationBeforeStartingDedup() {
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(null);

        assertServiceException(() -> service.updateReconciliation(
                updateRequest("hidden-update"), OPERATOR_ID), OUTSOURCING_RECONCILIATION_NOT_EXISTS);

        verify(reconciliationMapper).selectVisibleById(RECONCILIATION_ID);
        verifyNoInteractions(dedupCoordinator);
    }

    @Test
    void delete_rejectsInvisibleReconciliationBeforeStartingDedup() {
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(null);
        when(reconciliationMapper.selectVisibleByIdIncludingDeleted(RECONCILIATION_ID)).thenReturn(null);

        assertServiceException(() -> service.deleteReconciliation(
                RECONCILIATION_ID, action("hidden-delete"), OPERATOR_ID),
                OUTSOURCING_RECONCILIATION_NOT_EXISTS);

        verify(reconciliationMapper).selectVisibleById(RECONCILIATION_ID);
        verify(reconciliationMapper).selectVisibleByIdIncludingDeleted(RECONCILIATION_ID);
        verifyNoInteractions(dedupCoordinator);
    }

    @Test
    void delete_succeededReplayUsesVisibleDeletedRowAndDifferentPayloadStillConflicts() {
        ProjectOutsourcingReconciliationDO deleted = reconciliation("DRAFT");
        ProjectOutsourcingCommandDedupDO succeeded = ProjectOutsourcingCommandDedupDO.builder()
                .id(900L).status("SUCCEEDED").resultId(RECONCILIATION_ID).build();
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(null);
        when(reconciliationMapper.selectVisibleByIdIncludingDeleted(RECONCILIATION_ID)).thenReturn(deleted);
        when(dedupCoordinator.beginAction(eq(RECONCILIATION_ID), any(), eq(OPERATOR_ID),
                eq("DELETE_RECONCILIATION"), eq("DELETED"))).thenReturn(succeeded);
        when(dedupCoordinator.isCompleted(succeeded)).thenReturn(true);

        service.deleteReconciliation(RECONCILIATION_ID, action("delete-replay"), OPERATOR_ID);

        verify(reconciliationMapper).selectVisibleByIdIncludingDeleted(RECONCILIATION_ID);
        verify(reconciliationMapper, never()).selectByIdForUpdate(RECONCILIATION_ID);

        when(dedupCoordinator.beginAction(eq(RECONCILIATION_ID), any(), eq(OPERATOR_ID),
                eq("DELETE_RECONCILIATION"), eq("DELETED")))
                .thenThrow(exception(OUTSOURCING_IDEMPOTENCY_CONFLICT));
        assertServiceException(() -> service.deleteReconciliation(
                RECONCILIATION_ID, action("delete-replay"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);
    }

    @Test
    void confirm_rejectsInvisibleReconciliationBeforeStartingDedup() {
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(null);

        assertServiceException(() -> service.confirmReconciliation(
                RECONCILIATION_ID, action("hidden-confirm"), OPERATOR_ID),
                OUTSOURCING_RECONCILIATION_NOT_EXISTS);

        verify(reconciliationMapper).selectVisibleById(RECONCILIATION_ID);
        verifyNoInteractions(dedupCoordinator);
    }

    @Test
    void reverse_rejectsInvisibleReconciliationBeforeStartingDedup() {
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(null);

        assertServiceException(() -> service.reverseReconciliation(
                RECONCILIATION_ID, action("hidden-reverse"), OPERATOR_ID),
                OUTSOURCING_RECONCILIATION_NOT_EXISTS);

        verify(reconciliationMapper).selectVisibleById(RECONCILIATION_ID);
        verifyNoInteractions(dedupCoordinator);
    }

    @Test
    void getDetail_returnsScopedInputLedgerAndOperationFacts() {
        ProjectOutsourcingReconciliationDO reconciliation = reconciliation("CONFIRMED");
        ProjectOutsourcingOrderDO order = order("RECONCILED");
        order.setOrderType("PROCESSING");
        ProjectOutsourcingReconciliationLossDO loss = loss("COMPANY");
        ProjectOutsourcingIssueItemDO issueItem = ProjectOutsourcingIssueItemDO.builder()
                .orderItemId(INPUT_ITEM_ID).quantity(new BigDecimal("10.0000")).build();
        List<ProjectOutsourcingReceiptItemDO> receiptItems = Arrays.asList(
                ProjectOutsourcingReceiptItemDO.builder().orderItemId(INPUT_ITEM_ID)
                        .itemType("INPUT_CONSUMPTION").quantity(new BigDecimal("6.0000")).build(),
                ProjectOutsourcingReceiptItemDO.builder().orderItemId(INPUT_ITEM_ID)
                        .itemType("UNUSED_INPUT_RETURN").quantity(new BigDecimal("1.0000")).build());
        ProjectOutsourcingVirtualOutflowAllocationDO allocation =
                ProjectOutsourcingVirtualOutflowAllocationDO.builder().id(901L)
                        .outflowId(RECONCILIATION_ID).outflowItemId(LOSS_ID)
                        .sourceIssueItemId(902L).sourceStockLedgerId(FIFO_SOURCE_LEDGER_ID)
                        .quantity(BigDecimal.ONE).build();
        ProjectStockLedgerDO stockLedger = ProjectStockLedgerDO.builder().id(LOSS_OUT_LEDGER_ID)
                .bizType("OUTSOURCING_RECONCILIATION").bizId(RECONCILIATION_ID).build();
        ProjectCostLedgerDO costLedger = ProjectCostLedgerDO.builder().id(903L)
                .sourceType("outsourcing_reconciliation").sourceId(RECONCILIATION_ID).build();
        ProjectOperationLogDO operationLog = ProjectOperationLogDO.builder().id(904L)
                .objectCode("project_outsourcing_reconciliation").bizId(RECONCILIATION_ID)
                .actionName("Confirm outsourcing reconciliation").operatorUserId(OPERATOR_ID).build();
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(reconciliation);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order);
        when(orderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(orderItems());
        when(issueItemMapper.selectConfirmedItemsByOrderItemIds(Collections.singletonList(INPUT_ITEM_ID)))
                .thenReturn(Collections.singletonList(issueItem));
        when(receiptItemMapper.selectConfirmedItemsByOrderItemIds(
                Arrays.asList(INPUT_ITEM_ID, OUTPUT_ITEM_ID))).thenReturn(receiptItems);
        when(chargeMapper.selectListByReconciliationId(RECONCILIATION_ID)).thenReturn(Collections.emptyList());
        when(lossMapper.selectListByReconciliationId(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(loss));
        when(cancelSnapshotMapper.selectListByReconciliationId(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(virtualAllocationMapper.selectListByOutflow("OUTSOURCING_RECONCILIATION", RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(allocation));
        when(stockLedgerMapper.selectListByBiz("OUTSOURCING_RECONCILIATION", RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(stockLedger));
        when(costLedgerMapper.selectListBySource("outsourcing_reconciliation", RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(costLedger));
        when(operationLogMapper.selectListByObjectCodeAndBizId(
                "project_outsourcing_reconciliation", RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(operationLog));

        ProjectOutsourcingReconciliationDetailDTO detail =
                service.getReconciliationDetail(RECONCILIATION_ID);

        assertSame(reconciliation, detail.getReconciliation());
        assertEquals("PROCESSING", detail.getOrderType());
        assertEquals(1, detail.getInputQuantityFacts().size());
        ProjectOutsourcingReconciliationDetailDTO.InputQuantityFact inputFact =
                detail.getInputQuantityFacts().get(0);
        assertEquals(INPUT_ITEM_ID, inputFact.getOrderItemId());
        assertEquals(0, new BigDecimal("10.0000").compareTo(inputFact.getNetIssuedQuantity()));
        assertEquals(0, new BigDecimal("6.0000").compareTo(inputFact.getNetConsumedQuantity()));
        assertEquals(0, new BigDecimal("1.0000").compareTo(inputFact.getNetUnusedReturnQuantity()));
        assertEquals(0, BigDecimal.ZERO.compareTo(inputFact.getNetRepairedReturnQuantity()));
        assertEquals(0, BigDecimal.ONE.compareTo(inputFact.getCompanyLossQuantity()));
        assertEquals(0, BigDecimal.ZERO.compareTo(inputFact.getVendorLossQuantity()));
        assertEquals(Collections.singletonList(loss), detail.getLosses());
        assertEquals(Collections.singletonList(allocation), detail.getLossAllocations());
        assertEquals(Collections.singletonList(stockLedger), detail.getStockLedgers());
        assertEquals(Collections.singletonList(costLedger), detail.getCostLedgers());
        assertEquals(Collections.singletonList(operationLog), detail.getOperationLogs());
    }

    @Test
    void create_operationLogAfterSnapshotContainsPersistedDraftChildren() {
        ProjectOutsourcingReconciliationCreateDTO request = createRequest("create-audit");
        request.setLosses(Collections.singletonList(ProjectOutsourcingReconciliationLossDTO.builder()
                .orderItemId(INPUT_ITEM_ID).quantity(BigDecimal.ONE).responsibility("COMPANY")
                .reason("loss").build()));
        request.setAdjustmentAmount(new BigDecimal("5.00"));
        request.setAdjustmentReason("adjustment reason");
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("IN_PROGRESS"));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        when(reconciliationMapper.insert(any(ProjectOutsourcingReconciliationDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingReconciliationDO.class).setId(RECONCILIATION_ID);
            return 1;
        });
        when(lossMapper.insert(any(ProjectOutsourcingReconciliationLossDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingReconciliationLossDO.class).setId(LOSS_ID);
            return 1;
        });
        when(chargeMapper.insert(any(ProjectOutsourcingReconciliationChargeDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingReconciliationChargeDO.class).setId(510L);
            return 1;
        });
        when(lossMapper.selectListByReconciliationId(RECONCILIATION_ID)).thenReturn(Collections.singletonList(
                ProjectOutsourcingReconciliationLossDO.builder().id(LOSS_ID)
                        .reconciliationId(RECONCILIATION_ID).build()));
        when(chargeMapper.selectListByReconciliationId(RECONCILIATION_ID)).thenReturn(Collections.singletonList(
                ProjectOutsourcingReconciliationChargeDO.builder().id(510L)
                        .reconciliationId(RECONCILIATION_ID).build()));
        when(cancelSnapshotMapper.selectListByReconciliationId(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());

        service.createReconciliation(request, OPERATOR_ID);

        ProjectOperationLogCreateReqDTO log = captureOnlyOperationLog();
        assertEquals(1, snapshotFacts(log.getAfterSnapshot(), "losses").size());
        assertEquals(1, snapshotFacts(log.getAfterSnapshot(), "charges").size());
        assertEquals(0, snapshotFacts(log.getAfterSnapshot(), "cancellationSnapshots").size());
        assertEquals(LOSS_ID, snapshotFacts(log.getAfterSnapshot(), "losses").get(0).get("id"));
    }

    @Test
    void update_operationLogSnapshotsContainOldAndNewDraftChildren() {
        ProjectOutsourcingReconciliationDO draft = reconciliation("DRAFT");
        ProjectOutsourcingReconciliationLossDO oldLoss = loss("COMPANY");
        ProjectOutsourcingReconciliationChargeDO oldCharge = ProjectOutsourcingReconciliationChargeDO.builder()
                .id(510L).reconciliationId(RECONCILIATION_ID).chargeType("OTHER_ADJUSTMENT")
                .grossAmount(BigDecimal.ONE).netAmount(BigDecimal.ONE).taxAmount(BigDecimal.ZERO).build();
        ProjectOutsourcingReconciliationUpdateDTO request = updateRequest("update-audit");
        request.setLosses(Collections.singletonList(ProjectOutsourcingReconciliationLossDTO.builder()
                .orderItemId(INPUT_ITEM_ID).quantity(new BigDecimal("2.0000")).responsibility("VENDOR")
                .reason("new loss").build()));
        request.setAdjustmentAmount(new BigDecimal("2.00"));
        request.setAdjustmentReason("new adjustment");
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("IN_PROGRESS"));
        when(reconciliationMapper.selectByIdForUpdate(RECONCILIATION_ID)).thenReturn(draft);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        when(chargeMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(oldCharge));
        when(lossMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(oldLoss));
        when(cancelSnapshotMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(reconciliationMapper.updateById(draft)).thenReturn(1);
        when(chargeMapper.deleteByReconciliationId(RECONCILIATION_ID)).thenReturn(1);
        when(lossMapper.deleteByReconciliationId(RECONCILIATION_ID)).thenReturn(1);
        when(lossMapper.insert(any(ProjectOutsourcingReconciliationLossDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingReconciliationLossDO.class).setId(520L);
            return 1;
        });
        when(chargeMapper.insert(any(ProjectOutsourcingReconciliationChargeDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingReconciliationChargeDO.class).setId(521L);
            return 1;
        });
        when(lossMapper.selectListByReconciliationId(RECONCILIATION_ID)).thenReturn(Collections.singletonList(
                ProjectOutsourcingReconciliationLossDO.builder().id(520L)
                        .reconciliationId(RECONCILIATION_ID).build()));
        when(chargeMapper.selectListByReconciliationId(RECONCILIATION_ID)).thenReturn(Collections.singletonList(
                ProjectOutsourcingReconciliationChargeDO.builder().id(521L)
                        .reconciliationId(RECONCILIATION_ID).build()));
        when(cancelSnapshotMapper.selectListByReconciliationId(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());

        service.updateReconciliation(request, OPERATOR_ID);

        ProjectOperationLogCreateReqDTO log = captureOnlyOperationLog();
        assertEquals(LOSS_ID, snapshotFacts(log.getBeforeSnapshot(), "losses").get(0).get("id"));
        assertEquals(510L, snapshotFacts(log.getBeforeSnapshot(), "charges").get(0).get("id"));
        assertEquals(520L, snapshotFacts(log.getAfterSnapshot(), "losses").get(0).get("id"));
        assertEquals(521L, snapshotFacts(log.getAfterSnapshot(), "charges").get(0).get("id"));
    }

    @Test
    void delete_operationLogBeforeSnapshotContainsDeletedDraftChildren() {
        ProjectOutsourcingReconciliationDO draft = reconciliation("DRAFT");
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("IN_PROGRESS"));
        when(reconciliationMapper.selectByIdForUpdate(RECONCILIATION_ID)).thenReturn(draft);
        when(chargeMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(ProjectOutsourcingReconciliationChargeDO.builder()
                        .id(510L).reconciliationId(RECONCILIATION_ID).build()));
        when(lossMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(loss("COMPANY")));
        when(cancelSnapshotMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(chargeMapper.deleteByReconciliationId(RECONCILIATION_ID)).thenReturn(1);
        when(lossMapper.deleteByReconciliationId(RECONCILIATION_ID)).thenReturn(1);
        when(reconciliationMapper.softDeleteDraftAndReleaseSlot(RECONCILIATION_ID, OPERATOR_ID)).thenReturn(1);

        service.deleteReconciliation(RECONCILIATION_ID, action("delete-audit"), OPERATOR_ID);

        ProjectOperationLogCreateReqDTO log = captureOnlyOperationLog();
        assertEquals(1, snapshotFacts(log.getBeforeSnapshot(), "losses").size());
        assertEquals(1, snapshotFacts(log.getBeforeSnapshot(), "charges").size());
        assertEquals(Collections.emptyMap(), log.getAfterSnapshot());
    }

    @Test
    void confirm_operationLogSnapshotsContainPersistedChildFacts() {
        arrangeConfirm();

        service.confirmReconciliation(RECONCILIATION_ID, action("confirm-audit"), OPERATOR_ID);

        ProjectOperationLogCreateReqDTO log = captureOnlyOperationLog();
        assertEquals(1, snapshotFacts(log.getBeforeSnapshot(), "losses").size());
        assertEquals(1, snapshotFacts(log.getBeforeSnapshot(), "charges").size());
        assertEquals(0, snapshotFacts(log.getBeforeSnapshot(), "cancellationSnapshots").size());
        assertEquals(new BigDecimal("10.00"),
                snapshotFacts(log.getAfterSnapshot(), "losses").get(0).get("unitCost"));
        assertEquals(2, snapshotFacts(log.getAfterSnapshot(), "charges").size());
        assertEquals(1, snapshotFacts(log.getAfterSnapshot(), "cancellationSnapshots").size());
    }

    @Test
    void reverse_locksLossOutByDeterministicKeyAndLinksExactOppositeCosts() {
        ProjectOutsourcingReconciliationDO reconciliation = reconciliation("CONFIRMED");
        reconciliation.setServiceGrossAmount(new BigDecimal("0.00"));
        reconciliation.setServiceNetAmount(new BigDecimal("0.00"));
        reconciliation.setServiceTaxAmount(new BigDecimal("0.00"));
        reconciliation.setCompanyLossCost(new BigDecimal("10.00"));
        reconciliation.setAdjustmentAmount(new BigDecimal("0.00"));
        reconciliation.setPayableAmount(new BigDecimal("0.00"));
        ProjectOutsourcingReconciliationLossDO loss = loss("COMPANY");
        loss.setUnitCost(new BigDecimal("10.00"));
        loss.setAmount(new BigDecimal("10.00"));
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(reconciliation);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RECONCILED"));
        when(reconciliationMapper.selectByIdForUpdate(RECONCILIATION_ID)).thenReturn(reconciliation);
        when(reconciliationMapper.isLatestConfirmedReconciliationForUpdate(ORDER_ID, RECONCILIATION_ID))
                .thenReturn(true);
        when(lossMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(loss));
        when(chargeMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(cancelSnapshotMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(cancellationSnapshot()));
        when(orderItemMapper.restoreCancelledQuantity(OUTPUT_ITEM_ID, BigDecimal.ONE, BigDecimal.ZERO))
                .thenReturn(1);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        when(virtualAllocationMapper.selectListByOutflowForUpdate(
                "OUTSOURCING_RECONCILIATION", RECONCILIATION_ID)).thenReturn(Collections.singletonList(
                        ProjectOutsourcingVirtualOutflowAllocationDO.builder().id(720L)
                                .outflowType("OUTSOURCING_RECONCILIATION").outflowId(RECONCILIATION_ID)
                                .outflowItemId(LOSS_ID).sourceIssueItemId(501L)
                                .sourceStockLedgerId(FIFO_SOURCE_LEDGER_ID).quantity(new BigDecimal("1.0000"))
                                .unitCost(new BigDecimal("10.00")).amount(new BigDecimal("10.00")).build()));
        when(allocationService.buildReversalAllocations(anyList())).thenReturn(Collections.emptyList());
        when(stockLedgerMapper.selectByIdempotencyKey("OSRC:100:500:LOSS:P"))
                .thenReturn(ProjectStockLedgerDO.builder().id(LOSS_OUT_LEDGER_ID).bizType("OUTSOURCING_RECONCILIATION")
                        .bizId(RECONCILIATION_ID).bizItemId(null).materialId(601L).projectId(PROJECT_ID)
                        .warehouseCode("outsourcing:901").direction("out")
                        .changeQty(new BigDecimal("-1.0000")).unitPrice(new BigDecimal("10.00"))
                        .amount(new BigDecimal("10.00")).build());
        Map<String, Long> reverseIds = new LinkedHashMap<>();
        reverseIds.put("OSRC:100:500:LOSS:R", 701L);
        when(stockPostingService.postBatch(any())).thenReturn(ProjectStockBatchPostResultDTO.builder()
                .requestId("reverse-recon").ledgerIdByIdempotencyKey(reverseIds).build());
        when(reconciliationMapper.markReversed(eq(RECONCILIATION_ID), eq("reverse-recon"), eq(OPERATOR_ID),
                any(), any())).thenReturn(1);
        when(orderMapper.updateStatus(ORDER_ID, "RECONCILED", "PARTIALLY_RECEIVED")).thenReturn(1);
        when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.singletonMap(OUTPUT_ITEM_ID, BigDecimal.ONE));
        lenient().when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.singletonList(issueLot()));
        when(costLedgerMapper.selectByIdempotencyKey("OSRC-COST:100:outsourcing_loss:P"))
                .thenReturn(ProjectCostLedgerDO.builder().id(710L).projectId(PROJECT_ID)
                        .sourceType("outsourcing_reconciliation").sourceId(RECONCILIATION_ID)
                        .costType("outsourcing_loss").amount(new BigDecimal("10.00")).build());
        when(costLedgerMapper.selectByIdForUpdate(710L)).thenAnswer(invocation ->
                ProjectCostLedgerDO.builder().id(710L).projectId(PROJECT_ID)
                        .sourceType("outsourcing_reconciliation").sourceId(RECONCILIATION_ID)
                        .costType("outsourcing_loss").amount(new BigDecimal("10.00")).build());
        when(costPostingService.post(any())).thenReturn(711L);

        service.reverseReconciliation(RECONCILIATION_ID, action("reverse-recon"), OPERATOR_ID);

        ArgumentCaptor<ProjectStockBatchPostReqDTO> batch =
                ArgumentCaptor.forClass(ProjectStockBatchPostReqDTO.class);
        verify(stockPostingService).postBatch(batch.capture());
        assertEquals(LOSS_OUT_LEDGER_ID,
                batch.getValue().getMutations().get(0).getReverseSourceLedgerId());
        verify(stockLedgerMapper, never()).selectByIdForUpdate(FIFO_SOURCE_LEDGER_ID);

        ArgumentCaptor<ProjectCostLedgerPostReqDTO> reverseCost =
                ArgumentCaptor.forClass(ProjectCostLedgerPostReqDTO.class);
        verify(costPostingService).post(reverseCost.capture());
        assertEquals(710L, reverseCost.getValue().getReverseSourceId());
        assertEquals(0, new BigDecimal("-10.00").compareTo(reverseCost.getValue().getAmount()));
        org.mockito.InOrder locks = inOrder(stockPostingService, costLedgerMapper);
        locks.verify(stockPostingService).postBatch(any());
        locks.verify(costLedgerMapper).selectByIdForUpdate(710L);
        verify(orderItemMapper).restoreCancelledQuantity(OUTPUT_ITEM_ID, BigDecimal.ONE, BigDecimal.ZERO);
        assertEquals(null, reconciliation.getActiveSlot());
        ProjectOperationLogCreateReqDTO log = captureOnlyOperationLog();
        assertEquals(1, snapshotFacts(log.getBeforeSnapshot(), "losses").size());
        assertEquals(1, snapshotFacts(log.getAfterSnapshot(), "losses").size());
        assertEquals(1, snapshotFacts(log.getAfterSnapshot(), "cancellationSnapshots").size());
        assertEquals(null, log.getAfterSnapshot().get("activeSlot"));
    }

    @Test
    void postingPlanner_repairedReturnUsesOutputReceiptQuantityAndValidatesInputPair() {
        ProjectOutsourcingReconciliationPostingPlanner planner =
                new ProjectOutsourcingReconciliationPostingPlanner(allocationService, calculator);
        ProjectOutsourcingOrderItemDO input = ProjectOutsourcingOrderItemDO.builder()
                .id(INPUT_ITEM_ID).itemRole("INPUT").materialId(601L)
                .plannedQuantity(new BigDecimal("3.0000")).cancelledQuantity(BigDecimal.ZERO)
                .settlementBasis("REPAIRED_RETURN").settlementQuantity(new BigDecimal("3.0000"))
                .taxIncludedUnitPrice(new BigDecimal("10.00")).taxRate(BigDecimal.ZERO).build();
        ProjectOutsourcingOrderItemDO output = ProjectOutsourcingOrderItemDO.builder()
                .id(OUTPUT_ITEM_ID).itemRole("OUTPUT").returnOfItemId(INPUT_ITEM_ID).materialId(601L)
                .plannedQuantity(new BigDecimal("3.0000")).cancelledQuantity(BigDecimal.ZERO)
                .settlementBasis("FIXED").settlementQuantity(new BigDecimal("3.0000"))
                .taxIncludedUnitPrice(BigDecimal.ZERO).taxRate(BigDecimal.ZERO).build();

        ProjectOutsourcingReconciliationPostingPlanner.Plan plan = planner.prepare(
                reconciliation("DRAFT"), order("PARTIALLY_RECEIVED"), Arrays.asList(input, output),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(),
                Collections.singletonMap(OUTPUT_ITEM_ID, new BigDecimal("2.0000")),
                Collections.emptyList(), "adjustment reason");

        long repairedCharges = plan.getCharges().stream()
                .filter(charge -> INPUT_ITEM_ID.equals(charge.getOrderItemId()))
                .filter(charge -> "REPAIRED_RETURN".equals(charge.getSettlementBasis()))
                .peek(charge -> {
                    assertEquals(0, new BigDecimal("2.0000").compareTo(charge.getQuantity()));
                    assertEquals(0, new BigDecimal("20.00").compareTo(charge.getGrossAmount()));
                }).count();
        assertEquals(1L, repairedCharges);
    }

    @Test
    void reverseCostValidation_rejectsHeaderThatDriftsFromPersistedDetails() {
        ProjectOutsourcingReconciliationDO reconciliation = reconciliation("CONFIRMED");
        reconciliation.setServiceNetAmount(BigDecimal.ZERO);
        reconciliation.setCompanyLossCost(new BigDecimal("999.00"));
        reconciliation.setAdjustmentAmount(BigDecimal.ZERO);
        ProjectOutsourcingReconciliationLossDO companyLoss = loss("COMPANY");
        companyLoss.setAmount(new BigDecimal("10.00"));
        ProjectOutsourcingReconciliationLedgerCoordinator coordinator =
                new ProjectOutsourcingReconciliationLedgerCoordinator(stockPostingService, stockLedgerMapper,
                        costPostingService, costLedgerMapper, allocationService);

        assertThrows(ServiceException.class, () -> coordinator.lockOriginalCosts(
                reconciliation, Collections.singletonList(companyLoss), Collections.emptyList()));

        verifyNoInteractions(costLedgerMapper, costPostingService);
    }

    @Test
    void postingPlanner_rejectsWhenReceiptAndLossDoNotExactlyConsumeEveryIssuedLot() {
        ProjectOutsourcingReconciliationPostingPlanner planner =
                new ProjectOutsourcingReconciliationPostingPlanner(allocationService, calculator);
        ProjectOutsourcingIssueLotFactDO issuedTen = issueLot();
        issuedTen.setIssuedQuantity(new BigDecimal("10.0000"));
        when(allocationService.allocateVirtualOutflow(eq(new BigDecimal("2.0000")), anyList()))
                .thenReturn(Collections.singletonList(
                        new ProjectOutsourcingAllocationService.VirtualOutflowAllocation(
                                501L, FIFO_SOURCE_LEDGER_ID, new BigDecimal("2.0000"),
                                new BigDecimal("10.00"), new BigDecimal("20.00"))));
        ProjectOutsourcingReconciliationLossDO declaredTwo = loss("COMPANY");
        declaredTwo.setQuantity(new BigDecimal("2.0000"));

        assertThrows(ServiceException.class, () -> planner.prepare(
                reconciliation("DRAFT"), order("PARTIALLY_RECEIVED"), orderItems(),
                Collections.singletonList(declaredTwo), Collections.singletonList(issuedTen),
                Collections.singletonMap(501L, new BigDecimal("4.0000")),
                Collections.singletonMap(OUTPUT_ITEM_ID, new BigDecimal("2.0000")),
                Collections.singletonList(ProjectOutsourcingReceiptServiceFactDO.builder()
                        .orderItemId(OUTPUT_ITEM_ID).receiptQuantity(new BigDecimal("2.0000"))
                        .grossAmount(new BigDecimal("22.00")).netAmount(new BigDecimal("20.00"))
                        .taxAmount(new BigDecimal("2.00")).build()), "adjustment reason"));
    }

    @Test
    void confirm_rejectsProcessedOutputReceiptWithoutCostAllocationAndWritesNothing() {
        assertProcessedAllocationRejected(Collections.emptyList());
    }

    @Test
    void confirm_rejectsProcessedOutputCostAllocationQuantityBelowReceiptAndWritesNothing() {
        assertProcessedAllocationRejected(Collections.singletonList(processedFact(
                OUTPUT_ITEM_ID, new BigDecimal("1.0000"))));
    }

    @Test
    void confirm_rejectsProcessedOutputCostAllocationQuantityAboveReceiptAndWritesNothing() {
        assertProcessedAllocationRejected(Collections.singletonList(processedFact(
                OUTPUT_ITEM_ID, new BigDecimal("3.0000"))));
    }

    @Test
    void confirm_rejectsServiceFactForNonProcessedOutputItemAndWritesNothing() {
        assertProcessedAllocationRejected(Collections.singletonList(processedFact(
                INPUT_ITEM_ID, new BigDecimal("2.0000"))));
    }

    @Test
    void confirm_rejectsUnderDeclaredLossAndWritesNothing() {
        arrangeConfirm();
        ProjectOutsourcingIssueLotFactDO issuedTen = issueLot();
        issuedTen.setIssuedQuantity(new BigDecimal("10.0000"));
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(INPUT_ITEM_ID))).thenReturn(Collections.singletonList(issuedTen));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedQuantityBySourceIssueItemIdsForUpdate(
                Collections.singletonList(501L))).thenReturn(
                        Collections.singletonMap(501L, new BigDecimal("4.0000")));
        when(allocationService.allocateVirtualOutflow(eq(new BigDecimal("1.0000")), anyList()))
                .thenReturn(Collections.singletonList(
                        new ProjectOutsourcingAllocationService.VirtualOutflowAllocation(
                                501L, FIFO_SOURCE_LEDGER_ID, new BigDecimal("1.0000"),
                                new BigDecimal("10.00"), new BigDecimal("10.00"))));

        assertThrows(ServiceException.class, () -> service.confirmReconciliation(
                RECONCILIATION_ID, action("confirm-under-loss"), OPERATOR_ID));
        assertNoConfirmWrites();
    }

    @Test
    void confirm_rejectsZeroCostVendorLossAndWritesNothing() {
        arrangeConfirm();
        when(lossMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(loss("VENDOR")));
        when(allocationService.allocateVirtualOutflow(eq(new BigDecimal("1.0000")), anyList()))
                .thenReturn(Collections.singletonList(
                        new ProjectOutsourcingAllocationService.VirtualOutflowAllocation(
                                501L, FIFO_SOURCE_LEDGER_ID, new BigDecimal("1.0000"),
                                new BigDecimal("0.00"), new BigDecimal("0.00"))));

        assertThrows(ServiceException.class, () -> service.confirmReconciliation(
                RECONCILIATION_ID, action("confirm-zero-vendor-loss"), OPERATOR_ID));
        assertNoConfirmWrites();
    }

    @Test
    void deleteDraft_usesAtomicDeleteThatReleasesActiveSlot() {
        ProjectOutsourcingReconciliationDO draft = reconciliation("DRAFT");
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PARTIALLY_RECEIVED"));
        when(reconciliationMapper.selectByIdForUpdate(RECONCILIATION_ID)).thenReturn(draft);
        when(chargeMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(lossMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(cancelSnapshotMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(reconciliationMapper.softDeleteDraftAndReleaseSlot(RECONCILIATION_ID, OPERATOR_ID)).thenReturn(1);

        service.deleteReconciliation(RECONCILIATION_ID, action("delete-draft"), OPERATOR_ID);

        verify(reconciliationMapper).softDeleteDraftAndReleaseSlot(RECONCILIATION_ID, OPERATOR_ID);
        verify(reconciliationMapper, never()).deleteById(RECONCILIATION_ID);
    }

    @Test
    void create_rejectsActiveSlotUniqueConflictBeforeChildrenAreWritten() {
        ProjectOutsourcingReconciliationCreateDTO request = createRequest("create-active-conflict");
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PARTIALLY_RECEIVED"));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        when(reconciliationMapper.insert(any(ProjectOutsourcingReconciliationDO.class)))
                .thenThrow(new DuplicateKeyException("uk_outsourcing_reconciliation_active"));

        assertThrows(ServiceException.class, () -> service.createReconciliation(request, OPERATOR_ID));

        verify(lossMapper, never()).insert(any(ProjectOutsourcingReconciliationLossDO.class));
        verify(chargeMapper, never()).insert(any(ProjectOutsourcingReconciliationChargeDO.class));
        verify(dedupCoordinator, never()).complete(any(), any(), any());
    }

    @Test
    void policy_requiresCreateRemarkAndPositiveDomainEntryIds() {
        ProjectOutsourcingReconciliationCreateDTO blankRemark = createRequest("blank-remark");
        blankRemark.setRemark("  ");
        assertThrows(ServiceException.class,
                () -> reconciliationPolicy.normalizeCreate(blankRemark, OPERATOR_ID));

        ProjectOutsourcingReconciliationCreateDTO zeroOrder = createRequest("zero-order");
        zeroOrder.setOrderId(0L);
        assertThrows(ServiceException.class,
                () -> reconciliationPolicy.normalizeCreate(zeroOrder, OPERATOR_ID));
        assertThrows(ServiceException.class,
                () -> reconciliationPolicy.normalizeCreate(createRequest("zero-operator"), 0L));

        ProjectOutsourcingReconciliationUpdateDTO zeroUpdate = updateRequest("zero-update");
        zeroUpdate.setId(0L);
        assertThrows(ServiceException.class,
                () -> reconciliationPolicy.normalizeUpdate(zeroUpdate, OPERATOR_ID));
        assertThrows(ServiceException.class,
                () -> reconciliationPolicy.normalizeAction(0L, action("zero-action"), OPERATOR_ID));
        assertThrows(ServiceException.class,
                () -> reconciliationPolicy.normalizeAction(RECONCILIATION_ID,
                        action("negative-operator"), -1L));
    }

    @Test
    void succeededReplay_shortCircuitsCreateUpdateDeleteConfirmAndReverse() {
        ProjectOutsourcingCommandDedupDO succeeded = ProjectOutsourcingCommandDedupDO.builder()
                .id(900L).status("SUCCEEDED").resultId(RECONCILIATION_ID).build();
        when(dedupCoordinator.isCompleted(succeeded)).thenReturn(true);
        when(dedupCoordinator.beginCreate(any(), any())).thenReturn(succeeded);
        when(dedupCoordinator.beginUpdate(any(), any())).thenReturn(succeeded);
        when(dedupCoordinator.beginAction(any(), any(), any(), any(), any())).thenReturn(succeeded);
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID))
                .thenReturn(reconciliation("DRAFT"));

        assertEquals(RECONCILIATION_ID,
                service.createReconciliation(createRequest("replay-create"), OPERATOR_ID));
        service.updateReconciliation(updateRequest("replay-update"), OPERATOR_ID);
        service.deleteReconciliation(RECONCILIATION_ID, action("replay-delete"), OPERATOR_ID);
        service.confirmReconciliation(RECONCILIATION_ID, action("replay-confirm"), OPERATOR_ID);
        service.reverseReconciliation(RECONCILIATION_ID, action("replay-reverse"), OPERATOR_ID);

        verify(reconciliationMapper, org.mockito.Mockito.times(5)).selectVisibleById(RECONCILIATION_ID);
        verifyNoInteractions(stockPostingService, costPostingService);
    }

    @Test
    void dedup_rejectsDifferentPayloadForEveryReconciliationCommand() {
        ProjectOutsourcingReconciliationDedupCoordinator coordinator = coordinatorWithMocks();
        when(requestHasher.hash(any())).thenReturn("new-hash");
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate request"));
        stubSucceededCommand("conflict-create", "CREATE_RECONCILIATION", "DRAFT");
        stubSucceededCommand("conflict-update", "UPDATE_RECONCILIATION", "DRAFT");
        stubSucceededCommand("conflict-delete", "DELETE_RECONCILIATION", "DELETED");
        stubSucceededCommand("conflict-confirm", "CONFIRM_RECONCILIATION", "CONFIRMED");
        stubSucceededCommand("conflict-reverse", "REVERSE_RECONCILIATION", "REVERSED");

        assertThrows(ServiceException.class,
                () -> coordinator.beginCreate(createRequest("conflict-create"), OPERATOR_ID));
        assertThrows(ServiceException.class,
                () -> coordinator.beginUpdate(updateRequest("conflict-update"), OPERATOR_ID));
        assertThrows(ServiceException.class, () -> coordinator.beginAction(RECONCILIATION_ID,
                action("conflict-delete"), OPERATOR_ID, "DELETE_RECONCILIATION", "DELETED"));
        assertThrows(ServiceException.class, () -> coordinator.beginAction(RECONCILIATION_ID,
                action("conflict-confirm"), OPERATOR_ID, "CONFIRM_RECONCILIATION", "CONFIRMED"));
        assertThrows(ServiceException.class, () -> coordinator.beginAction(RECONCILIATION_ID,
                action("conflict-reverse"), OPERATOR_ID, "REVERSE_RECONCILIATION", "REVERSED"));
    }

    @Test
    void confirm_rejectsNegativePayableAndWritesNothing() {
        arrangeConfirm();
        when(lossMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(loss("VENDOR")));
        when(allocationService.allocateVirtualOutflow(eq(new BigDecimal("1.0000")), anyList()))
                .thenReturn(Collections.singletonList(
                        new ProjectOutsourcingAllocationService.VirtualOutflowAllocation(
                                501L, FIFO_SOURCE_LEDGER_ID, new BigDecimal("1.0000"),
                                new BigDecimal("30.00"), new BigDecimal("30.00"))));

        assertThrows(ServiceException.class, () -> service.confirmReconciliation(
                RECONCILIATION_ID, action("confirm-negative-payable"), OPERATOR_ID));
        assertNoConfirmWrites();
    }

    @Test
    void confirm_acceptsNegativeProcessedLineTaxWhenFinalTaxIsNonnegative() {
        arrangeConfirm();
        List<ProjectOutsourcingOrderItemDO> items = orderItems();
        items.get(0).setTaxIncludedUnitPrice(new BigDecimal("1.00"));
        items.get(0).setTaxRate(new BigDecimal("13.0000"));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(items);
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Collections.singletonList(OUTPUT_ITEM_ID))).thenReturn(Collections.singletonList(
                        ProjectOutsourcingReceiptServiceFactDO.builder().orderItemId(OUTPUT_ITEM_ID)
                                .receiptQuantity(new BigDecimal("2.0000"))
                                .grossAmount(new BigDecimal("9.99")).netAmount(new BigDecimal("10.00"))
                                .taxAmount(new BigDecimal("-0.01")).build()));

        service.confirmReconciliation(RECONCILIATION_ID, action("confirm-signed-tax"), OPERATOR_ID);

        verify(reconciliationMapper).markConfirmed(eq(RECONCILIATION_ID), any(), any(), any(), any(), any(),
                any(), eq("confirm-signed-tax"), eq(OPERATOR_ID), any());
    }

    @Test
    void confirm_rejectsNegativeFinalTaxAndWritesNothing() {
        arrangeConfirm();
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Collections.singletonList(OUTPUT_ITEM_ID))).thenReturn(Collections.singletonList(
                        ProjectOutsourcingReceiptServiceFactDO.builder().orderItemId(OUTPUT_ITEM_ID)
                                .receiptQuantity(new BigDecimal("2.0000"))
                                .grossAmount(new BigDecimal("9.99")).netAmount(new BigDecimal("10.00"))
                                .taxAmount(new BigDecimal("-0.01")).build()));

        assertThrows(ServiceException.class, () -> service.confirmReconciliation(
                RECONCILIATION_ID, action("confirm-negative-tax"), OPERATOR_ID));
        assertNoConfirmWrites();
    }

    @Test
    void reverse_rejectsNonLatestConfirmedReconciliationBeforeAnyPosting() {
        ProjectOutsourcingReconciliationDO confirmed = reconciliation("CONFIRMED");
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(confirmed);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RECONCILED"));
        when(reconciliationMapper.selectByIdForUpdate(RECONCILIATION_ID)).thenReturn(confirmed);
        when(reconciliationMapper.isLatestConfirmedReconciliationForUpdate(ORDER_ID, RECONCILIATION_ID))
                .thenReturn(false);

        assertThrows(ServiceException.class, () -> service.reverseReconciliation(
                RECONCILIATION_ID, action("reverse-not-latest"), OPERATOR_ID));

        verifyNoInteractions(stockPostingService, costPostingService);
        verify(reconciliationMapper, never()).markReversed(any(), any(), any(), any(), any());
    }

    @Test
    void reverse_recomputesInProgressWhenOnlyConfirmedIssueRemains() {
        assertReverseTarget(Collections.emptyMap(), Collections.singletonList(issueLot()), "IN_PROGRESS");
    }

    @Test
    void reverse_recomputesReleasedWhenNoConfirmedChildRemains() {
        assertReverseTarget(Collections.emptyMap(), Collections.emptyList(), "RELEASED");
    }

    @Test
    void reverse_recomputesPendingWhenAllOutputsRemainFullyReceived() {
        assertReverseTarget(Collections.singletonMap(OUTPUT_ITEM_ID, new BigDecimal("3.0000")),
                Collections.singletonList(issueLot()), "PENDING_RECONCILIATION");
    }

    @Test
    void confirm_logFailureDoesNotCompleteDedupAndSameRequestCanRetry() {
        arrangeConfirm();
        when(operationLogService.createOperationLog(any()))
                .thenThrow(new IllegalStateException("operation log failed")).thenReturn(1L);
        ProjectOutsourcingActionDTO action = action("confirm-log-retry");

        assertThrows(IllegalStateException.class,
                () -> service.confirmReconciliation(RECONCILIATION_ID, action, OPERATOR_ID));
        verify(dedupCoordinator, never()).completeSettlement(any(), any(), any());

        service.confirmReconciliation(RECONCILIATION_ID, action, OPERATOR_ID);
        verify(dedupCoordinator).completeSettlement(any(), any(), eq("CONFIRMED"));
    }

    @Test
    void dedupCreate_rejectsSucceededRecordWhoseBusinessIdDiffersFromResult() {
        ProjectOutsourcingReconciliationDedupCoordinator coordinator =
                new ProjectOutsourcingReconciliationDedupCoordinator();
        ReflectionTestUtils.setField(coordinator, "commandDedupMapper", commandDedupMapper);
        ReflectionTestUtils.setField(coordinator, "requestHasher", requestHasher);
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate request"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reconciliationId", RECONCILIATION_ID);
        result.put("status", "DRAFT");
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("create-replay", "CREATE_RECONCILIATION"))
                .thenReturn(ProjectOutsourcingCommandDedupDO.builder().id(901L).requestId("create-replay")
                        .action("CREATE_RECONCILIATION").businessType("OUTSOURCING_RECONCILIATION")
                        .businessId(999L).requestHash("stable-hash").status("SUCCEEDED")
                        .resultId(RECONCILIATION_ID).resultJson(result).build());
        ProjectOutsourcingReconciliationCreateDTO request = ProjectOutsourcingReconciliationCreateDTO.builder()
                .reconciliationNo("RC-REPLAY").orderId(ORDER_ID).requestId("create-replay")
                .losses(Collections.emptyList()).adjustmentAmount(BigDecimal.ZERO).build();

        assertThrows(ServiceException.class, () -> coordinator.beginCreate(request, OPERATOR_ID));
    }

    private void assertProcessedAllocationRejected(List<ProjectOutsourcingReceiptServiceFactDO> facts) {
        arrangeConfirm();
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Collections.singletonList(OUTPUT_ITEM_ID))).thenReturn(facts);

        assertThrows(ServiceException.class, () -> service.confirmReconciliation(
                RECONCILIATION_ID, action("confirm-invalid-output-allocation"), OPERATOR_ID));

        assertNoConfirmWrites();
    }

    private void assertNoConfirmWrites() {
        verify(lossMapper, never()).updateValuation(any(), any(), any(), any());
        verify(virtualAllocationMapper, never()).insert(any(ProjectOutsourcingVirtualOutflowAllocationDO.class));
        verify(chargeMapper, never()).deleteByReconciliationId(any());
        verify(cancelSnapshotMapper, never()).insert(any(ProjectOutsourcingReconciliationCancelSnapshotDO.class));
        verify(orderItemMapper, never()).applyCancelledQuantity(any(), any(), any());
        verify(stockPostingService, never()).postBatch(any());
        verify(costPostingService, never()).post(any());
        verify(reconciliationMapper, never()).markConfirmed(any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any());
    }

    private void assertReverseTarget(Map<Long, BigDecimal> receipts,
            List<ProjectOutsourcingIssueLotFactDO> issues, String target) {
        ProjectOutsourcingReconciliationDO confirmed = reconciliation("CONFIRMED");
        confirmed.setServiceGrossAmount(new BigDecimal("0.00"));
        confirmed.setServiceNetAmount(new BigDecimal("0.00"));
        confirmed.setServiceTaxAmount(new BigDecimal("0.00"));
        confirmed.setCompanyLossCost(new BigDecimal("0.00"));
        confirmed.setVendorLossDeduction(new BigDecimal("0.00"));
        confirmed.setAdjustmentAmount(new BigDecimal("0.00"));
        confirmed.setPayableAmount(new BigDecimal("0.00"));
        when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(confirmed);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RECONCILED"));
        when(reconciliationMapper.selectByIdForUpdate(RECONCILIATION_ID)).thenReturn(confirmed);
        when(reconciliationMapper.isLatestConfirmedReconciliationForUpdate(ORDER_ID, RECONCILIATION_ID))
                .thenReturn(true);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        when(lossMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(chargeMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(cancelSnapshotMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        when(virtualAllocationMapper.selectListByOutflowForUpdate(
                "OUTSOURCING_RECONCILIATION", RECONCILIATION_ID)).thenReturn(Collections.emptyList());
        when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList())).thenReturn(receipts);
        if (receipts.isEmpty()) {
            when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(anyList())).thenReturn(issues);
        }
        when(reconciliationMapper.markReversed(eq(RECONCILIATION_ID), any(), eq(OPERATOR_ID), any(), any()))
                .thenReturn(1);
        when(orderMapper.updateStatus(ORDER_ID, "RECONCILED", target)).thenReturn(1);

        service.reverseReconciliation(RECONCILIATION_ID,
                action("reverse-to-" + target.toLowerCase()), OPERATOR_ID);

        verify(orderMapper).updateStatus(ORDER_ID, "RECONCILED", target);
    }

    private ProjectOutsourcingReconciliationCreateDTO createRequest(String requestId) {
        return ProjectOutsourcingReconciliationCreateDTO.builder().reconciliationNo("RC-" + requestId)
                .orderId(ORDER_ID).requestId(requestId).remark("remark")
                .losses(Collections.emptyList()).adjustmentAmount(BigDecimal.ZERO).build();
    }

    private ProjectOutsourcingReconciliationUpdateDTO updateRequest(String requestId) {
        return ProjectOutsourcingReconciliationUpdateDTO.builder().id(RECONCILIATION_ID)
                .requestId(requestId).remark("remark").losses(Collections.emptyList())
                .adjustmentAmount(BigDecimal.ZERO).build();
    }

    private ProjectOutsourcingReconciliationDedupCoordinator coordinatorWithMocks() {
        ProjectOutsourcingReconciliationDedupCoordinator coordinator =
                new ProjectOutsourcingReconciliationDedupCoordinator();
        ReflectionTestUtils.setField(coordinator, "commandDedupMapper", commandDedupMapper);
        ReflectionTestUtils.setField(coordinator, "requestHasher", requestHasher);
        return coordinator;
    }

    private void stubSucceededCommand(String requestId, String actionName, String status) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reconciliationId", RECONCILIATION_ID);
        result.put("status", status);
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, actionName))
                .thenReturn(ProjectOutsourcingCommandDedupDO.builder().id(902L).requestId(requestId)
                        .action(actionName).businessType("OUTSOURCING_RECONCILIATION")
                        .businessId(RECONCILIATION_ID).requestHash("old-hash").status("SUCCEEDED")
                        .resultId(RECONCILIATION_ID).resultJson(result).build());
    }

    private void arrangeConfirm() {
        lenient().when(reconciliationMapper.selectVisibleById(RECONCILIATION_ID)).thenReturn(reconciliation("DRAFT"));
        lenient().when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PARTIALLY_RECEIVED"));
        lenient().when(reconciliationMapper.selectByIdForUpdate(RECONCILIATION_ID)).thenReturn(reconciliation("DRAFT"));
        lenient().when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        lenient().when(lossMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(loss("COMPANY")));
        lenient().when(chargeMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(ProjectOutsourcingReconciliationChargeDO.builder()
                        .id(510L).reconciliationId(RECONCILIATION_ID).chargeType("OTHER_ADJUSTMENT")
                        .grossAmount(new BigDecimal("5.00")).netAmount(new BigDecimal("5.00"))
                        .taxAmount(new BigDecimal("0.00")).remark("adjustment reason").build()));
        lenient().when(cancelSnapshotMapper.selectListByReconciliationIdForUpdate(RECONCILIATION_ID))
                .thenReturn(Collections.emptyList());
        lenient().when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(INPUT_ITEM_ID))).thenReturn(Collections.singletonList(issueLot()));
        lenient().when(virtualAllocationMapper.sumConfirmedReceiptAllocatedQuantityBySourceIssueItemIdsForUpdate(
                Collections.singletonList(501L))).thenReturn(
                        Collections.singletonMap(501L, new BigDecimal("2.0000")));
        lenient().when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.singletonMap(OUTPUT_ITEM_ID, new BigDecimal("2.0000")));
        lenient().when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Collections.singletonList(OUTPUT_ITEM_ID))).thenReturn(Collections.singletonList(
                        processedFact(OUTPUT_ITEM_ID, new BigDecimal("2.0000"))));
        lenient().when(allocationService.allocateVirtualOutflow(eq(new BigDecimal("1.0000")), anyList()))
                .thenReturn(Collections.singletonList(
                        new ProjectOutsourcingAllocationService.VirtualOutflowAllocation(
                                501L, FIFO_SOURCE_LEDGER_ID, new BigDecimal("1.0000"),
                                new BigDecimal("10.00"), new BigDecimal("10.00"))));
        lenient().when(lossMapper.updateValuation(LOSS_ID, new BigDecimal("10.00"),
                new BigDecimal("10.00"), OPERATOR_ID))
                .thenReturn(1);
        lenient().when(virtualAllocationMapper.insert(any(ProjectOutsourcingVirtualOutflowAllocationDO.class)))
                .thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingVirtualOutflowAllocationDO.class).setId(997L);
            return 1;
        });
        lenient().when(chargeMapper.deleteByReconciliationId(RECONCILIATION_ID)).thenReturn(1);
        lenient().when(chargeMapper.insert(any(ProjectOutsourcingReconciliationChargeDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, cn.iocoder.yudao.module.project.dal.dataobject.outsourcing
                    .ProjectOutsourcingReconciliationChargeDO.class).setId(999L);
            return 1;
        });
        lenient().when(cancelSnapshotMapper.insert(any(ProjectOutsourcingReconciliationCancelSnapshotDO.class)))
                .thenAnswer(invocation -> {
            invocation.getArgument(0, cn.iocoder.yudao.module.project.dal.dataobject.outsourcing
                    .ProjectOutsourcingReconciliationCancelSnapshotDO.class).setId(998L);
            return 1;
        });
        lenient().when(orderItemMapper.applyCancelledQuantity(any(), any(), any())).thenReturn(1);
        Map<String, Long> ids = new LinkedHashMap<>();
        ids.put("OSRC:100:500:LOSS:P", LOSS_OUT_LEDGER_ID);
        lenient().when(stockPostingService.postBatch(any())).thenAnswer(invocation -> {
            ProjectStockBatchPostReqDTO request = invocation.getArgument(0, ProjectStockBatchPostReqDTO.class);
            return ProjectStockBatchPostResultDTO.builder().requestId(request.getRequestId())
                    .ledgerIdByIdempotencyKey(ids).build();
        });
        lenient().when(costPostingService.post(any())).thenReturn(1000L, 1001L, 1002L);
        lenient().when(reconciliationMapper.markConfirmed(eq(RECONCILIATION_ID), any(), any(), any(), any(), any(),
                any(), any(), eq(OPERATOR_ID), any())).thenReturn(1);
        lenient().when(orderMapper.updateStatus(ORDER_ID, "PARTIALLY_RECEIVED", "PENDING_RECONCILIATION")).thenReturn(1);
        lenient().when(orderMapper.updateStatus(ORDER_ID, "PENDING_RECONCILIATION", "RECONCILED")).thenReturn(1);
        ProjectOutsourcingReconciliationLossDO persistedLoss = loss("COMPANY");
        persistedLoss.setUnitCost(new BigDecimal("10.00"));
        persistedLoss.setAmount(new BigDecimal("10.00"));
        lenient().when(lossMapper.selectListByReconciliationId(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(persistedLoss));
        lenient().when(chargeMapper.selectListByReconciliationId(RECONCILIATION_ID)).thenReturn(Arrays.asList(
                ProjectOutsourcingReconciliationChargeDO.builder().id(999L)
                        .reconciliationId(RECONCILIATION_ID).chargeType("OUTSOURCING_SERVICE").build(),
                ProjectOutsourcingReconciliationChargeDO.builder().id(1000L)
                        .reconciliationId(RECONCILIATION_ID).chargeType("OTHER_ADJUSTMENT").build()));
        lenient().when(cancelSnapshotMapper.selectListByReconciliationId(RECONCILIATION_ID))
                .thenReturn(Collections.singletonList(cancellationSnapshot()));
    }

    private ProjectOutsourcingReconciliationDO reconciliation(String status) {
        return ProjectOutsourcingReconciliationDO.builder().id(RECONCILIATION_ID)
                .reconciliationNo("RC-1").orderId(ORDER_ID).projectId(PROJECT_ID).status(status)
                .activeSlot(1).adjustmentAmount(new BigDecimal("5.00")).remark("adjustment reason")
                .serviceGrossAmount(new BigDecimal("22.00")).serviceNetAmount(new BigDecimal("20.00"))
                .serviceTaxAmount(new BigDecimal("2.00")).companyLossCost(new BigDecimal("10.00"))
                .vendorLossDeduction(BigDecimal.ZERO).payableAmount(new BigDecimal("27.00")).build();
    }

    private ProjectOutsourcingReconciliationLossDO loss(String responsibility) {
        return ProjectOutsourcingReconciliationLossDO.builder().id(LOSS_ID)
                .reconciliationId(RECONCILIATION_ID).orderItemId(INPUT_ITEM_ID)
                .quantity(new BigDecimal("1.0000")).responsibility(responsibility).reason("loss")
                .unitCost(BigDecimal.ZERO).amount(BigDecimal.ZERO).build();
    }

    private ProjectOutsourcingIssueLotFactDO issueLot() {
        return ProjectOutsourcingIssueLotFactDO.builder().issueItemId(501L).orderItemId(INPUT_ITEM_ID)
                .materialId(601L).issuedQuantity(new BigDecimal("3.0000"))
                .inventoryUnitCost(new BigDecimal("10.00")).targetStockLedgerId(FIFO_SOURCE_LEDGER_ID).build();
    }

    private ProjectOutsourcingReconciliationCancelSnapshotDO cancellationSnapshot() {
        return ProjectOutsourcingReconciliationCancelSnapshotDO.builder().id(730L)
                .reconciliationId(RECONCILIATION_ID).orderItemId(OUTPUT_ITEM_ID)
                .cancelledQuantityBefore(BigDecimal.ZERO).cancelledQuantityDelta(BigDecimal.ONE).build();
    }

    private ProjectOutsourcingReceiptServiceFactDO processedFact(Long orderItemId, BigDecimal quantity) {
        return ProjectOutsourcingReceiptServiceFactDO.builder().orderItemId(orderItemId)
                .receiptQuantity(quantity).grossAmount(new BigDecimal("22.00"))
                .netAmount(new BigDecimal("20.00")).taxAmount(new BigDecimal("2.00")).build();
    }

    private ProjectOutsourcingOrderDO order(String status) {
        return ProjectOutsourcingOrderDO.builder().id(ORDER_ID).projectId(PROJECT_ID).vendorId(901L)
                .vendorNameSnapshot("Vendor").status(status).build();
    }

    private java.util.List<ProjectOutsourcingOrderItemDO> orderItems() {
        return Arrays.asList(ProjectOutsourcingOrderItemDO.builder().id(INPUT_ITEM_ID).orderId(ORDER_ID)
                        .itemRole("INPUT").materialId(601L).unitSnapshot("piece")
                        .plannedQuantity(new BigDecimal("3.0000")).cancelledQuantity(BigDecimal.ZERO)
                        .settlementBasis("FIXED").settlementQuantity(BigDecimal.ONE)
                        .taxIncludedUnitPrice(BigDecimal.ZERO).taxRate(BigDecimal.ZERO).build(),
                ProjectOutsourcingOrderItemDO.builder().id(OUTPUT_ITEM_ID).orderId(ORDER_ID)
                        .itemRole("OUTPUT").materialId(602L).unitSnapshot("piece")
                        .plannedQuantity(new BigDecimal("3.0000")).cancelledQuantity(BigDecimal.ZERO)
                        .settlementBasis("PROCESSED_OUTPUT").settlementQuantity(new BigDecimal("3.0000"))
                        .taxIncludedUnitPrice(new BigDecimal("11.00")).taxRate(new BigDecimal("10.0000")).build());
    }

    private ProjectOutsourcingActionDTO action(String requestId) {
        ProjectOutsourcingActionDTO value = new ProjectOutsourcingActionDTO();
        value.setRequestId(requestId);
        value.setReason("reason");
        return value;
    }

    private ProjectOperationLogCreateReqDTO captureOnlyOperationLog() {
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> log =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(log.capture());
        return log.getValue();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> snapshotFacts(Map<String, Object> snapshot, String key) {
        return (List<Map<String, Object>>) snapshot.get(key);
    }

}
