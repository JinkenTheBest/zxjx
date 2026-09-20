package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.ProjectOutsourcingReceiptController;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueLotFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingChildFactGuardMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOutputCostAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptConsumptionMappingMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostResultDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingConsumptionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReceiptCostPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_IN_PROGRESS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_WAREHOUSE_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * O12-T6 receipt orchestration contract.
 *
 * <p>MC-13 and MC-14 use recommended option A in the explicitly named tests. MC-15 uses the
 * approved-design interpretation: ordered explicit consumptions are authoritative and undefined
 * weights do not participate in allocation.</p>
 */
class ProjectOutsourcingReceiptServiceImplTest extends BaseMockitoUnitTest {

    private static final Long RECEIPT_ID = 100L;
    private static final Long OUTPUT_ITEM_ID = 101L;
    private static final Long CONSUMPTION_ITEM_ID = 102L;
    private static final Long ORDER_ID = 200L;
    private static final Long OUTPUT_ORDER_ITEM_ID = 301L;
    private static final Long INPUT_ORDER_ITEM_ID = 302L;
    private static final Long PROJECT_ID = 400L;
    private static final Long OUTPUT_MATERIAL_ID = 501L;
    private static final Long INPUT_MATERIAL_ID = 502L;
    private static final Long ISSUE_ITEM_ID = 601L;
    private static final Long OPERATOR_ID = 700L;
    private static final Long TENANT_ID = 920078L;

    @InjectMocks
    private ProjectOutsourcingReceiptServiceImpl service;
    @Mock
    private ProjectOutsourcingReceiptMapper receiptMapper;
    @Mock
    private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Mock
    private ProjectOutsourcingReceiptConsumptionMappingMapper consumptionMappingMapper;
    @Mock
    private ProjectOutsourcingVirtualOutflowAllocationMapper virtualAllocationMapper;
    @Mock
    private ProjectOutsourcingOutputCostAllocationMapper outputCostAllocationMapper;
    @Mock
    private ProjectOutsourcingOrderMapper orderMapper;
    @Mock
    private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Mock
    private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Mock
    private ProjectStockBalanceMapper stockBalanceMapper;
    @Mock
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Mock
    private ProjectOutsourcingChildFactGuardMapper childFactGuardMapper;
    @Mock
    private ProjectOutsourcingReceiptPostingPlanner postingPlanner;
    @Mock
    private ProjectStockBatchPostingService stockPostingService;
    @Mock
    private ProjectOutsourcingStatePolicy statePolicy;
    @Mock
    private ProjectOutsourcingRequestHasher requestHasher;
    @Mock
    private ProjectOperationLogService operationLogService;
    @Spy
    @InjectMocks
    private ProjectOutsourcingReceiptDedupCoordinator dedupCoordinator;
    @Spy
    @InjectMocks
    private ProjectOutsourcingReceiptCommandValidator commandValidator;
    @Spy
    @InjectMocks
    private ProjectOutsourcingReceiptDraftPersistence draftPersistence;
    @Spy
    private ProjectOutsourcingReceiptSnapshotAssembler snapshotAssembler =
            new ProjectOutsourcingReceiptSnapshotAssembler();
    @Spy
    private ProjectOutsourcingReceiptFrozenFactValidator frozenFactValidator =
            new ProjectOutsourcingReceiptFrozenFactValidator(
                    new ProjectOutsourcingReceiptCostPolicy(new ProjectOutsourcingAllocationServiceImpl()));

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
        lenient().when(orderMapper.selectById(ORDER_ID)).thenReturn(order("IN_PROGRESS"));
        lenient().when(requestHasher.hash(any())).thenReturn("receipt-hash");
        lenient().when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class)))
                .thenAnswer(invocation -> {
                    invocation.getArgument(0, ProjectOutsourcingCommandDedupDO.class).setId(800L);
                    return 1;
                });
        lenient().when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(1);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void testDraftLifecycle_derivesProjectPersistsOrderedItemsAndAllowsOnlyDraftMutation() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("IN_PROGRESS"));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        lenient().when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-FINISHED"))
                .thenReturn(ProjectStockBalanceDO.builder().id(990L).projectId(PROJECT_ID)
                        .materialId(INPUT_MATERIAL_ID).warehouseCode("WH-FINISHED").build());
        when(receiptMapper.insert(any(ProjectOutsourcingReceiptDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingReceiptDO.class).setId(RECEIPT_ID);
            return 1;
        });
        doAnswer(invocation -> {
            ProjectOutsourcingReceiptItemDO item = invocation.getArgument(0);
            item.setId("PROCESSED_OUTPUT".equals(item.getItemType()) ? OUTPUT_ITEM_ID : CONSUMPTION_ITEM_ID);
            return 1;
        }).when(receiptItemMapper).insert(any(ProjectOutsourcingReceiptItemDO.class));
        when(consumptionMappingMapper.insert(any(ProjectOutsourcingReceiptConsumptionMappingDO.class)))
                .thenReturn(1);

        assertEquals(RECEIPT_ID, service.createReceipt(createRequest(), OPERATOR_ID));

        org.mockito.InOrder createLocks = inOrder(orderMapper, commandDedupMapper);
        createLocks.verify(orderMapper).selectById(ORDER_ID);
        createLocks.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        createLocks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);

        ArgumentCaptor<Object> hashPayload = ArgumentCaptor.forClass(Object.class);
        verify(requestHasher).hash(hashPayload.capture());
        Map<?, ?> createPayload = (Map<?, ?>) hashPayload.getValue();
        assertEquals("CREATE_RECEIPT", createPayload.get("action"));
        assertEquals(OPERATOR_ID, createPayload.get("operatorUserId"));
        assertEquals(2, ((List<?>) createPayload.get("items")).size());

        ArgumentCaptor<ProjectOutsourcingReceiptDO> header =
                ArgumentCaptor.forClass(ProjectOutsourcingReceiptDO.class);
        verify(receiptMapper).insert(header.capture());
        assertEquals(PROJECT_ID, header.getValue().getProjectId());
        assertEquals(TENANT_ID, header.getValue().getTenantId());
        assertEquals("DRAFT", header.getValue().getStatus());
        ArgumentCaptor<ProjectOutsourcingReceiptItemDO> items =
                ArgumentCaptor.forClass(ProjectOutsourcingReceiptItemDO.class);
        verify(receiptItemMapper, times(2)).insert(items.capture());
        assertEquals(Arrays.asList("PROCESSED_OUTPUT", "INPUT_CONSUMPTION"),
                Arrays.asList(items.getAllValues().get(0).getItemType(), items.getAllValues().get(1).getItemType()));
        verify(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        ProjectOutsourcingReceiptDO draft = receipt("DRAFT");
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(draft);
        when(receiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draft);
        when(receiptMapper.updateById(any(ProjectOutsourcingReceiptDO.class))).thenReturn(1);
        when(receiptItemMapper.selectListByReceiptIdForUpdate(RECEIPT_ID)).thenReturn(receiptItems());
        when(receiptItemMapper.deleteByReceiptId(RECEIPT_ID)).thenReturn(2);
        when(consumptionMappingMapper.selectListByReceiptIdForUpdate(RECEIPT_ID))
                .thenReturn(Collections.singletonList(consumptionMapping()));
        when(consumptionMappingMapper.deleteByReceiptId(RECEIPT_ID)).thenReturn(1);
        service.updateReceipt(updateRequest(), OPERATOR_ID);
        verify(receiptItemMapper).deleteByReceiptId(RECEIPT_ID);

        ProjectOutsourcingReceiptDO confirmed = receipt("CONFIRMED");
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(confirmed);
        assertServiceException(() -> service.updateReceipt(updateRequest(), OPERATOR_ID),
                OUTSOURCING_RECEIPT_STATUS_INVALID);
        assertServiceException(() -> service.deleteReceipt(RECEIPT_ID, action("delete-confirmed"), OPERATOR_ID),
                OUTSOURCING_RECEIPT_STATUS_INVALID);
    }

    @Test
    void testTodoMc13RecommendedA_draftPersistsOrderedConsumptionMappingsWithoutJson() {
        arrangeCreate();

        service.createReceipt(createRequest(), OPERATOR_ID);

        ArgumentCaptor<ProjectOutsourcingReceiptConsumptionMappingDO> mappings =
                ArgumentCaptor.forClass(ProjectOutsourcingReceiptConsumptionMappingDO.class);
        verify(consumptionMappingMapper, times(1)).insert(mappings.capture());
        assertEquals(OUTPUT_ITEM_ID, mappings.getValue().getOutputReceiptItemId());
        assertEquals(0, mappings.getValue().getSortNo());
        assertEquals(ISSUE_ITEM_ID, mappings.getValue().getSourceIssueItemId());
        assertEquals(new BigDecimal("2.0000"), mappings.getValue().getQuantity());
        assertEquals(TENANT_ID, mappings.getValue().getTenantId());
    }

    @Test
    void testTodoMc15RecommendedA_explicitConsumptionsAreAuthoritativeWithoutWeightAlgorithm() {
        arrangeConfirm();

        service.confirmReceipt(RECEIPT_ID, action("confirm-explicit"), OPERATOR_ID);

        ArgumentCaptor<List<ProjectOutsourcingReceiptConsumptionMappingDO>> mappings = listCaptor();
        verify(postingPlanner).prepare(any(ProjectOutsourcingOrderDO.class), anyList(), anyList(),
                mappings.capture());
        assertEquals(1, mappings.getValue().size());
        assertEquals(ISSUE_ITEM_ID, mappings.getValue().get(0).getSourceIssueItemId());
        assertEquals(new BigDecimal("2.0000"), mappings.getValue().get(0).getQuantity());
    }

    @Test
    void testCreate_completedReplayRejectsWhenOrderIsNoLongerVisible() {
        when(orderMapper.selectById(ORDER_ID)).thenReturn(null);

        assertServiceException(() -> service.createReceipt(createRequest(), OPERATOR_ID),
                OUTSOURCING_ORDER_NOT_EXISTS);

        verify(orderMapper).selectById(ORDER_ID);
        verifyNoInteractions(commandDedupMapper);
        verifyNoInteractions(receiptMapper, receiptItemMapper, operationLogService);
    }

    @Test
    void testUpdate_completedReplayRejectsWhenReceiptIsNoLongerVisible() {
        assertServiceException(() -> service.updateReceipt(updateRequest(), OPERATOR_ID),
                OUTSOURCING_RECEIPT_NOT_EXISTS);

        verify(receiptMapper).selectVisibleById(RECEIPT_ID);
        verifyNoInteractions(commandDedupMapper);
        verifyNoInteractions(orderMapper, receiptItemMapper, operationLogService);
    }

    @Test
    void testDelete_crossTenantOrInvisibleDeletedRowDoesNotTouchDedup() {
        assertServiceException(() -> service.deleteReceipt(
                RECEIPT_ID, action("delete-replay"), OPERATOR_ID), OUTSOURCING_RECEIPT_NOT_EXISTS);

        verify(receiptMapper).selectVisibleById(RECEIPT_ID);
        verify(receiptMapper).selectVisibleByIdIncludingDeleted(RECEIPT_ID);
        verifyNoInteractions(commandDedupMapper);
        verifyNoInteractions(orderMapper, receiptItemMapper, operationLogService);
    }

    @Test
    void testConfirm_completedReplayRejectsWhenReceiptIsNoLongerVisible() {
        assertServiceException(() -> service.confirmReceipt(
                RECEIPT_ID, action("confirm-replay"), OPERATOR_ID), OUTSOURCING_RECEIPT_NOT_EXISTS);

        verify(receiptMapper).selectVisibleById(RECEIPT_ID);
        verifyNoInteractions(commandDedupMapper);
        verifyNoInteractions(orderMapper, receiptItemMapper, stockPostingService, operationLogService);
    }

    @Test
    void testReverse_completedReplayRejectsWhenReceiptIsNoLongerVisible() {
        assertServiceException(() -> service.reverseReceipt(
                RECEIPT_ID, action("reverse-replay"), OPERATOR_ID), OUTSOURCING_RECEIPT_NOT_EXISTS);

        verify(receiptMapper).selectVisibleById(RECEIPT_ID);
        verifyNoInteractions(commandDedupMapper);
        verifyNoInteractions(orderMapper, receiptItemMapper, stockPostingService, operationLogService);
    }

    @Test
    void testCreate_successfulReplayReturnsOriginalIdAndValidatesStoredResult() {
        when(requestHasher.hash(any())).thenReturn("create-hash");
        doThrow(new DuplicateKeyException("dedup")).when(commandDedupMapper)
                .insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("create-1", "CREATE_RECEIPT"))
                .thenReturn(dedup("CREATE_RECEIPT", "SUCCEEDED", "create-hash", "DRAFT"));

        assertEquals(RECEIPT_ID, service.createReceipt(createRequest(), OPERATOR_ID));
        verify(orderMapper).selectById(ORDER_ID);
        verify(orderMapper, never()).selectByIdForUpdate(ORDER_ID);
        verifyNoInteractions(receiptMapper, receiptItemMapper, operationLogService);

        ProjectOutsourcingCommandDedupDO corruptResultId =
                dedup("CREATE_RECEIPT", "SUCCEEDED", "create-hash", "DRAFT");
        corruptResultId.setResultId(RECEIPT_ID + 1);
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("create-bad-id", "CREATE_RECEIPT"))
                .thenReturn(corruptResultId);
        assertServiceException(() -> service.createReceipt(
                createRequest().setRequestId("create-bad-id"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);

        ProjectOutsourcingCommandDedupDO corruptResultJson =
                dedup("CREATE_RECEIPT", "SUCCEEDED", "create-hash", "DRAFT");
        corruptResultJson.setResultJson(Collections.singletonMap("status", "DRAFT"));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("create-bad-json", "CREATE_RECEIPT"))
                .thenReturn(corruptResultJson);
        assertServiceException(() -> service.createReceipt(
                createRequest().setRequestId("create-bad-json"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);

        ProjectOutsourcingCommandDedupDO corruptBusinessId =
                dedup("CREATE_RECEIPT", "SUCCEEDED", "create-hash", "DRAFT");
        corruptBusinessId.setBusinessId(RECEIPT_ID + 1);
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("create-bad-business", "CREATE_RECEIPT"))
                .thenReturn(corruptBusinessId);
        assertServiceException(() -> service.createReceipt(
                createRequest().setRequestId("create-bad-business"), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);
    }

    @ParameterizedTest
    @MethodSource("deserializedReceiptIds")
    void testCreate_successfulReplayAcceptsDeserializedNumericResultId(Object deserializedReceiptId) {
        when(requestHasher.hash(any())).thenReturn("create-hash");
        doThrow(new DuplicateKeyException("dedup")).when(commandDedupMapper)
                .insert(any(ProjectOutsourcingCommandDedupDO.class));
        ProjectOutsourcingCommandDedupDO completed =
                dedup("CREATE_RECEIPT", "SUCCEEDED", "create-hash", "DRAFT");
        completed.getResultJson().put("receiptId", deserializedReceiptId);
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("create-1", "CREATE_RECEIPT"))
                .thenReturn(completed);

        assertEquals(RECEIPT_ID, service.createReceipt(createRequest(), OPERATOR_ID));
    }

    @Test
    void testDelete_successfulReplayIsIdempotentAndValidatesStoredResult() {
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(null);
        when(receiptMapper.selectVisibleByIdIncludingDeleted(RECEIPT_ID)).thenReturn(receipt("DRAFT"));
        when(requestHasher.hash(any())).thenReturn("delete-hash");
        doThrow(new DuplicateKeyException("dedup")).when(commandDedupMapper)
                .insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("delete-replay", "DELETE_RECEIPT"))
                .thenReturn(dedup("DELETE_RECEIPT", "SUCCEEDED", "delete-hash", "DELETED"));

        service.deleteReceipt(RECEIPT_ID, action("delete-replay"), OPERATOR_ID);
        verify(receiptMapper).selectVisibleById(RECEIPT_ID);
        verify(receiptMapper).selectVisibleByIdIncludingDeleted(RECEIPT_ID);
        verifyNoInteractions(orderMapper, receiptItemMapper, operationLogService);

        when(requestHasher.hash(any())).thenReturn("different-delete-hash");
        assertServiceException(() -> service.deleteReceipt(
                RECEIPT_ID, action("delete-replay"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);
        when(requestHasher.hash(any())).thenReturn("delete-hash");

        ProjectOutsourcingCommandDedupDO corrupt =
                dedup("DELETE_RECEIPT", "SUCCEEDED", "delete-hash", "DELETED");
        corrupt.setResultJson(Collections.singletonMap("receiptId", RECEIPT_ID));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("delete-bad-result", "DELETE_RECEIPT"))
                .thenReturn(corrupt);
        assertServiceException(() -> service.deleteReceipt(
                RECEIPT_ID, action("delete-bad-result"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);
    }

    @Test
    void testUpdateAndReverse_successfulReplayHaveNoBusinessSideEffects() {
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(receipt("DRAFT"));
        when(requestHasher.hash(any())).thenReturn("replay-hash");
        doThrow(new DuplicateKeyException("dedup")).when(commandDedupMapper)
                .insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("update-1", "UPDATE_RECEIPT"))
                .thenReturn(dedup("UPDATE_RECEIPT", "SUCCEEDED", "replay-hash", "DRAFT"));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("reverse-replay", "REVERSE_RECEIPT"))
                .thenReturn(dedup("REVERSE_RECEIPT", "SUCCEEDED", "replay-hash", "REVERSED"));

        service.updateReceipt(updateRequest(), OPERATOR_ID);
        service.reverseReceipt(RECEIPT_ID, action("reverse-replay"), OPERATOR_ID);

        verify(receiptMapper, times(2)).selectVisibleById(RECEIPT_ID);
        verifyNoInteractions(receiptItemMapper, consumptionMappingMapper,
                virtualAllocationMapper, outputCostAllocationMapper, orderMapper, orderItemMapper,
                issueItemMapper, childFactGuardMapper, postingPlanner, stockPostingService,
                operationLogService);
    }

    @Test
    void testUpdateAndReverse_payloadConflictCorruptOrPendingFailBeforeBusinessLocks() {
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(receipt("DRAFT"));
        when(requestHasher.hash(any())).thenReturn("gate-hash");
        doThrow(new DuplicateKeyException("dedup")).when(commandDedupMapper)
                .insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("update-1", "UPDATE_RECEIPT"))
                .thenReturn(dedup("UPDATE_RECEIPT", "SUCCEEDED", "different-hash", "DRAFT"));
        assertServiceException(() -> service.updateReceipt(updateRequest(), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);

        ProjectOutsourcingCommandDedupDO pending =
                dedup("UPDATE_RECEIPT", "PENDING", "gate-hash", "DRAFT");
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("update-pending", "UPDATE_RECEIPT"))
                .thenReturn(pending);
        assertServiceException(() -> service.updateReceipt(
                updateRequest().setRequestId("update-pending"), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);

        ProjectOutsourcingCommandDedupDO corrupt =
                dedup("REVERSE_RECEIPT", "SUCCEEDED", "gate-hash", "REVERSED");
        corrupt.setResultJson(Collections.singletonMap("receiptId", RECEIPT_ID));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("reverse-corrupt", "REVERSE_RECEIPT"))
                .thenReturn(corrupt);
        assertServiceException(() -> service.reverseReceipt(
                RECEIPT_ID, action("reverse-corrupt"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);

        verify(receiptMapper, times(3)).selectVisibleById(RECEIPT_ID);
        verifyNoInteractions(receiptItemMapper, consumptionMappingMapper,
                virtualAllocationMapper, outputCostAllocationMapper, orderMapper, orderItemMapper,
                issueItemMapper, childFactGuardMapper, postingPlanner, stockPostingService,
                operationLogService);
    }

    @Test
    void testTypeWarehouseRules_consumptionRejectsTargetAndOutputReturnsRequirePhysicalTarget() {
        ProjectOutsourcingReceiptCreateDTO request = createRequest();
        request.getItems().get(1).setTargetWarehouseCode("WH-A");
        ProjectOutsourcingReceiptCreateDTO consumptionWithTarget = request;
        assertServiceException(() -> service.createReceipt(consumptionWithTarget, OPERATOR_ID),
                OUTSOURCING_WAREHOUSE_INVALID);
        verifyNoInteractions(receiptMapper, receiptItemMapper, stockPostingService);

        reset(receiptMapper, receiptItemMapper, stockPostingService);
        request = createRequest();
        request.getItems().get(0).setTargetWarehouseCode(null);
        ProjectOutsourcingReceiptCreateDTO missingOutputTarget = request;
        assertServiceException(() -> service.createReceipt(missingOutputTarget, OPERATOR_ID),
                OUTSOURCING_WAREHOUSE_INVALID);

        reset(receiptMapper, receiptItemMapper, stockPostingService);
        request = createRequestWithSingleItem("UNUSED_INPUT_RETURN", INPUT_ORDER_ITEM_ID, "outsourcing:600");
        ProjectOutsourcingReceiptCreateDTO virtualReturnTarget = request;
        assertServiceException(() -> service.createReceipt(virtualReturnTarget, OPERATOR_ID),
                OUTSOURCING_WAREHOUSE_INVALID);

        reset(receiptMapper, receiptItemMapper, stockPostingService);
        request = createRequestWithSingleItem("REPAIRED_RETURN", OUTPUT_ORDER_ITEM_ID, "WH-REPAIR");
        arrangeCreate(request);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Arrays.asList(
                outputOrderItem().setReturnOfItemId(INPUT_ORDER_ITEM_ID), inputOrderItem()));
        assertNotNull(service.createReceipt(request, OPERATOR_ID));
    }

    @Test
    void testTodoMc14RecommendedA_targetWarehouseIsAuthorizedByAnyProjectBalanceAndAllowsNewMaterialScope() {
        ProjectOutsourcingReceiptCreateDTO request = createRequest();
        arrangeCreate(request);
        lenient().when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-FINISHED"))
                .thenReturn(ProjectStockBalanceDO.builder().id(990L).projectId(PROJECT_ID)
                        .materialId(999L).warehouseCode("WH-FINISHED").build());
        assertEquals(RECEIPT_ID, service.createReceipt(request, OPERATOR_ID));

        verify(stockBalanceMapper).selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-FINISHED");
        verify(stockBalanceMapper, never()).selectByScopeForUpdate(OUTPUT_MATERIAL_ID, PROJECT_ID, "WH-FINISHED");
    }

    @Test
    void testConfirm_revalidatesTargetWarehouseAuthorizationBeforePlannerOrStock() {
        arrangeConfirm();
        when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-FINISHED"))
                .thenReturn(null);

        assertServiceException(() -> service.confirmReceipt(
                RECEIPT_ID, action("confirm-warehouse-revoked"), OPERATOR_ID), OUTSOURCING_WAREHOUSE_INVALID);

        verify(postingPlanner, never()).prepare(any(), anyList(), anyList(), anyList());
        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));
        verify(receiptMapper, never()).markConfirmed(any(), any(), any(), any());
    }

    @Test
    void testConfirm_recomputesOrderToPendingReconciliationWhenNetPlanIsComplete() {
        arrangeConfirm();
        when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.emptyMap(),
                        Collections.singletonMap(OUTPUT_ORDER_ITEM_ID, new BigDecimal("5.0000")));
        when(orderMapper.updateStatus(ORDER_ID, "IN_PROGRESS", "PENDING_RECONCILIATION"))
                .thenReturn(1);

        service.confirmReceipt(RECEIPT_ID, action("confirm-complete"), OPERATOR_ID);

        verify(statePolicy).validateOrderTransition("IN_PROGRESS", "PENDING_RECONCILIATION");
        verify(orderMapper).updateStatus(ORDER_ID, "IN_PROGRESS", "PENDING_RECONCILIATION");
        verify(orderMapper, never()).updateStatus(ORDER_ID, "IN_PROGRESS", "PARTIALLY_RECEIVED");
    }

    @Test
    void testConfirm_auditSnapshotContainsChildrenLedgerLinksAndFrozenFacts() {
        arrangeConfirm();
        List<ProjectOutsourcingReceiptItemDO> reverseOrderedItems = receiptItems();
        Collections.reverse(reverseOrderedItems);
        when(receiptItemMapper.selectListByReceiptIdForUpdate(RECEIPT_ID))
                .thenReturn(reverseOrderedItems);

        service.confirmReceipt(RECEIPT_ID, action("confirm-audit"), OPERATOR_ID);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> log =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(log.capture());
        Map<String, Object> after = log.getValue().getAfterSnapshot();
        assertNotNull(after.get("items"));
        assertNotNull(after.get("mappings"));
        assertNotNull(after.get("allocations"));
        assertNotNull(after.get("outputCosts"));
        assertEquals("CONFIRMED", after.get("status"));
        assertEquals("confirm-audit", after.get("requestId"));
        assertEquals(OPERATOR_ID, after.get("confirmedBy"));
        assertNotNull(after.get("confirmedAt"));
        List<?> items = (List<?>) after.get("items");
        Map<?, ?> output = (Map<?, ?>) items.get(0);
        Map<?, ?> consumption = (Map<?, ?>) items.get(1);
        assertEquals(OUTPUT_ITEM_ID, output.get("id"));
        assertEquals("OUT-1", output.get("materialCodeSnapshot"));
        assertEquals("Finished", output.get("materialNameSnapshot"));
        assertEquals("FG-SPEC", output.get("specModelSnapshot"));
        assertEquals("pcs", output.get("unitSnapshot"));
        assertEquals("Canonical finished warehouse", output.get("targetWarehouseName"));
        assertEquals(902L, output.get("targetStockLedgerId"));
        assertEquals("Canonical vendor warehouse", consumption.get("sourceWarehouseName"));
        assertEquals(901L, consumption.get("sourceStockLedgerId"));
        assertEquals(1, ((List<?>) after.get("mappings")).size());
        assertEquals(1, ((List<?>) after.get("allocations")).size());
        assertEquals(1, ((List<?>) after.get("outputCosts")).size());
        Map<?, ?> outputCost = (Map<?, ?>) ((List<?>) after.get("outputCosts")).get(0);
        assertEquals(new BigDecimal("2.0000"), outputCost.get("outputQuantity"));
    }

    @Test
    void testReceiptBoundaryText_requiresFormalRemarkAndLimitsUnicodeCodePoints() {
        ProjectOutsourcingReceiptCreateDTO exactLimit = createRequest()
                .setRemark(repeatCodePoint("\uD83D\uDE00", 500));
        commandValidator.validateCreateRequest(exactLimit, OPERATOR_ID);
        assertEquals(500, exactLimit.getRemark().codePointCount(0, exactLimit.getRemark().length()));
        assertThrows(IllegalArgumentException.class, () -> commandValidator.validateCreateRequest(
                createRequest().setRemark("\u3000\t"), OPERATOR_ID));
        assertThrows(IllegalArgumentException.class, () -> commandValidator.validateUpdateRequest(
                updateRequest().setRemark(" \u3000"), OPERATOR_ID));

        ProjectOutsourcingReceiptCreateDTO normalized = createRequest()
                .setReceiptNo("\u3000REC-001\u3000")
                .setRequestId("\u3000create-normalized\u3000")
                .setRemark("\u3000remark\u3000");
        arrangeCreate(normalized);

        service.createReceipt(normalized, OPERATOR_ID);

        assertEquals("REC-001", normalized.getReceiptNo());
        assertEquals("create-normalized", normalized.getRequestId());
        assertEquals("remark", normalized.getRemark());

        ProjectOutsourcingReceiptCreateDTO longNo = createRequest()
                .setReceiptNo(repeatCodePoint("\uD83D\uDE00", 65));
        assertThrows(IllegalArgumentException.class, () -> service.createReceipt(longNo, OPERATOR_ID));
        ProjectOutsourcingReceiptCreateDTO longRequest = createRequest()
                .setRequestId(repeatCodePoint("\uD83D\uDE00", 101));
        assertThrows(IllegalArgumentException.class, () -> service.createReceipt(longRequest, OPERATOR_ID));
        ProjectOutsourcingReceiptCreateDTO longRemark = createRequest()
                .setRemark(repeatCodePoint("\uD83D\uDE00", 501));
        assertThrows(IllegalArgumentException.class, () -> service.createReceipt(longRemark, OPERATOR_ID));

        ProjectOutsourcingActionDTO longReason = action("reverse-long-reason")
                .setReason(repeatCodePoint("\uD83D\uDE00", 501));
        assertThrows(IllegalArgumentException.class,
                () -> service.reverseReceipt(RECEIPT_ID, longReason, OPERATOR_ID));
    }

    @Test
    void testConfirm_rejectsCumulativeProcessedAndReturnedQuantityAboveNetAvailable() {
        arrangeConfirm();
        when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(
                Collections.singletonList(OUTPUT_ORDER_ITEM_ID)))
                .thenReturn(Collections.singletonMap(OUTPUT_ORDER_ITEM_ID, new BigDecimal("4.0000")));
        ProjectOutsourcingOrderItemDO output = outputOrderItem().setPlannedQuantity(new BigDecimal("5.0000"))
                .setCancelledQuantity(new BigDecimal("1.0000"));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Arrays.asList(output, inputOrderItem()));

        assertServiceException(() -> service.confirmReceipt(
                RECEIPT_ID, action("confirm-over"), OPERATOR_ID), OUTSOURCING_QUANTITY_EXCEEDED);

        verify(postingPlanner, never()).prepare(any(), anyList(), anyList(), anyList());
        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));
    }

    @Test
    void testConfirm_locksCanonicalFactsAndPostsEveryMutationInOneStockBatch() {
        arrangeConfirm();

        service.confirmReceipt(RECEIPT_ID, action("confirm-once"), OPERATOR_ID);

        org.mockito.InOrder locks = inOrder(commandDedupMapper, receiptMapper, orderMapper,
                orderItemMapper, receiptItemMapper, consumptionMappingMapper,
                postingPlanner, stockPostingService);
        locks.verify(receiptMapper).selectVisibleById(RECEIPT_ID);
        locks.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        locks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        locks.verify(receiptMapper).selectByIdForUpdate(RECEIPT_ID);
        locks.verify(orderItemMapper).selectListByOrderIdForUpdate(ORDER_ID);
        locks.verify(receiptItemMapper).selectListByReceiptIdForUpdate(RECEIPT_ID);
        locks.verify(consumptionMappingMapper).selectListByReceiptIdForUpdate(RECEIPT_ID);
        locks.verify(postingPlanner).prepare(any(), anyList(), anyList(), anyList());
        locks.verify(stockPostingService).postBatch(any(ProjectStockBatchPostReqDTO.class));

        ArgumentCaptor<ProjectStockBatchPostReqDTO> batch =
                ArgumentCaptor.forClass(ProjectStockBatchPostReqDTO.class);
        verify(stockPostingService, times(1)).postBatch(batch.capture());
        assertEquals("confirm-once", batch.getValue().getRequestId());
        assertEquals(2, batch.getValue().getMutations().size());
        assertMutation(batch.getValue().getMutations().get(0), "OUT", "outsourcing:600", "OSR:100:102:SRC:P", null);
        assertMutation(batch.getValue().getMutations().get(1), "IN", "WH-FINISHED", "OSR:100:101:TGT:P", null);
        verify(virtualAllocationMapper).insert(any(ProjectOutsourcingVirtualOutflowAllocationDO.class));
        verify(outputCostAllocationMapper).insert(any(ProjectOutsourcingOutputCostAllocationDO.class));
        verify(receiptMapper).markConfirmed(eq(RECEIPT_ID), eq("confirm-once"), eq(OPERATOR_ID), any());
        verify(commandDedupMapper).updatePendingToSucceeded(any(), eq(RECEIPT_ID), any(), any());
    }

    @Test
    void testConfirm_persistsCanonicalWarehouseNamesReturnedByStockBatch() {
        arrangeConfirm();

        service.confirmReceipt(RECEIPT_ID, action("confirm-canonical-names"), OPERATOR_ID);

        ArgumentCaptor<ProjectOutsourcingReceiptItemDO> persisted =
                ArgumentCaptor.forClass(ProjectOutsourcingReceiptItemDO.class);
        verify(receiptItemMapper, times(2)).updateById(persisted.capture());
        Map<Long, ProjectOutsourcingReceiptItemDO> byId = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO item : persisted.getAllValues()) {
            byId.put(item.getId(), item);
        }
        assertEquals("Canonical vendor warehouse", byId.get(CONSUMPTION_ITEM_ID).getSourceWarehouseName());
        assertEquals("Canonical finished warehouse", byId.get(OUTPUT_ITEM_ID).getTargetWarehouseName());
        assertEquals(901L, byId.get(CONSUMPTION_ITEM_ID).getSourceStockLedgerId());
        assertEquals(902L, byId.get(OUTPUT_ITEM_ID).getTargetStockLedgerId());
    }

    @Test
    void testConfirm_sameRequestAndPayloadReplaysWithoutSecondStockBatchButDifferentPayloadConflicts() {
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(receipt("DRAFT"));
        when(requestHasher.hash(any())).thenReturn("same-hash");
        doThrow(new DuplicateKeyException("dedup")).when(commandDedupMapper)
                .insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("confirm-replay", "CONFIRM_RECEIPT"))
                .thenReturn(dedup("SUCCEEDED", "same-hash"));

        service.confirmReceipt(RECEIPT_ID, action("confirm-replay"), OPERATOR_ID);
        verifyNoInteractions(stockPostingService, postingPlanner, operationLogService);

        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("confirm-conflict", "CONFIRM_RECEIPT"))
                .thenReturn(dedup("SUCCEEDED", "different-hash"));
        assertServiceException(() -> service.confirmReceipt(
                RECEIPT_ID, action("confirm-conflict"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);
        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));

        ProjectOutsourcingCommandDedupDO corrupt =
                dedup("CONFIRM_RECEIPT", "SUCCEEDED", "same-hash", "CONFIRMED");
        corrupt.setResultId(null);
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("confirm-bad-result", "CONFIRM_RECEIPT"))
                .thenReturn(corrupt);
        assertServiceException(() -> service.confirmReceipt(
                RECEIPT_ID, action("confirm-bad-result"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testConfirm_requiredPersistenceWritesMustAffectExactlyOneRow(int affectedRows) {
        arrangeConfirm();
        when(receiptItemMapper.updateById(any(ProjectOutsourcingReceiptItemDO.class)))
                .thenReturn(affectedRows);

        assertServiceException(() -> service.confirmReceipt(
                RECEIPT_ID, action("confirm-rows-" + affectedRows), OPERATOR_ID), OUTSOURCING_PERSISTENCE_FAILED);

        verify(receiptMapper, never()).markConfirmed(eq(RECEIPT_ID), any(), any(), any());
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
    }

    @Test
    void testConfirm_stockFailureAndAuditFailurePropagateForTransactionRollback() {
        arrangeConfirm();
        doThrow(exception(OUTSOURCING_STOCK_NOT_ENOUGH)).when(stockPostingService)
                .postBatch(any(ProjectStockBatchPostReqDTO.class));

        assertServiceException(() -> service.confirmReceipt(
                RECEIPT_ID, action("confirm-stock-fail"), OPERATOR_ID), OUTSOURCING_STOCK_NOT_ENOUGH);
        verifyNoInteractions(virtualAllocationMapper, outputCostAllocationMapper);
        verify(receiptMapper, never()).markConfirmed(eq(RECEIPT_ID), any(), any(), any());

        reset(stockPostingService, receiptMapper, receiptItemMapper, commandDedupMapper,
                virtualAllocationMapper, outputCostAllocationMapper, operationLogService);
        arrangeConfirm();
        doThrow(new IllegalStateException("operation log failed")).when(operationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> service.confirmReceipt(
                RECEIPT_ID, action("confirm-log-fail"), OPERATOR_ID));
        assertEquals("operation log failed", failure.getMessage());
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
    }

    @Test
    void testReverse_requiresLatestConfirmedReceiptAndUsesOnlyFrozenFactsInOneBatch() {
        arrangeReverse();

        service.reverseReceipt(RECEIPT_ID, action("reverse-one"), OPERATOR_ID);

        verify(receiptMapper).isLatestConfirmedReceiptForUpdate(ORDER_ID, RECEIPT_ID);
        verifyNoInteractions(postingPlanner);
        ArgumentCaptor<ProjectStockBatchPostReqDTO> batch =
                ArgumentCaptor.forClass(ProjectStockBatchPostReqDTO.class);
        verify(stockPostingService, times(1)).postBatch(batch.capture());
        assertEquals(2, batch.getValue().getMutations().size());
        assertMutation(batch.getValue().getMutations().get(0), "IN", "outsourcing:600",
                "OSR:100:102:SRC:R", 901L);
        assertMutation(batch.getValue().getMutations().get(1), "OUT", "WH-FINISHED",
                "OSR:100:101:TGT:R", 902L);
        assertEquals("Canonical vendor warehouse",
                batch.getValue().getMutations().get(0).getWarehouseName());
        assertEquals("Canonical finished warehouse",
                batch.getValue().getMutations().get(1).getWarehouseName());
        verify(receiptMapper).markReversed(eq(RECEIPT_ID), eq("reverse-one"), eq(OPERATOR_ID), any(),
                eq("approved"));
        verify(statePolicy).validateOrderTransition("PARTIALLY_RECEIVED", "IN_PROGRESS");
        verify(orderMapper).updateStatus(ORDER_ID, "PARTIALLY_RECEIVED", "IN_PROGRESS");

        ProjectOutsourcingReceiptDO anotherConfirmed = receipt("CONFIRMED")
                .setConfirmedAt(LocalDateTime.of(2026, 7, 28, 10, 0));
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(anotherConfirmed);
        when(receiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(anotherConfirmed);
        when(receiptMapper.isLatestConfirmedReceiptForUpdate(ORDER_ID, RECEIPT_ID)).thenReturn(false);
        assertServiceException(() -> service.reverseReceipt(
                RECEIPT_ID, action("reverse-not-latest"), OPERATOR_ID), OUTSOURCING_REVERSAL_ORDER_INVALID);
        verify(stockPostingService, times(1)).postBatch(any(ProjectStockBatchPostReqDTO.class));
    }

    @Test
    void testReverse_keepsPendingWhenRemainingOutputFactsAreComplete() {
        arrangeReverse();
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PENDING_RECONCILIATION"));
        when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.singletonMap(OUTPUT_ORDER_ITEM_ID, new BigDecimal("5.0000")));

        service.reverseReceipt(RECEIPT_ID, action("reverse-still-complete"), OPERATOR_ID);

        verify(statePolicy, never()).validateOrderTransition(any(), any());
        verify(orderMapper, never()).updateStatus(eq(ORDER_ID), any(), any());
        verifyNoInteractions(issueItemMapper);
    }

    @Test
    void testReverse_recomputesPendingOrderToPartialFromRemainingOutputFacts() {
        arrangeReverse();
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PENDING_RECONCILIATION"));
        when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.singletonMap(OUTPUT_ORDER_ITEM_ID, new BigDecimal("2.0000")));
        when(orderMapper.updateStatus(ORDER_ID, "PENDING_RECONCILIATION", "PARTIALLY_RECEIVED"))
                .thenReturn(1);

        service.reverseReceipt(RECEIPT_ID, action("reverse-to-partial"), OPERATOR_ID);

        verify(statePolicy).validateOrderTransition("PENDING_RECONCILIATION", "PARTIALLY_RECEIVED");
        verify(orderMapper).updateStatus(ORDER_ID, "PENDING_RECONCILIATION", "PARTIALLY_RECEIVED");
        verifyNoInteractions(issueItemMapper);
    }

    @Test
    void testReverse_recomputesPendingOrderToInProgressFromRemainingIssueFacts() {
        arrangeReverse();
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PENDING_RECONCILIATION"));
        when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.emptyMap());
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.singletonList(ProjectOutsourcingIssueLotFactDO.builder()
                        .issueItemId(ISSUE_ITEM_ID).orderItemId(INPUT_ORDER_ITEM_ID)
                        .issuedQuantity(new BigDecimal("1.0000")).build()));
        when(orderMapper.updateStatus(ORDER_ID, "PENDING_RECONCILIATION", "IN_PROGRESS"))
                .thenReturn(1);

        service.reverseReceipt(RECEIPT_ID, action("reverse-to-progress"), OPERATOR_ID);

        verify(statePolicy).validateOrderTransition("PENDING_RECONCILIATION", "IN_PROGRESS");
        verify(orderMapper).updateStatus(ORDER_ID, "PENDING_RECONCILIATION", "IN_PROGRESS");
    }

    @Test
    void testReverse_recomputesPendingOrderToReleasedWithoutRemainingReceiptOrIssueFacts() {
        arrangeReverse();
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PENDING_RECONCILIATION"));
        when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.emptyMap());
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.emptyList());
        when(orderMapper.updateStatus(ORDER_ID, "PENDING_RECONCILIATION", "RELEASED"))
                .thenReturn(1);

        service.reverseReceipt(RECEIPT_ID, action("reverse-to-released"), OPERATOR_ID);

        verify(statePolicy).validateOrderTransition("PENDING_RECONCILIATION", "RELEASED");
        verify(orderMapper).updateStatus(ORDER_ID, "PENDING_RECONCILIATION", "RELEASED");
    }

    @Test
    void testReverse_auditSnapshotContainsConfirmationAndReversalFacts() {
        arrangeReverse();

        service.reverseReceipt(RECEIPT_ID, action("reverse-audit"), OPERATOR_ID);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> log =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(log.capture());
        Map<String, Object> after = log.getValue().getAfterSnapshot();
        assertEquals("REVERSED", after.get("status"));
        assertEquals(LocalDateTime.of(2026, 7, 28, 10, 0), after.get("confirmedAt"));
        assertEquals("reverse-audit", after.get("reverseRequestId"));
        assertEquals(OPERATOR_ID, after.get("reversedBy"));
        assertNotNull(after.get("reversedAt"));
        assertEquals("approved", after.get("reverseReason"));
    }

    @Test
    void testDetailGetters_returnScopedOrderMappingsAndOutputCosts() {
        ProjectOutsourcingReceiptDO receipt = receipt("CONFIRMED");
        ProjectOutsourcingOrderDO order = order("PARTIALLY_RECEIVED")
                .setPlanApprovalId(801L).setVendorCodeSnapshot("V-001")
                .setVendorNameSnapshot("Vendor Frozen");
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(receipt);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order);
        when(receiptItemMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(receiptItems());
        when(consumptionMappingMapper.selectListByReceiptId(RECEIPT_ID))
                .thenReturn(Collections.singletonList(consumptionMapping()));
        when(outputCostAllocationMapper.selectListByReceiptId(RECEIPT_ID))
                .thenReturn(Collections.singletonList(outputCostAllocation()));

        assertEquals(order, service.getReceiptOrder(RECEIPT_ID));
        assertEquals(2, service.getReceiptItems(RECEIPT_ID).size());
        assertEquals(1, service.getReceiptConsumptionMappings(RECEIPT_ID).size());
        assertEquals(1, service.getReceiptOutputCostAllocations(RECEIPT_ID).size());
    }

    @Test
    void testDetailGetters_invisibleReceiptReturnsNoChildrenOrOrderFacts() {
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(null);

        assertEquals(null, service.getReceiptOrder(RECEIPT_ID));
        assertEquals(Collections.emptyList(), service.getReceiptItems(RECEIPT_ID));
        assertEquals(Collections.emptyList(), service.getReceiptConsumptionMappings(RECEIPT_ID));
        assertEquals(Collections.emptyList(), service.getReceiptOutputCostAllocations(RECEIPT_ID));

        verifyNoInteractions(orderMapper, receiptItemMapper, consumptionMappingMapper,
                outputCostAllocationMapper);
    }

    @Test
    void testControllerDraftDetail_delegatesScopedGettersAndReturnsPersistedMappings() {
        ProjectOutsourcingReceiptService scopedService = mock(ProjectOutsourcingReceiptService.class);
        ProjectOutsourcingReceiptController controller = new ProjectOutsourcingReceiptController();
        ReflectionTestUtils.setField(controller, "receiptService", scopedService);
        when(scopedService.getReceipt(RECEIPT_ID)).thenReturn(receipt("DRAFT"));
        when(scopedService.getReceiptOrder(RECEIPT_ID)).thenReturn(order("PARTIALLY_RECEIVED")
                .setOrderNo("OS-001").setPlanApprovalId(801L).setVendorId(600L)
                .setVendorCodeSnapshot("V-001").setVendorNameSnapshot("Vendor Frozen")
                .setOrderType("PROCESSING").setCurrency("CNY"));
        when(scopedService.getReceiptItems(RECEIPT_ID)).thenReturn(receiptItems());
        when(scopedService.getReceiptConsumptionMappings(RECEIPT_ID))
                .thenReturn(Collections.singletonList(consumptionMapping()));
        when(scopedService.getReceiptOutputCostAllocations(RECEIPT_ID))
                .thenReturn(Collections.emptyList());

        CommonResult<ProjectOutsourcingReceiptRespVO> result = controller.getReceipt(RECEIPT_ID);

        ProjectOutsourcingReceiptRespVO detail = result.getData();
        assertEquals("OS-001", detail.getOrderNo());
        assertEquals(801L, detail.getPlanApprovalId());
        assertEquals(600L, detail.getVendorId());
        assertEquals("V-001", detail.getVendorCodeSnapshot());
        assertEquals("Vendor Frozen", detail.getVendorNameSnapshot());
        assertEquals(2, detail.getItems().size());
        assertEquals(1, detail.getConsumptionMappings().size());
        assertEquals(OUTPUT_ITEM_ID,
                detail.getConsumptionMappings().get(0).getOutputReceiptItemId());
        assertEquals(Collections.emptyList(), detail.getOutputCostAllocations());
    }

    @Test
    void testControllerConfirmedDetail_returnsFrozenOutputCostAllocations() {
        ProjectOutsourcingReceiptService scopedService = mock(ProjectOutsourcingReceiptService.class);
        ProjectOutsourcingReceiptController controller = new ProjectOutsourcingReceiptController();
        ReflectionTestUtils.setField(controller, "receiptService", scopedService);
        when(scopedService.getReceipt(RECEIPT_ID)).thenReturn(receipt("CONFIRMED"));
        when(scopedService.getReceiptItems(RECEIPT_ID)).thenReturn(Collections.emptyList());
        when(scopedService.getReceiptConsumptionMappings(RECEIPT_ID)).thenReturn(Collections.emptyList());
        when(scopedService.getReceiptOutputCostAllocations(RECEIPT_ID))
                .thenReturn(Collections.singletonList(outputCostAllocation()));

        ProjectOutsourcingReceiptRespVO detail = controller.getReceipt(RECEIPT_ID).getData();

        assertEquals(1, detail.getOutputCostAllocations().size());
        assertEquals(new BigDecimal("2.0000"),
                detail.getOutputCostAllocations().get(0).getOutputQuantity());
    }

    @Test
    void testReverse_confirmedReconciliationRejectsAfterCanonicalLocksBeforeStockWrite() {
        ProjectOutsourcingReceiptDO confirmed = receipt("CONFIRMED")
                .setConfirmedAt(LocalDateTime.of(2026, 7, 28, 10, 0));
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(confirmed);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PARTIALLY_RECEIVED"));
        when(receiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(confirmed);
        when(childFactGuardMapper.hasConfirmedReconciliationForUpdate(ORDER_ID)).thenReturn(true);

        assertServiceException(() -> service.reverseReceipt(
                RECEIPT_ID, action("reverse-blocked"), OPERATOR_ID), OUTSOURCING_REVERSAL_ORDER_INVALID);

        org.mockito.InOrder locks = inOrder(
                commandDedupMapper, receiptMapper, orderMapper, childFactGuardMapper);
        locks.verify(receiptMapper).selectVisibleById(RECEIPT_ID);
        locks.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        locks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        locks.verify(receiptMapper).selectByIdForUpdate(RECEIPT_ID);
        locks.verify(childFactGuardMapper).hasConfirmedReconciliationForUpdate(ORDER_ID);
        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));
        verify(receiptMapper, never()).markReversed(any(), any(), any(), any(), any());
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testReverse_frozenFactsOrAuditFailurePropagatesWithoutReportingSuccess() {
        arrangeReverse();
        when(outputCostAllocationMapper.selectListByReceiptIdForUpdate(RECEIPT_ID))
                .thenReturn(Collections.emptyList());
        assertServiceException(() -> service.reverseReceipt(
                RECEIPT_ID, action("reverse-missing-facts"), OPERATOR_ID), OUTSOURCING_PERSISTENCE_FAILED);
        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));

        reset(outputCostAllocationMapper, stockPostingService, receiptMapper, commandDedupMapper,
                operationLogService);
        arrangeReverse();
        doThrow(new IllegalStateException("reverse log failed")).when(operationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> service.reverseReceipt(
                RECEIPT_ID, action("reverse-log-fail"), OPERATOR_ID));
        assertEquals("reverse log failed", failure.getMessage());
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
    }

    private void arrangeCreate() {
        arrangeCreate(createRequest());
    }

    private void arrangeCreate(ProjectOutsourcingReceiptCreateDTO request) {
        when(orderMapper.selectByIdForUpdate(request.getOrderId())).thenReturn(order("IN_PROGRESS"));
        lenient().when(orderItemMapper.selectListByOrderIdForUpdate(request.getOrderId())).thenReturn(orderItems());
        lenient().when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-FINISHED"))
                .thenReturn(ProjectStockBalanceDO.builder().id(990L).projectId(PROJECT_ID)
                        .materialId(INPUT_MATERIAL_ID).warehouseCode("WH-FINISHED").build());
        lenient().when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-REPAIR"))
                .thenReturn(ProjectStockBalanceDO.builder().id(991L).projectId(PROJECT_ID)
                        .materialId(INPUT_MATERIAL_ID).warehouseCode("WH-REPAIR").build());
        when(receiptMapper.insert(any(ProjectOutsourcingReceiptDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingReceiptDO.class).setId(RECEIPT_ID);
            return 1;
        });
        doAnswer(invocation -> {
            ProjectOutsourcingReceiptItemDO item = invocation.getArgument(0);
            item.setId("PROCESSED_OUTPUT".equals(item.getItemType()) ? OUTPUT_ITEM_ID : CONSUMPTION_ITEM_ID);
            return 1;
        }).when(receiptItemMapper).insert(any(ProjectOutsourcingReceiptItemDO.class));
        lenient().when(consumptionMappingMapper.insert(any(ProjectOutsourcingReceiptConsumptionMappingDO.class)))
                .thenReturn(1);
    }

    private void arrangeConfirm() {
        ProjectOutsourcingReceiptDO draft = receipt("DRAFT");
        lenient().when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(draft);
        lenient().when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("IN_PROGRESS"));
        lenient().when(receiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draft);
        lenient().when(receiptItemMapper.selectListByReceiptIdForUpdate(RECEIPT_ID)).thenReturn(receiptItems());
        lenient().when(consumptionMappingMapper.selectListByReceiptIdForUpdate(RECEIPT_ID))
                .thenReturn(Collections.singletonList(consumptionMapping()));
        lenient().when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        lenient().when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.emptyMap());
        lenient().when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-FINISHED"))
                .thenReturn(ProjectStockBalanceDO.builder().id(990L).projectId(PROJECT_ID)
                        .warehouseCode("WH-FINISHED").warehouseName("Finished warehouse").build());
        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = preparedPosting();
        lenient().when(postingPlanner.prepare(any(), anyList(), anyList(), anyList())).thenReturn(prepared);
        lenient().when(postingPlanner.buildOutputCostRows(eq(prepared), anyList()))
                .thenReturn(Collections.singletonList(outputCostAllocation()));
        lenient().when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenAnswer(invocation ->
                postResult(invocation.getArgument(0, ProjectStockBatchPostReqDTO.class).getRequestId()));
        lenient().when(requestHasher.hash(any())).thenReturn("confirm-hash");
        lenient().when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingCommandDedupDO.class).setId(801L);
            return 1;
        });
        lenient().when(receiptItemMapper.updateLedgerLinks(CONSUMPTION_ITEM_ID, 901L, null)).thenReturn(1);
        lenient().when(receiptItemMapper.updateLedgerLinks(OUTPUT_ITEM_ID, null, 902L)).thenReturn(1);
        lenient().when(receiptItemMapper.updateById(any(ProjectOutsourcingReceiptItemDO.class))).thenReturn(1);
        lenient().when(virtualAllocationMapper.insert(any(ProjectOutsourcingVirtualOutflowAllocationDO.class))).thenReturn(1);
        lenient().when(outputCostAllocationMapper.insert(any(ProjectOutsourcingOutputCostAllocationDO.class))).thenReturn(1);
        lenient().when(receiptMapper.markConfirmed(eq(RECEIPT_ID), any(), eq(OPERATOR_ID), any())).thenReturn(1);
        lenient().when(orderMapper.updateStatus(ORDER_ID, "IN_PROGRESS", "PARTIALLY_RECEIVED")).thenReturn(1);
        lenient().when(commandDedupMapper.updatePendingToSucceeded(any(), eq(RECEIPT_ID), any(), any())).thenReturn(1);
    }

    private void arrangeReverse() {
        ProjectOutsourcingReceiptDO confirmed = receipt("CONFIRMED")
                .setConfirmedAt(LocalDateTime.of(2026, 7, 28, 10, 0));
        when(receiptMapper.selectVisibleById(RECEIPT_ID)).thenReturn(confirmed);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PARTIALLY_RECEIVED"));
        when(receiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(confirmed);
        when(receiptMapper.isLatestConfirmedReceiptForUpdate(ORDER_ID, RECEIPT_ID)).thenReturn(true);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(orderItems());
        when(receiptItemMapper.selectListByReceiptIdForUpdate(RECEIPT_ID)).thenReturn(receiptItemsWithLedgers());
        when(consumptionMappingMapper.selectListByReceiptIdForUpdate(RECEIPT_ID))
                .thenReturn(Collections.singletonList(consumptionMapping()));
        when(virtualAllocationMapper.selectListByReceiptIdForUpdate(RECEIPT_ID))
                .thenReturn(Collections.singletonList(virtualAllocation()));
        when(outputCostAllocationMapper.selectListByReceiptIdForUpdate(RECEIPT_ID))
                .thenReturn(Collections.singletonList(outputCostAllocation()));
        when(requestHasher.hash(any())).thenReturn("reverse-hash");
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingCommandDedupDO.class).setId(802L);
            return 1;
        });
        lenient().when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenAnswer(invocation ->
                reversePostResult(invocation.getArgument(0, ProjectStockBatchPostReqDTO.class).getRequestId()));
        lenient().when(receiptMapper.markReversed(
                eq(RECEIPT_ID), any(), eq(OPERATOR_ID), any(), any())).thenReturn(1);
        lenient().when(receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.emptyMap());
        lenient().when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(anyList()))
                .thenReturn(Collections.singletonList(ProjectOutsourcingIssueLotFactDO.builder()
                        .issueItemId(ISSUE_ITEM_ID).orderItemId(INPUT_ORDER_ITEM_ID)
                        .issuedQuantity(new BigDecimal("2.0000")).build()));
        lenient().when(orderMapper.updateStatus(ORDER_ID, "PARTIALLY_RECEIVED", "IN_PROGRESS")).thenReturn(1);
        lenient().when(commandDedupMapper.updatePendingToSucceeded(any(), eq(RECEIPT_ID), any(), any())).thenReturn(1);
    }

    private ProjectOutsourcingReceiptCreateDTO createRequest() {
        ProjectOutsourcingConsumptionDTO consumption = new ProjectOutsourcingConsumptionDTO()
                .setIssueItemId(ISSUE_ITEM_ID).setQuantity(new BigDecimal("2.0000"));
        ProjectOutsourcingReceiptItemDTO output = new ProjectOutsourcingReceiptItemDTO()
                .setOrderItemId(OUTPUT_ORDER_ITEM_ID).setItemType("PROCESSED_OUTPUT")
                .setQuantity(new BigDecimal("2.0000")).setTargetWarehouseCode("WH-FINISHED")
                .setConsumptions(Collections.singletonList(consumption));
        ProjectOutsourcingReceiptItemDTO input = new ProjectOutsourcingReceiptItemDTO()
                .setOrderItemId(INPUT_ORDER_ITEM_ID).setItemType("INPUT_CONSUMPTION")
                .setQuantity(new BigDecimal("2.0000"));
        return new ProjectOutsourcingReceiptCreateDTO().setReceiptNo("REC-001").setOrderId(ORDER_ID)
                .setRequestId("create-1").setRemark("receipt").setItems(Arrays.asList(output, input));
    }

    private ProjectOutsourcingReceiptCreateDTO createRequestWithSingleItem(String type, Long orderItemId,
                                                                            String targetWarehouseCode) {
        return new ProjectOutsourcingReceiptCreateDTO().setReceiptNo("REC-002").setOrderId(ORDER_ID)
                .setRequestId("create-single").setRemark("receipt")
                .setItems(Collections.singletonList(new ProjectOutsourcingReceiptItemDTO()
                        .setOrderItemId(orderItemId).setItemType(type).setQuantity(new BigDecimal("1.0000"))
                        .setTargetWarehouseCode(targetWarehouseCode)));
    }

    private ProjectOutsourcingReceiptUpdateDTO updateRequest() {
        return new ProjectOutsourcingReceiptUpdateDTO().setId(RECEIPT_ID).setRequestId("update-1")
                .setRemark("updated").setItems(createRequest().getItems());
    }

    private ProjectOutsourcingActionDTO action(String requestId) {
        return ProjectOutsourcingActionDTO.builder().requestId(requestId).reason("approved").build();
    }

    private ProjectOutsourcingOrderDO order(String status) {
        return ProjectOutsourcingOrderDO.builder().id(ORDER_ID).projectId(PROJECT_ID).vendorId(600L)
                .vendorNameSnapshot("Vendor A").status(status).build();
    }

    private List<ProjectOutsourcingOrderItemDO> orderItems() {
        return Arrays.asList(outputOrderItem(), inputOrderItem());
    }

    private ProjectOutsourcingOrderItemDO outputOrderItem() {
        return ProjectOutsourcingOrderItemDO.builder().id(OUTPUT_ORDER_ITEM_ID).orderId(ORDER_ID)
                .itemRole("OUTPUT").materialId(OUTPUT_MATERIAL_ID).materialCodeSnapshot("OUT-1")
                .materialNameSnapshot("Finished").unitSnapshot("pcs")
                .plannedQuantity(new BigDecimal("5.0000")).cancelledQuantity(BigDecimal.ZERO).build();
    }

    private ProjectOutsourcingOrderItemDO inputOrderItem() {
        return ProjectOutsourcingOrderItemDO.builder().id(INPUT_ORDER_ITEM_ID).orderId(ORDER_ID)
                .itemRole("INPUT").materialId(INPUT_MATERIAL_ID).materialCodeSnapshot("IN-1")
                .materialNameSnapshot("Material").unitSnapshot("kg")
                .plannedQuantity(new BigDecimal("5.0000")).cancelledQuantity(BigDecimal.ZERO).build();
    }

    private ProjectOutsourcingReceiptDO receipt(String status) {
        ProjectOutsourcingReceiptDO receipt = ProjectOutsourcingReceiptDO.builder()
                .id(RECEIPT_ID).receiptNo("REC-001").orderId(ORDER_ID)
                .projectId(PROJECT_ID).status(status).build();
        receipt.setTenantId(TENANT_ID);
        return receipt;
    }

    private List<ProjectOutsourcingReceiptItemDO> receiptItems() {
        ProjectOutsourcingReceiptItemDO output = ProjectOutsourcingReceiptItemDO.builder()
                .id(OUTPUT_ITEM_ID).receiptId(RECEIPT_ID).orderItemId(OUTPUT_ORDER_ITEM_ID)
                .itemType("PROCESSED_OUTPUT").materialId(OUTPUT_MATERIAL_ID)
                .materialCodeSnapshot("OUT-1").materialNameSnapshot("Finished")
                .specModelSnapshot("FG-SPEC").unitSnapshot("pcs")
                .quantity(new BigDecimal("2.0000")).targetWarehouseCode("WH-FINISHED")
                .targetWarehouseName("Finished warehouse").build();
        ProjectOutsourcingReceiptItemDO input = ProjectOutsourcingReceiptItemDO.builder()
                .id(CONSUMPTION_ITEM_ID).receiptId(RECEIPT_ID).orderItemId(INPUT_ORDER_ITEM_ID)
                .itemType("INPUT_CONSUMPTION").materialId(INPUT_MATERIAL_ID)
                .materialCodeSnapshot("IN-1").materialNameSnapshot("Material")
                .specModelSnapshot("RM-SPEC").unitSnapshot("kg")
                .quantity(new BigDecimal("2.0000")).sourceWarehouseCode("outsourcing:600")
                .sourceWarehouseName("Vendor A").build();
        return Arrays.asList(output, input);
    }

    private List<ProjectOutsourcingReceiptItemDO> receiptItemsWithLedgers() {
        List<ProjectOutsourcingReceiptItemDO> items = receiptItems();
        items.get(0).setTargetStockLedgerId(902L);
        items.get(0).setTargetWarehouseName("Canonical finished warehouse");
        items.get(1).setSourceStockLedgerId(901L);
        items.get(1).setSourceWarehouseName("Canonical vendor warehouse");
        return items;
    }

    @Test
    void testReverse_rejectsOutputCostSegmentsThatDoNotReconcileToVirtualAllocation() {
        arrangeReverse();
        ProjectOutsourcingOutputCostAllocationDO incomplete = outputCostAllocation()
                .setAllocatedInputQuantity(new BigDecimal("1.0000"))
                .setAllocatedInputCost(new BigDecimal("31.00"));
        when(outputCostAllocationMapper.selectListByReceiptIdForUpdate(RECEIPT_ID))
                .thenReturn(Collections.singletonList(incomplete));

        assertServiceException(() -> service.reverseReceipt(
                RECEIPT_ID, action("reverse-incomplete-segments"), OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));
        verify(receiptMapper, never()).markReversed(any(), any(), any(), any(), any());
    }

    private ProjectOutsourcingReceiptConsumptionMappingDO consumptionMapping() {
        ProjectOutsourcingReceiptConsumptionMappingDO mapping =
                ProjectOutsourcingReceiptConsumptionMappingDO.builder().id(701L)
                .receiptId(RECEIPT_ID)
                .outputReceiptItemId(OUTPUT_ITEM_ID).sortNo(0).sourceIssueItemId(ISSUE_ITEM_ID)
                .quantity(new BigDecimal("2.0000")).build();
        mapping.setTenantId(TENANT_ID);
        return mapping;
    }

    private ProjectOutsourcingVirtualOutflowAllocationDO virtualAllocation() {
        return ProjectOutsourcingVirtualOutflowAllocationDO.builder().id(711L).outflowType("OUTSOURCING_RECEIPT")
                .outflowId(RECEIPT_ID).outflowItemId(CONSUMPTION_ITEM_ID).sourceIssueItemId(ISSUE_ITEM_ID)
                .sourceStockLedgerId(6011L).quantity(new BigDecimal("2.0000"))
                .unitCost(new BigDecimal("31.00")).amount(new BigDecimal("62.00")).build();
    }

    private ProjectOutsourcingOutputCostAllocationDO outputCostAllocation() {
        return ProjectOutsourcingOutputCostAllocationDO.builder().id(721L)
                .outputReceiptItemId(OUTPUT_ITEM_ID).consumptionAllocationId(711L)
                .allocatedInputQuantity(new BigDecimal("2.0000")).allocatedInputCost(new BigDecimal("62.00"))
                .outputQuantity(new BigDecimal("2.0000")).serviceGrossAmount(new BigDecimal("20.00"))
                .serviceNetAmount(new BigDecimal("18.00")).serviceTaxAmount(new BigDecimal("2.00"))
                .outputUnitCost(new BigDecimal("40.00")).roundingRemainder(BigDecimal.ZERO).build();
    }

    private ProjectOutsourcingReceiptPostingPlanner.PreparedPosting preparedPosting() {
        List<ProjectStockMutationDTO> mutations = Arrays.asList(
                mutation(INPUT_MATERIAL_ID, "OUT", "outsourcing:600", new BigDecimal("31.00"),
                        "OSR:100:102:SRC:P", null),
                mutation(OUTPUT_MATERIAL_ID, "IN", "WH-FINISHED", new BigDecimal("40.00"),
                        "OSR:100:101:TGT:P", null));
        return ProjectOutsourcingReceiptPostingPlanner.PreparedPosting.builder()
                .stockMutations(mutations)
                .virtualAllocations(Collections.singletonList(virtualAllocation()))
                .build();
    }

    private ProjectStockMutationDTO mutation(Long materialId, String direction, String warehouseCode,
                                              BigDecimal unitPrice, String key, Long reverseSourceLedgerId) {
        return ProjectStockMutationDTO.builder().materialId(materialId).projectId(PROJECT_ID)
                .warehouseCode(warehouseCode).direction(direction).quantity(new BigDecimal("2.0000"))
                .unit("IN".equals(direction) ? "pcs" : "kg").unitPrice(unitPrice)
                .amount(unitPrice.multiply(new BigDecimal("2.0000"))).idempotencyKey(key)
                .reverseSourceLedgerId(reverseSourceLedgerId).build();
    }

    private ProjectStockBatchPostResultDTO postResult(String requestId) {
        Map<String, Long> ids = new LinkedHashMap<>();
        ids.put("OSR:100:102:SRC:P", 901L);
        ids.put("OSR:100:101:TGT:P", 902L);
        Map<String, String> warehouseNames = new LinkedHashMap<>();
        warehouseNames.put("OSR:100:102:SRC:P", "Canonical vendor warehouse");
        warehouseNames.put("OSR:100:101:TGT:P", "Canonical finished warehouse");
        return ProjectStockBatchPostResultDTO.builder().requestId(requestId)
                .ledgerIds(Arrays.asList(901L, 902L)).ledgerIdByIdempotencyKey(ids)
                .warehouseNameByIdempotencyKey(warehouseNames).build();
    }

    private ProjectStockBatchPostResultDTO reversePostResult(String requestId) {
        Map<String, Long> ids = new LinkedHashMap<>();
        ids.put("OSR:100:102:SRC:R", 903L);
        ids.put("OSR:100:101:TGT:R", 904L);
        Map<String, String> warehouseNames = new LinkedHashMap<>();
        warehouseNames.put("OSR:100:102:SRC:R", "Canonical vendor warehouse");
        warehouseNames.put("OSR:100:101:TGT:R", "Canonical finished warehouse");
        return ProjectStockBatchPostResultDTO.builder().requestId(requestId)
                .ledgerIds(Arrays.asList(903L, 904L)).ledgerIdByIdempotencyKey(ids)
                .warehouseNameByIdempotencyKey(warehouseNames).build();
    }

    private ProjectOutsourcingCommandDedupDO dedup(String status, String hash) {
        return dedup("CONFIRM_RECEIPT", status, hash, "CONFIRMED");
    }

    private ProjectOutsourcingCommandDedupDO dedup(String action, String status, String hash,
                                                    String resultStatus) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("receiptId", RECEIPT_ID);
        result.put("status", resultStatus);
        ProjectOutsourcingCommandDedupDO command = ProjectOutsourcingCommandDedupDO.builder()
                .id(801L).requestId("request")
                .action(action).businessType("OUTSOURCING_RECEIPT").businessId(RECEIPT_ID)
                .requestHash(hash).status(status).resultId(RECEIPT_ID).resultJson(result).build();
        command.setTenantId(TENANT_ID);
        return command;
    }

    private static Stream<Object> deserializedReceiptIds() {
        return Stream.of(Integer.valueOf(100), Long.valueOf(100L), new BigDecimal("100"));
    }

    private static String repeatCodePoint(String value, int count) {
        return String.join("", Collections.nCopies(count, value));
    }

    private void assertMutation(ProjectStockMutationDTO mutation, String direction, String warehouseCode,
                                String idempotencyKey, Long reverseSourceLedgerId) {
        assertEquals(direction, mutation.getDirection());
        assertEquals(warehouseCode, mutation.getWarehouseCode());
        assertEquals(idempotencyKey, mutation.getIdempotencyKey());
        assertEquals(reverseSourceLedgerId, mutation.getReverseSourceLedgerId());
    }

    @SuppressWarnings("unchecked")
    private static <T> ArgumentCaptor<List<T>> listCaptor() {
        return ArgumentCaptor.forClass((Class) List.class);
    }

}
