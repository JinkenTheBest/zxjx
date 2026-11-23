package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingChildFactGuardMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVendorMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderItemRoleEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderStatusEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderTypeEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingSettlementBasisEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingVendorStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingOrderPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import cn.iocoder.yudao.module.project.service.plan.ProjectOutsourcingPlanGateService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_DISABLED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectOutsourcingOrderServiceImplTest extends BaseMockitoUnitTest {

    private static final Long ORDER_ID = 100L;
    private static final Long PROJECT_ID = 200L;
    private static final Long PLAN_ID = 700L;
    private static final Long VENDOR_ID = 800L;
    private static final Long OPERATOR_ID = 900L;
    private static final String RELEASE_ACTION = "RELEASE_ORDER";
    private static final String CANCEL_ACTION = "CANCEL_ORDER";

    @InjectMocks
    private ProjectOutsourcingOrderServiceImpl service;

    @Mock
    private ProjectOutsourcingOrderMapper orderMapper;
    @Mock
    private ProjectOutsourcingOrderItemMapper itemMapper;
    @Mock
    private ProjectOutsourcingVendorMapper vendorMapper;
    @Mock
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Mock
    private ProjectOutsourcingChildFactGuardMapper childFactGuardMapper;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private ProjectOutsourcingPlanGateService planGateService;
    @Mock
    private ProjectOutsourcingProjectProductService projectProductService;
    @Mock
    private ProjectOutsourcingStatePolicy statePolicy;
    @Spy
    private ProjectOutsourcingOrderPolicy orderPolicy = new ProjectOutsourcingOrderPolicy();
    @Mock
    private ProjectOutsourcingRequestHasher requestHasher;
    @Mock
    private ProjectOperationLogService operationLogService;

    @Test
    void repairDraftRetainsLineIdentityAndRejectsChangingItsSavedTaxRate() {
        ProjectOutsourcingOrderDO current = draftOrder();
        current.setOrderType("REPAIR");
        current.setVirtualFlow(true);
        current.setProductUnitSnapshot("台");
        ProjectOutsourcingOrderItemDO savedInput = ProjectOutsourcingOrderItemDO.builder()
                .id(301L).itemRole("INPUT").taxRate(new BigDecimal("13.00000000")).build();
        ProjectOutsourcingOrderItemDO savedOutput = ProjectOutsourcingOrderItemDO.builder()
                .id(302L).itemRole("OUTPUT").taxRate(BigDecimal.ZERO).returnOfItemId(301L).build();
        when(orderMapper.selectById(ORDER_ID)).thenReturn(current);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID)).thenReturn(activeVendor(VENDOR_ID, "V", "维修商"));
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Arrays.asList(savedInput, savedOutput));
        when(orderMapper.updateById(any(ProjectOutsourcingOrderDO.class))).thenReturn(1);
        when(itemMapper.updateById(any(ProjectOutsourcingOrderItemDO.class))).thenReturn(1);

        ProjectOutsourcingOrderSaveDTO request = saveRequest();
        request.setId(ORDER_ID);
        request.setOrderType("REPAIR");
        ProjectOutsourcingOrderItemDTO input = request.getItems().get(0);
        input.setId(301L);
        input.setMaterialId(null);
        input.setSettlementBasis("REPAIRED_RETURN");
        input.setTaxIncludedUnitPrice(new BigDecimal("113"));
        input.setTaxRate(null);
        ProjectOutsourcingOrderItemDTO output = request.getItems().get(1);
        output.setId(302L);
        output.setReturnOfItemId(301L);
        output.setMaterialId(null);
        output.setSettlementBasis("FIXED");
        output.setPlannedQuantity(input.getPlannedQuantity());
        output.setTaxRate(BigDecimal.ZERO);
        service.updateOrder(request, OPERATOR_ID);

        Map<Long, ProjectOutsourcingOrderItemDO> written = capturedUpdatedItems(2);
        assertEquals(new BigDecimal("100.00000000"), written.get(301L).getNetUnitPrice());
        assertEquals(savedInput.getTaxRate(), written.get(301L).getTaxRate());
        assertEquals(301L, written.get(302L).getReturnOfItemId());
        verify(itemMapper, never()).insert(any(ProjectOutsourcingOrderItemDO.class));

        input.setTaxRate(BigDecimal.ZERO);
        ServiceException failure = assertThrows(ServiceException.class, () -> service.updateOrder(request, OPERATOR_ID));
        assertTrue(failure.getMessage().contains("已保存的正税率不可修改"));
        verify(itemMapper, times(2)).updateById(any(ProjectOutsourcingOrderItemDO.class));
    }

    @Test
    void testCreateOrder_derivesDraftIdentityAndLocksTargetPlanThenVendor() {
        ProjectOutsourcingOrderSaveDTO request = saveRequest();
        request.getItems().get(0).setId(999L);
        ProjectPlanApprovalDO plan = approvedPlan(PLAN_ID, PROJECT_ID);
        ProjectOutsourcingVendorDO vendor = activeVendor(VENDOR_ID, "V-LOCK", "Locked Vendor");
        when(planGateService.validateApprovedOutsourcingPlanForUpdate(PLAN_ID, PROJECT_ID)).thenReturn(plan);
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID)).thenReturn(vendor);
        when(materialMapper.selectById(10L))
                .thenReturn(material(10L, "M-10", "Output Material", "S-10", "piece"));
        when(materialMapper.selectById(20L))
                .thenReturn(material(20L, "M-20", "Input Material", "S-20", "kg"));
        when(orderMapper.insert(any(ProjectOutsourcingOrderDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingOrderDO.class).setId(ORDER_ID);
            return 1;
        });
        List<Long> itemIdsAtInsert = new ArrayList<>();
        doAnswer(invocation -> {
            ProjectOutsourcingOrderItemDO item = invocation.getArgument(0);
            itemIdsAtInsert.add(item.getId());
            assertEquals(ORDER_ID, item.getOrderId());
            assertDecimal("0.0000", item.getSettlementQuantity());
            if (item.getMaterialId().equals(10L)) {
                assertMaterialSnapshot(item, "M-10", "Output Material", "S-10", "piece");
            } else {
                assertMaterialSnapshot(item, "M-20", "Input Material", "S-20", "kg");
            }
            item.setId(300L + itemIdsAtInsert.size());
            return 1;
        }).when(itemMapper).insert(any(ProjectOutsourcingOrderItemDO.class));

        Long result = service.createOrder(request, OPERATOR_ID);

        assertEquals(ORDER_ID, result);
        assertEquals(Arrays.asList(null, null), itemIdsAtInsert);
        InOrder locks = inOrder(planGateService, vendorMapper, orderMapper);
        locks.verify(planGateService).validateApprovedOutsourcingPlanForUpdate(PLAN_ID, PROJECT_ID);
        locks.verify(vendorMapper).selectByIdForUpdate(VENDOR_ID);
        locks.verify(orderMapper).insert(any(ProjectOutsourcingOrderDO.class));
        ArgumentCaptor<ProjectOutsourcingOrderDO> orderCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderDO.class);
        verify(orderMapper).insert(orderCaptor.capture());
        ProjectOutsourcingOrderDO inserted = orderCaptor.getValue();
        assertEquals(ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus(), inserted.getStatus());
        assertEquals("CNY", inserted.getCurrency());
        assertEquals("V-LOCK", inserted.getVendorCodeSnapshot());
        assertEquals("Locked Vendor", inserted.getVendorNameSnapshot());
        assertNull(inserted.getReleasedBy());
        assertNull(inserted.getReleasedAt());

        ProjectOperationLogCreateReqDTO log = captureLog();
        assertEquals("project_outsourcing_order", log.getObjectCode());
        assertEquals(ORDER_ID, log.getBizId());
        assertEquals(PROJECT_ID, log.getProjectId());
        assertEquals("outsourcing_order_create", log.getActionType());
        assertEquals("创建外协订单", log.getActionName());
        assertNull(log.getReason());
        assertEquals(OPERATOR_ID, log.getOperatorUserId());
        assertTrue(log.getBeforeSnapshot().isEmpty());
        assertCompleteOrderSnapshot(log.getAfterSnapshot());
        assertCompleteItemsSnapshot(log.getAfterSnapshot(), 2);
        List<Map<String, Object>> afterItems = snapshotItems(log.getAfterSnapshot());
        assertEquals(301L, afterItems.get(0).get("id"));
        assertEquals(ORDER_ID, afterItems.get(0).get("orderId"));
        assertEquals(ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole(), afterItems.get(0).get("itemRole"));
        assertEquals(20L, afterItems.get(0).get("materialId"));
        assertEquals("M-20", afterItems.get(0).get("materialCodeSnapshot"));
        assertEquals("Input Material", afterItems.get(0).get("materialNameSnapshot"));
        assertEquals("S-20", afterItems.get(0).get("specModelSnapshot"));
        assertEquals("kg", afterItems.get(0).get("unitSnapshot"));
        assertDecimal("5.0000", (BigDecimal) afterItems.get(0).get("plannedQuantity"));
        assertEquals(ProjectOutsourcingSettlementBasisEnum.FIXED.getBasis(),
                afterItems.get(0).get("settlementBasis"));
        assertDecimal("100.00", (BigDecimal) afterItems.get(0).get("taxIncludedUnitPrice"));
        assertDecimal("13.0000", (BigDecimal) afterItems.get(0).get("taxRate"));
        assertEquals(302L, afterItems.get(1).get("id"));
        assertEquals(ORDER_ID, afterItems.get(1).get("orderId"));
        assertEquals(ProjectOutsourcingOrderItemRoleEnum.OUTPUT.getRole(), afterItems.get(1).get("itemRole"));
        assertEquals(10L, afterItems.get(1).get("materialId"));
        assertEquals("M-10", afterItems.get(1).get("materialCodeSnapshot"));
        assertDecimal("3.0000", (BigDecimal) afterItems.get(1).get("plannedQuantity"));
    }

    @Test
    void testUpdateOrder_rebindLocksNewPlanAndVendorBeforeDraftOrder() {
        ProjectOutsourcingOrderDO current = draftOrder();
        ProjectOutsourcingOrderSaveDTO request = saveRequest();
        request.setId(ORDER_ID);
        request.setPlanApprovalId(PLAN_ID + 1);
        request.setVendorId(VENDOR_ID + 1);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(current);
        when(planGateService.validateApprovedOutsourcingPlanForUpdate(PLAN_ID + 1, PROJECT_ID))
                .thenReturn(approvedPlan(PLAN_ID + 1, PROJECT_ID));
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID + 1))
                .thenReturn(activeVendor(VENDOR_ID + 1, "V-NEW", "New Vendor"));
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(materialMapper.selectById(10L))
                .thenReturn(material(10L, "M-10", "Output Material", "S-10", "piece"));
        when(materialMapper.selectById(20L))
                .thenReturn(material(20L, "M-20", "Input Material", "S-20", "kg"));
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Collections.singletonList(
                orderItem(301L, "INPUT", 20L, "5.0000", "FIXED", null)));
        when(orderMapper.updateById(any(ProjectOutsourcingOrderDO.class))).thenReturn(1);
        when(itemMapper.deleteByOrderId(ORDER_ID)).thenReturn(1);
        long[] nextItemId = {401L};
        when(itemMapper.insert(any(ProjectOutsourcingOrderItemDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingOrderItemDO.class).setId(nextItemId[0]++);
            return 1;
        });

        service.updateOrder(request, OPERATOR_ID);

        InOrder locks = inOrder(planGateService, vendorMapper, orderMapper);
        locks.verify(planGateService).validateApprovedOutsourcingPlanForUpdate(PLAN_ID + 1, PROJECT_ID);
        locks.verify(vendorMapper).selectByIdForUpdate(VENDOR_ID + 1);
        locks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        ArgumentCaptor<ProjectOutsourcingOrderDO> orderCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderDO.class);
        verify(orderMapper).updateById(orderCaptor.capture());
        assertEquals(PLAN_ID + 1, orderCaptor.getValue().getPlanApprovalId());
        assertEquals(VENDOR_ID + 1, orderCaptor.getValue().getVendorId());
        assertEquals("V-NEW", orderCaptor.getValue().getVendorCodeSnapshot());
        assertEquals("New Vendor", orderCaptor.getValue().getVendorNameSnapshot());
        ArgumentCaptor<ProjectOutsourcingOrderItemDO> itemCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderItemDO.class);
        verify(itemMapper, org.mockito.Mockito.times(2)).insert(itemCaptor.capture());
        itemCaptor.getAllValues().forEach(item -> assertDecimal("0.0000", item.getSettlementQuantity()));

        ProjectOperationLogCreateReqDTO log = captureLog();
        assertCompleteLog(log, "outsourcing_order_update", null,
                ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus(),
                ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus());
        assertCompleteItemsSnapshot(log.getBeforeSnapshot(), 1);
        assertCompleteItemsSnapshot(log.getAfterSnapshot(), 2);
        assertEquals(PLAN_ID, log.getBeforeSnapshot().get("planApprovalId"));
        assertEquals(VENDOR_ID, log.getBeforeSnapshot().get("vendorId"));
        assertEquals("V-OLD", log.getBeforeSnapshot().get("vendorCodeSnapshot"));
        assertEquals(PLAN_ID + 1, log.getAfterSnapshot().get("planApprovalId"));
        assertEquals(VENDOR_ID + 1, log.getAfterSnapshot().get("vendorId"));
        assertEquals("V-NEW", log.getAfterSnapshot().get("vendorCodeSnapshot"));
        List<Map<String, Object>> beforeItems = snapshotItems(log.getBeforeSnapshot());
        assertEquals(301L, beforeItems.get(0).get("id"));
        assertEquals("OLD-20", beforeItems.get(0).get("materialCodeSnapshot"));
        assertDecimal("5.0000", (BigDecimal) beforeItems.get(0).get("plannedQuantity"));
        List<Map<String, Object>> afterItems = snapshotItems(log.getAfterSnapshot());
        assertEquals(ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole(), afterItems.get(0).get("itemRole"));
        assertEquals("M-20", afterItems.get(0).get("materialCodeSnapshot"));
        assertEquals("Input Material", afterItems.get(0).get("materialNameSnapshot"));
        assertEquals("S-20", afterItems.get(0).get("specModelSnapshot"));
        assertEquals("kg", afterItems.get(0).get("unitSnapshot"));
        assertDecimal("5.0000", (BigDecimal) afterItems.get(0).get("plannedQuantity"));
        assertEquals(ProjectOutsourcingSettlementBasisEnum.FIXED.getBasis(),
                afterItems.get(0).get("settlementBasis"));
        assertDecimal("100.00", (BigDecimal) afterItems.get(0).get("taxIncludedUnitPrice"));
        assertDecimal("13.0000", (BigDecimal) afterItems.get(0).get("taxRate"));
        assertEquals(ProjectOutsourcingOrderItemRoleEnum.OUTPUT.getRole(), afterItems.get(1).get("itemRole"));
        assertEquals("M-10", afterItems.get(1).get("materialCodeSnapshot"));
        assertDecimal("3.0000", (BigDecimal) afterItems.get(1).get("plannedQuantity"));
    }

    @Test
    void testCreateOrder_disabledVendorFailsBeforeAggregatePersistence() {
        ProjectOutsourcingVendorDO disabledVendor = activeVendor(VENDOR_ID, "V-DISABLED", "Disabled Vendor");
        disabledVendor.setStatus(ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus());
        when(planGateService.validateApprovedOutsourcingPlanForUpdate(PLAN_ID, PROJECT_ID))
                .thenReturn(approvedPlan(PLAN_ID, PROJECT_ID));
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID)).thenReturn(disabledVendor);

        assertServiceException(() -> service.createOrder(saveRequest(), OPERATOR_ID),
                OUTSOURCING_VENDOR_DISABLED);

        verify(orderMapper, never()).insert(any(ProjectOutsourcingOrderDO.class));
        verifyNoInteractions(itemMapper, materialMapper, operationLogService);
    }

    @Test
    void testUpdateOrder_disabledVendorFailsBeforeAggregatePersistence() {
        ProjectOutsourcingOrderSaveDTO request = saveRequest();
        request.setId(ORDER_ID);
        ProjectOutsourcingVendorDO disabledVendor = activeVendor(VENDOR_ID, "V-DISABLED", "Disabled Vendor");
        disabledVendor.setStatus(ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus());
        when(orderMapper.selectById(ORDER_ID)).thenReturn(draftOrder());
        when(planGateService.validateApprovedOutsourcingPlanForUpdate(PLAN_ID, PROJECT_ID))
                .thenReturn(approvedPlan(PLAN_ID, PROJECT_ID));
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID)).thenReturn(disabledVendor);

        assertServiceException(() -> service.updateOrder(request, OPERATOR_ID),
                OUTSOURCING_VENDOR_DISABLED);

        verify(orderMapper, never()).selectByIdForUpdate(any());
        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
        verifyNoInteractions(itemMapper, materialMapper, operationLogService);
    }

    @Test
    void testCreateOrder_nullOperatorFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.createOrder(saveRequest(), null),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @Test
    void testUpdateOrder_nullOperatorFailsBeforeAnyMapperCall() {
        ProjectOutsourcingOrderSaveDTO request = saveRequest();
        request.setId(ORDER_ID);

        assertServiceException(() -> service.updateOrder(request, null),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void testCreateOrder_eachInsertedItemRequiresGeneratedId(int missingIdAtPosition) {
        arrangeCreatePersistence();
        int[] insertPosition = {0};
        doAnswer(invocation -> {
            ProjectOutsourcingOrderItemDO item = invocation.getArgument(0);
            insertPosition[0]++;
            if (insertPosition[0] != missingIdAtPosition) {
                item.setId(300L + insertPosition[0]);
            }
            return 1;
        }).when(itemMapper).insert(any(ProjectOutsourcingOrderItemDO.class));

        assertServiceException(() -> service.createOrder(saveRequest(), OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(itemMapper, org.mockito.Mockito.times(missingIdAtPosition))
                .insert(any(ProjectOutsourcingOrderItemDO.class));
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void testUpdateOrder_eachInsertedItemRequiresGeneratedId(int missingIdAtPosition) {
        ProjectOutsourcingOrderSaveDTO request = arrangeUpdatePersistence();
        int[] insertPosition = {0};
        doAnswer(invocation -> {
            ProjectOutsourcingOrderItemDO item = invocation.getArgument(0);
            insertPosition[0]++;
            if (insertPosition[0] != missingIdAtPosition) {
                item.setId(400L + insertPosition[0]);
            }
            return 1;
        }).when(itemMapper).insert(any(ProjectOutsourcingOrderItemDO.class));

        assertServiceException(() -> service.updateOrder(request, OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(itemMapper, org.mockito.Mockito.times(missingIdAtPosition))
                .insert(any(ProjectOutsourcingOrderItemDO.class));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testCreateOrder_logFailurePropagatesAfterAggregateWritesForTransactionalRollback() {
        arrangeCreatePersistence();
        IllegalStateException failure = new IllegalStateException("operation log unavailable");
        doThrow(failure).when(operationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> service.createOrder(saveRequest(), OPERATOR_ID));

        assertSame(failure, thrown);
        InOrder writes = inOrder(orderMapper, itemMapper, operationLogService);
        writes.verify(orderMapper).insert(any(ProjectOutsourcingOrderDO.class));
        writes.verify(itemMapper, org.mockito.Mockito.times(2)).insert(any(ProjectOutsourcingOrderItemDO.class));
        writes.verify(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testUpdateOrder_logFailurePropagatesAfterAggregateWritesForTransactionalRollback() {
        ProjectOutsourcingOrderSaveDTO request = arrangeUpdatePersistence();
        IllegalStateException failure = new IllegalStateException("operation log unavailable");
        doThrow(failure).when(operationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> service.updateOrder(request, OPERATOR_ID));

        assertSame(failure, thrown);
        InOrder writes = inOrder(orderMapper, itemMapper, operationLogService);
        writes.verify(orderMapper).updateById(any(ProjectOutsourcingOrderDO.class));
        writes.verify(itemMapper).deleteByOrderId(ORDER_ID);
        writes.verify(itemMapper, org.mockito.Mockito.times(2)).insert(any(ProjectOutsourcingOrderItemDO.class));
        writes.verify(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testUpdateOrder_rejectsNonDraftBeforeReferenceLocksOrWrites() {
        ProjectOutsourcingOrderSaveDTO request = saveRequest();
        request.setId(ORDER_ID);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus()));

        assertServiceException(() -> service.updateOrder(request, OPERATOR_ID),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoInteractions(planGateService, vendorMapper, itemMapper, operationLogService);
        verify(orderMapper, never()).selectByIdForUpdate(any());
        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateOrder_headerInsertMustAffectExactlyOneRow(int affectedRows) {
        arrangeCreatePersistence();
        when(orderMapper.insert(any(ProjectOutsourcingOrderDO.class))).thenReturn(affectedRows);

        assertServiceException(() -> service.createOrder(saveRequest(), OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(itemMapper, never()).insert(any(ProjectOutsourcingOrderItemDO.class));
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateOrder_eachItemInsertMustAffectExactlyOneRow(int affectedRows) {
        arrangeCreatePersistence();
        int[] insertPosition = {0};
        doAnswer(invocation -> {
            ProjectOutsourcingOrderItemDO item = invocation.getArgument(0);
            insertPosition[0]++;
            if (insertPosition[0] == 1) {
                item.setId(301L);
                return 1;
            }
            return affectedRows;
        }).when(itemMapper).insert(any(ProjectOutsourcingOrderItemDO.class));

        assertServiceException(() -> service.createOrder(saveRequest(), OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(itemMapper, org.mockito.Mockito.times(2)).insert(any(ProjectOutsourcingOrderItemDO.class));
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateOrder_headerUpdateMustAffectExactlyOneRow(int affectedRows) {
        ProjectOutsourcingOrderSaveDTO request = arrangeUpdatePersistence();
        when(orderMapper.updateById(any(ProjectOutsourcingOrderDO.class))).thenReturn(affectedRows);

        assertServiceException(() -> service.updateOrder(request, OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(itemMapper, never()).deleteByOrderId(any());
        verify(itemMapper, never()).insert(any(ProjectOutsourcingOrderItemDO.class));
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateOrder_itemDeleteMustMatchLockedItemCount(int affectedRows) {
        ProjectOutsourcingOrderSaveDTO request = arrangeUpdatePersistence();
        when(itemMapper.deleteByOrderId(ORDER_ID)).thenReturn(affectedRows);

        assertServiceException(() -> service.updateOrder(request, OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(itemMapper, never()).insert(any(ProjectOutsourcingOrderItemDO.class));
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateOrder_eachReplacementItemInsertMustAffectExactlyOneRow(int affectedRows) {
        ProjectOutsourcingOrderSaveDTO request = arrangeUpdatePersistence();
        int[] insertPosition = {0};
        doAnswer(invocation -> {
            ProjectOutsourcingOrderItemDO item = invocation.getArgument(0);
            insertPosition[0]++;
            if (insertPosition[0] == 1) {
                item.setId(401L);
                return 1;
            }
            return affectedRows;
        }).when(itemMapper).insert(any(ProjectOutsourcingOrderItemDO.class));

        assertServiceException(() -> service.updateOrder(request, OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(itemMapper, org.mockito.Mockito.times(2)).insert(any(ProjectOutsourcingOrderItemDO.class));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testDeleteOrder_rejectsNonDraftWithoutDeletingOrLogging() {
        ProjectOutsourcingActionDTO action = action("delete-released", "delete reason");
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus()));

        assertServiceException(() -> service.deleteOrder(ORDER_ID, action, OPERATOR_ID),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verify(itemMapper, never()).deleteByOrderId(any());
        verify(orderMapper, never()).deleteById(ORDER_ID);
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testDeleteOrder_blankReasonFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.deleteOrder(ORDER_ID,
                action("delete-blank", "  "), OPERATOR_ID), OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @Test
    void testDeleteOrder_nullOperatorFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.deleteOrder(ORDER_ID,
                action("delete-operator", "delete draft"), null), OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @Test
    void testDeleteOrder_reasonOver500UnicodeCodePointsFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.deleteOrder(ORDER_ID,
                action("delete-long", supplementaryText(501)), OPERATOR_ID), OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @Test
    void testDeleteOrder_draftDeletesExactAggregateAndWritesCompleteLog() {
        ProjectOutsourcingOrderDO current = draftOrder();
        List<ProjectOutsourcingOrderItemDO> items = Arrays.asList(
                orderItem(301L, "INPUT", 20L, "5.0000", "FIXED", null),
                orderItem(302L, "OUTPUT", 10L, "3.0000", "PROCESSED_OUTPUT", null));
        when(orderMapper.selectById(ORDER_ID)).thenReturn(current);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(items);
        when(itemMapper.deleteByOrderId(ORDER_ID)).thenReturn(items.size());
        when(orderMapper.deleteById(ORDER_ID)).thenReturn(1);

        service.deleteOrder(ORDER_ID, action("delete-draft", "  obsolete draft  "), OPERATOR_ID);

        InOrder writes = inOrder(orderMapper, itemMapper, operationLogService);
        writes.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        writes.verify(itemMapper).selectListByOrderIdForUpdate(ORDER_ID);
        writes.verify(itemMapper).deleteByOrderId(ORDER_ID);
        writes.verify(orderMapper).deleteById(ORDER_ID);
        writes.verify(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        ProjectOperationLogCreateReqDTO log = captureLog();
        assertCompleteLog(log, "outsourcing_order_delete", "obsolete draft",
                ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus(), null);
        assertCompleteItemsSnapshot(log.getBeforeSnapshot(), 2);
        assertTrue(log.getAfterSnapshot().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "RELEASED"})
    void testCancelOrder_legalTransitionLocksAggregatePreservesReleaseFactsAndCompletesDedup(String status) {
        CancelFixture fixture = arrangeCancel(status, "cancel-legal-" + status);

        service.cancelOrder(ORDER_ID,
                action("cancel-legal-" + status, "  commercial cancellation  "), OPERATOR_ID);

        InOrder locks = inOrder(orderMapper, commandDedupMapper, itemMapper);
        locks.verify(orderMapper).selectById(ORDER_ID);
        locks.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        locks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        locks.verify(itemMapper).selectListByOrderIdForUpdate(ORDER_ID);
        verify(statePolicy).validateOrderTransition(status,
                ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());

        ArgumentCaptor<ProjectOutsourcingOrderDO> orderCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderDO.class);
        verify(orderMapper).updateById(orderCaptor.capture());
        ProjectOutsourcingOrderDO cancelled = orderCaptor.getValue();
        assertEquals(ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus(), cancelled.getStatus());
        assertEquals("commercial cancellation", cancelled.getCancelReason());
        assertEquals(fixture.releasedBy, cancelled.getReleasedBy());
        assertEquals(fixture.releasedAt, cancelled.getReleasedAt());

        assertEquals(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus(), fixture.dedup().getStatus());
        assertEquals(ORDER_ID, fixture.dedup().getResultId());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> resultCaptor = ArgumentCaptor.forClass(Map.class);
        verify(commandDedupMapper).updatePendingToSucceeded(
                eq(601L), eq(ORDER_ID), eq(ORDER_ID), resultCaptor.capture());
        assertEquals(ORDER_ID, resultCaptor.getValue().get("orderId"));
        assertEquals(ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus(),
                resultCaptor.getValue().get("status"));
        assertTrue(resultCaptor.getValue().containsKey("occurredAt"));
        assertNull(resultCaptor.getValue().get("occurredAt"));

        ProjectOperationLogCreateReqDTO log = captureLog();
        assertCompleteLog(log, "outsourcing_order_cancel", "commercial cancellation", status,
                ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());
        assertCompleteItemsSnapshot(log.getBeforeSnapshot(), 2);
        assertCompleteItemsSnapshot(log.getAfterSnapshot(), 2);
        assertEquals("commercial cancellation", log.getAfterSnapshot().get("cancelReason"));
        assertEquals(fixture.releasedBy, log.getAfterSnapshot().get("releasedBy"));
        assertEquals(fixture.releasedAt, log.getAfterSnapshot().get("releasedAt"));
    }

    @Test
    void testCancelOrder_releasedWithConfirmedChildFactFailsBeforeAggregateMutation() {
        arrangeCancel(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), "cancel-child-fact");
        when(childFactGuardMapper.hasConfirmedChildFactForUpdate(ORDER_ID)).thenReturn(true);

        assertServiceException(() -> service.cancelOrder(ORDER_ID,
                        action("cancel-child-fact", "cancel with child"), OPERATOR_ID),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verify(childFactGuardMapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"IN_PROGRESS", "PARTIALLY_RECEIVED", "PENDING_RECONCILIATION", "RECONCILED", "CANCELLED"})
    void testCancelOrder_rejectsEveryUnlistedStatusTransitionWithoutSuccessfulWritesOrLog(String status) {
        arrangeCancel(status, "cancel-invalid-" + status);
        doAnswer(invocation -> {
            throw new ServiceException(OUTSOURCING_ORDER_STATUS_INVALID);
        }).when(statePolicy).validateOrderTransition(status,
                ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());

        assertServiceException(() -> service.cancelOrder(ORDER_ID,
                        action("cancel-invalid-" + status, "cancel invalid state"), OPERATOR_ID),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verify(orderMapper).selectById(ORDER_ID);
        verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        verify(itemMapper).selectListByOrderIdForUpdate(ORDER_ID);
        verify(statePolicy).validateOrderTransition(status,
                ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());
        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testCancelOrder_blankReasonFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.cancelOrder(ORDER_ID,
                action("cancel-blank", " \u3000 "), OPERATOR_ID), OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @Test
    void testCancelOrder_reasonOver500UnicodeCodePointsFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.cancelOrder(ORDER_ID,
                action("cancel-long", supplementaryText(501)), OPERATOR_ID), OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @Test
    void testCancelOrder_nullOperatorFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.cancelOrder(ORDER_ID,
                action("cancel-operator", "cancel"), null), OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCancelOrder_headerUpdateMustAffectExactlyOneRowAndSuppressDedupCompletionAndLog(int affectedRows) {
        arrangeCancel(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), "cancel-row-" + affectedRows);
        when(orderMapper.updateById(any(ProjectOutsourcingOrderDO.class))).thenReturn(affectedRows);

        assertServiceException(() -> service.cancelOrder(ORDER_ID,
                        action("cancel-row-" + affectedRows, "cancel"), OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCancelOrder_dedupCompletionMustAffectExactlyOneRowAndSuppressSuccessLog(int affectedRows) {
        arrangeCancel(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), "cancel-dedup-" + affectedRows);
        when(commandDedupMapper.updatePendingToSucceeded(eq(601L), eq(ORDER_ID), eq(ORDER_ID), any()))
                .thenReturn(affectedRows);

        assertServiceException(() -> service.cancelOrder(ORDER_ID,
                        action("cancel-dedup-" + affectedRows, "cancel"), OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verifyNoInteractions(operationLogService);
    }

    @Test
    void testCancelOrder_sameRequestAndPayloadIsIdempotentWithoutSecondAggregateMutationOrLog() {
        ProjectOutsourcingOrderDO visible = order(ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());
        ProjectOutsourcingOrderDO current = order(ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());
        Map<String, Object> result = actionResult(Integer.valueOf(100),
                ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus(), null);
        ProjectOutsourcingCommandDedupDO succeeded = ProjectOutsourcingCommandDedupDO.builder()
                .id(601L)
                .requestId("cancel-same")
                .action(CANCEL_ACTION)
                .businessType("OUTSOURCING_ORDER")
                .businessId(ORDER_ID)
                .requestHash("cancel-hash")
                .status(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus())
                .resultId(ORDER_ID)
                .resultJson(result)
                .build();
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(requestHasher.hash(any())).thenReturn("cancel-hash");
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("cancel-same", CANCEL_ACTION))
                .thenReturn(succeeded);

        service.cancelOrder(ORDER_ID, action("cancel-same", "cancel"), OPERATOR_ID);

        verify(orderMapper).selectById(ORDER_ID);
        verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        verifyNoInteractions(itemMapper, statePolicy, operationLogService);
        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
        verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
    }

    @Test
    void testCancelOrder_succeededReplayRejectsCorruptedOrMissingResultJson() {
        ProjectOutsourcingOrderDO visible = order(ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());
        ProjectOutsourcingOrderDO current = order(ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus());
        List<Map<String, Object>> invalidResults = new ArrayList<>();
        invalidResults.add(null);
        invalidResults.add(actionResult(ORDER_ID, ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), null));
        Map<String, Object> missingOccurredAt = actionResult(
                ORDER_ID, ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus(), null);
        missingOccurredAt.remove("occurredAt");
        invalidResults.add(missingOccurredAt);
        invalidResults.add(actionResult(ORDER_ID,
                ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus(), "2026-07-27T15:30"));
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(requestHasher.hash(any())).thenReturn("cancel-hash");
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));

        for (int i = 0; i < invalidResults.size(); i++) {
            String requestId = "cancel-corrupt-" + i;
            when(commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, CANCEL_ACTION))
                    .thenReturn(succeededCommand(requestId, CANCEL_ACTION, "cancel-hash", invalidResults.get(i)));

            assertServiceException(() -> service.cancelOrder(
                    ORDER_ID, action(requestId, "cancel"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }

        verify(orderMapper, times(invalidResults.size())).selectByIdForUpdate(ORDER_ID);
        verifyNoInteractions(itemMapper, statePolicy, operationLogService);
    }

    @Test
    void testReleaseOrder_locksCanonicalAggregateAndFreezesFixedProcessedAndSnapshots() {
        ReleaseFixture fixture = arrangeRelease();

        service.releaseOrder(ORDER_ID, action("release-1", "  approved release  "), OPERATOR_ID);

        InOrder locks = inOrder(orderMapper, commandDedupMapper, planGateService,
                vendorMapper, itemMapper, materialMapper);
        locks.verify(orderMapper).selectById(ORDER_ID);
        locks.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        locks.verify(planGateService).validateApprovedOutsourcingPlanForUpdate(PLAN_ID, PROJECT_ID);
        locks.verify(vendorMapper).selectByIdForUpdate(VENDOR_ID);
        locks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        locks.verify(itemMapper).selectListByOrderIdForUpdate(ORDER_ID);
        locks.verify(materialMapper).selectByIdForUpdate(10L);
        locks.verify(materialMapper).selectByIdForUpdate(20L);

        Map<Long, ProjectOutsourcingOrderItemDO> updatedItems = capturedUpdatedItems(2);
        assertDecimal("1.0000", updatedItems.get(301L).getSettlementQuantity());
        assertDecimal("3.0000", updatedItems.get(302L).getSettlementQuantity());
        assertMaterialSnapshot(updatedItems.get(301L), "M-20", "Input Material", "S-20", "kg");
        assertMaterialSnapshot(updatedItems.get(302L), "M-10", "Output Material", "S-10", "piece");

        ArgumentCaptor<ProjectOutsourcingOrderDO> orderCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderDO.class);
        verify(orderMapper).updateById(orderCaptor.capture());
        ProjectOutsourcingOrderDO released = orderCaptor.getValue();
        assertEquals(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), released.getStatus());
        assertEquals(OPERATOR_ID, released.getReleasedBy());
        assertNotNull(released.getReleasedAt());
        assertEquals(0, released.getReleasedAt().getNano());
        assertEquals("V-FROZEN", released.getVendorCodeSnapshot());
        assertEquals("Frozen Vendor", released.getVendorNameSnapshot());

        ProjectOperationLogCreateReqDTO log = captureLog();
        assertCompleteLog(log, "outsourcing_order_release", "approved release",
                ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus(),
                ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus());
        assertCompleteItemsSnapshot(log.getBeforeSnapshot(), 2);
        assertCompleteItemsSnapshot(log.getAfterSnapshot(), 2);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> resultCaptor = ArgumentCaptor.forClass(Map.class);
        verify(commandDedupMapper).updatePendingToSucceeded(
                eq(501L), eq(ORDER_ID), eq(ORDER_ID), resultCaptor.capture());
        assertEquals(released.getReleasedAt().toString(), resultCaptor.getValue().get("occurredAt"));
        assertEquals(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus(), fixture.dedup().getStatus());
        assertEquals(ORDER_ID, fixture.dedup().getResultId());
    }

    @Test
    void testReleaseRepairOrder_repairedReturnUsesPairedReleasedOutputQuantity() {
        arrangeRepairRelease();

        service.releaseOrder(ORDER_ID, action("release-repair", "release repair"), OPERATOR_ID);

        Map<Long, ProjectOutsourcingOrderItemDO> updatedItems = capturedUpdatedItems(2);
        assertDecimal("1.5000", updatedItems.get(303L).getSettlementQuantity());
        assertMaterialSnapshot(updatedItems.get(303L), "M-30", "Repair Material", "S-30", "set");
        assertMaterialSnapshot(updatedItems.get(304L), "M-30", "Repair Material", "S-30", "set");
        verify(materialMapper).selectByIdForUpdate(30L);
    }

    @Test
    void testReleaseRepairOrder_rejectsDanglingOutputPairReference() {
        List<ProjectOutsourcingOrderItemDO> items = repairReleaseItems();
        items.get(1).setReturnOfItemId(999L);

        assertInvalidReleaseShape(ProjectOutsourcingOrderTypeEnum.REPAIR.getType(), items,
                "release-repair-dangling");
    }

    @Test
    void testReleaseRepairOrder_rejectsPairReferenceOnInputInsteadOfOutput() {
        List<ProjectOutsourcingOrderItemDO> items = repairReleaseItems();
        items.get(0).setReturnOfItemId(items.get(1).getId());
        items.get(1).setReturnOfItemId(null);

        assertInvalidReleaseShape(ProjectOutsourcingOrderTypeEnum.REPAIR.getType(), items,
                "release-repair-direction");
    }

    @Test
    void testReleaseRepairOrder_rejectsPairedRowsWithDifferentMaterials() {
        List<ProjectOutsourcingOrderItemDO> items = repairReleaseItems();
        items.get(1).setMaterialId(31L);

        assertInvalidReleaseShape(ProjectOutsourcingOrderTypeEnum.REPAIR.getType(), items,
                "release-repair-material");
    }

    @Test
    void testReleaseRepairOrder_rejectsPairedRowsWithDifferentPlannedQuantities() {
        List<ProjectOutsourcingOrderItemDO> items = repairReleaseItems();
        items.get(1).setPlannedQuantity(new BigDecimal("1.2500"));

        assertInvalidReleaseShape(ProjectOutsourcingOrderTypeEnum.REPAIR.getType(), items,
                "release-repair-quantity");
    }

    @Test
    void testReleaseRepairOrder_rejectsRepairedReturnBasisOnOutputRow() {
        List<ProjectOutsourcingOrderItemDO> items = repairReleaseItems();
        items.get(1).setSettlementBasis(ProjectOutsourcingSettlementBasisEnum.REPAIRED_RETURN.getBasis());

        assertInvalidReleaseShape(ProjectOutsourcingOrderTypeEnum.REPAIR.getType(), items,
                "release-repair-basis");
    }

    @Test
    void testReleaseProcessingOrder_rejectsAggregateWithoutOutput() {
        List<ProjectOutsourcingOrderItemDO> items = Collections.singletonList(
                orderItem(303L, ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole(), 30L, "1.5000",
                        ProjectOutsourcingSettlementBasisEnum.FIXED.getBasis(), null));

        assertInvalidReleaseShape(ProjectOutsourcingOrderTypeEnum.PROCESSING.getType(), items,
                "release-processing-no-output");
    }

    @Test
    void testReleaseOrder_sameRequestAndPayloadIsIdempotentWithoutSecondMutationOrLog() {
        LocalDateTime releasedAt = LocalDateTime.of(2026, 7, 27, 15, 30, 45);
        ProjectOutsourcingOrderDO visible = order(ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus());
        ProjectOutsourcingOrderDO current = order(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus());
        current.setReleasedAt(releasedAt);
        Map<String, Object> result = actionResult(new BigDecimal("100.000"),
                ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), releasedAt.toString());
        ProjectOutsourcingCommandDedupDO succeeded = ProjectOutsourcingCommandDedupDO.builder()
                .id(501L)
                .requestId("release-same")
                .action(RELEASE_ACTION)
                .businessType("OUTSOURCING_ORDER")
                .businessId(ORDER_ID)
                .requestHash("release-hash")
                .status(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus())
                .resultId(ORDER_ID)
                .resultJson(result)
                .build();
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(requestHasher.hash(any())).thenReturn("release-hash");
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("release-same", RELEASE_ACTION))
                .thenReturn(succeeded);

        service.releaseOrder(ORDER_ID, action("release-same", "same payload"), OPERATOR_ID);

        verifyNoInteractions(planGateService, vendorMapper, itemMapper, materialMapper, operationLogService);
        verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
        verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
    }

    @Test
    void testReleaseOrder_succeededReplayRejectsCorruptedOrMissingResultJson() {
        LocalDateTime releasedAt = LocalDateTime.of(2026, 7, 27, 15, 30, 45);
        ProjectOutsourcingOrderDO visible = order(ProjectOutsourcingOrderStatusEnum.PARTIALLY_RECEIVED.getStatus());
        visible.setReleasedAt(releasedAt);
        ProjectOutsourcingOrderDO current = order(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus());
        current.setReleasedAt(releasedAt);
        Map<String, Object> validResult = actionResult(ORDER_ID,
                ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), releasedAt.toString());
        List<Map<String, Object>> invalidResults = new ArrayList<>();
        invalidResults.add(null);
        Map<String, Object> missingOrderId = new LinkedHashMap<>(validResult);
        missingOrderId.remove("orderId");
        invalidResults.add(missingOrderId);
        invalidResults.add(actionResult("100",
                ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), releasedAt.toString()));
        invalidResults.add(actionResult(new BigDecimal("100.5"),
                ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), releasedAt.toString()));
        Map<String, Object> missingStatus = new LinkedHashMap<>(validResult);
        missingStatus.remove("status");
        invalidResults.add(missingStatus);
        invalidResults.add(actionResult(ORDER_ID,
                ProjectOutsourcingOrderStatusEnum.CANCELLED.getStatus(), releasedAt.toString()));
        Map<String, Object> missingOccurredAt = new LinkedHashMap<>(validResult);
        missingOccurredAt.remove("occurredAt");
        invalidResults.add(missingOccurredAt);
        invalidResults.add(actionResult(ORDER_ID,
                ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), null));
        invalidResults.add(actionResult(ORDER_ID,
                ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus(), "2026-07-27T15:30:44"));
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(requestHasher.hash(any())).thenReturn("release-hash");
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));

        for (int i = 0; i < invalidResults.size(); i++) {
            String requestId = "release-corrupt-" + i;
            when(commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, RELEASE_ACTION))
                    .thenReturn(succeededCommand(requestId, RELEASE_ACTION, "release-hash", invalidResults.get(i)));

            assertServiceException(() -> service.releaseOrder(
                    ORDER_ID, action(requestId, "release"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }

        verify(orderMapper, times(invalidResults.size())).selectByIdForUpdate(ORDER_ID);
        verifyNoInteractions(planGateService, vendorMapper, itemMapper, materialMapper, operationLogService);
    }

    @Test
    void testReleaseOrder_sameRequestWithDifferentPayloadFailsBeforeAggregateLocks() {
        ProjectOutsourcingCommandDedupDO succeeded = ProjectOutsourcingCommandDedupDO.builder()
                .id(501L)
                .requestId("release-conflict")
                .action(RELEASE_ACTION)
                .businessType("OUTSOURCING_ORDER")
                .businessId(ORDER_ID)
                .requestHash("persisted-different-hash")
                .status(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus())
                .resultId(ORDER_ID)
                .build();
        when(orderMapper.selectById(ORDER_ID))
                .thenReturn(order(ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus()));
        when(requestHasher.hash(any())).thenReturn("release-hash");
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("release-conflict", RELEASE_ACTION))
                .thenReturn(succeeded);

        assertServiceException(
                () -> service.releaseOrder(ORDER_ID, action("release-conflict", "changed payload"), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);

        verifyNoInteractions(planGateService, vendorMapper, itemMapper, materialMapper, operationLogService);
        verify(orderMapper, never()).selectByIdForUpdate(any());
        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
    }

    @Test
    void testReleaseOrder_blankReasonFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.releaseOrder(ORDER_ID, action("release-blank", "  "), OPERATOR_ID),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @Test
    void testReleaseOrder_reasonOver500UnicodeCodePointsFailsBeforeAnyMapperCall() {
        assertServiceException(
                () -> service.releaseOrder(ORDER_ID, action("release-long", supplementaryText(501)), OPERATOR_ID),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @Test
    void testReleaseOrder_nullOperatorFailsBeforeAnyMapperCall() {
        assertServiceException(() -> service.releaseOrder(ORDER_ID, action("release-operator", "release"), null),
                OUTSOURCING_ORDER_STATUS_INVALID);

        verifyNoMapperInteractions();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testReleaseOrder_itemUpdateMustAffectExactlyOneRow(int affectedRows) {
        arrangeRelease();
        when(itemMapper.updateById(any(ProjectOutsourcingOrderItemDO.class))).thenReturn(affectedRows);

        assertServiceException(
                () -> service.releaseOrder(ORDER_ID, action("release-item-" + affectedRows, "release"), OPERATOR_ID),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED);

        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testReleaseOrder_headerUpdateMustAffectExactlyOneRow(int affectedRows) {
        arrangeRelease();
        when(orderMapper.updateById(any(ProjectOutsourcingOrderDO.class))).thenReturn(affectedRows);

        assertServiceException(
                () -> service.releaseOrder(ORDER_ID, action("release-order-" + affectedRows, "release"), OPERATOR_ID),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED);

        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testReleaseOrder_dedupCompletionMustAffectExactlyOneRowAndSuppressSuccessLog(int affectedRows) {
        arrangeRelease();
        when(commandDedupMapper.updatePendingToSucceeded(eq(501L), eq(ORDER_ID), eq(ORDER_ID), any()))
                .thenReturn(affectedRows);

        assertServiceException(
                () -> service.releaseOrder(ORDER_ID, action("release-dedup-" + affectedRows, "release"), OPERATOR_ID),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED);

        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteOrder_headerDeleteMustAffectExactlyOneRowAndSuppressSuccessLog(int affectedRows) {
        ProjectOutsourcingOrderDO current = draftOrder();
        when(orderMapper.selectById(ORDER_ID)).thenReturn(current);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Collections.emptyList());
        when(itemMapper.deleteByOrderId(ORDER_ID)).thenReturn(0);
        when(orderMapper.deleteById(ORDER_ID)).thenReturn(affectedRows);

        assertServiceException(
                () -> service.deleteOrder(ORDER_ID,
                        action("delete-row-" + affectedRows, "delete draft"), OPERATOR_ID),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED);

        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3})
    void testDeleteOrder_itemDeleteMustMatchLockedItemCount(int affectedRows) {
        ProjectOutsourcingOrderDO current = draftOrder();
        List<ProjectOutsourcingOrderItemDO> items = Arrays.asList(
                orderItem(301L, "INPUT", 20L, "5.0000", "FIXED", null),
                orderItem(302L, "OUTPUT", 10L, "3.0000", "PROCESSED_OUTPUT", null));
        when(orderMapper.selectById(ORDER_ID)).thenReturn(current);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(items);
        when(itemMapper.deleteByOrderId(ORDER_ID)).thenReturn(affectedRows);

        assertServiceException(
                () -> service.deleteOrder(ORDER_ID,
                        action("delete-items-" + affectedRows, "delete draft"), OPERATOR_ID),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED);

        verify(orderMapper, never()).deleteById(ORDER_ID);
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testGetOrderItems_locksSameVisibleContextBeforeLoadingItems() {
        List<ProjectOutsourcingOrderItemDO> items = releaseItems();
        ProjectOutsourcingOrderDO visible = draftOrder();
        ProjectOutsourcingOrderDO locked = draftOrder();
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(locked);
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(items);

        assertEquals(items, service.getOrderItems(ORDER_ID));

        InOrder queries = inOrder(orderMapper, itemMapper);
        queries.verify(orderMapper).selectById(ORDER_ID);
        queries.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        queries.verify(itemMapper).selectListByOrderIdForUpdate(ORDER_ID);
    }

    @Test
    void testGetOrderItems_contextChangedBeforeLockDoesNotExposeItems() {
        ProjectOutsourcingOrderDO visible = draftOrder();
        ProjectOutsourcingOrderDO rebound = draftOrder();
        rebound.setProjectId(PROJECT_ID + 1);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(rebound);

        assertServiceException(() -> service.getOrderItems(ORDER_ID), OUTSOURCING_ORDER_STATUS_INVALID);

        InOrder queries = inOrder(orderMapper);
        queries.verify(orderMapper).selectById(ORDER_ID);
        queries.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        verifyNoInteractions(itemMapper);
    }

    @Test
    void testGetOrderItems_isTransactional() throws NoSuchMethodException {
        Transactional transactional = ProjectOutsourcingOrderServiceImpl.class
                .getMethod("getOrderItems", Long.class)
                .getAnnotation(Transactional.class);

        assertNotNull(transactional);
    }

    @Test
    void testGetOrderItems_invisibleHeaderDoesNotExposeItems() {
        assertServiceException(() -> service.getOrderItems(ORDER_ID), OUTSOURCING_ORDER_NOT_EXISTS);

        verify(orderMapper).selectById(ORDER_ID);
        verify(orderMapper, never()).selectByIdForUpdate(any());
        verifyNoInteractions(itemMapper);
    }

    private ProjectOutsourcingCommandDedupDO succeededCommand(String requestId, String action,
                                                               String requestHash,
                                                               Map<String, Object> resultJson) {
        return ProjectOutsourcingCommandDedupDO.builder()
                .id(501L)
                .requestId(requestId)
                .action(action)
                .businessType("OUTSOURCING_ORDER")
                .businessId(ORDER_ID)
                .requestHash(requestHash)
                .status(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus())
                .resultId(ORDER_ID)
                .resultJson(resultJson)
                .build();
    }

    private Map<String, Object> actionResult(Object orderId, String status, Object occurredAt) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("status", status);
        result.put("occurredAt", occurredAt);
        return result;
    }

    private void arrangeCreatePersistence() {
        when(planGateService.validateApprovedOutsourcingPlanForUpdate(PLAN_ID, PROJECT_ID))
                .thenReturn(approvedPlan(PLAN_ID, PROJECT_ID));
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID))
                .thenReturn(activeVendor(VENDOR_ID, "V-CREATE", "Create Vendor"));
        when(materialMapper.selectById(10L))
                .thenReturn(material(10L, "M-10", "Output Material", "S-10", "piece"));
        when(materialMapper.selectById(20L))
                .thenReturn(material(20L, "M-20", "Input Material", "S-20", "kg"));
        lenient().when(orderMapper.insert(any(ProjectOutsourcingOrderDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingOrderDO.class).setId(ORDER_ID);
            return 1;
        });
        long[] nextItemId = {301L};
        lenient().when(itemMapper.insert(any(ProjectOutsourcingOrderItemDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingOrderItemDO.class).setId(nextItemId[0]++);
            return 1;
        });
    }

    private ProjectOutsourcingOrderSaveDTO arrangeUpdatePersistence() {
        ProjectOutsourcingOrderSaveDTO request = saveRequest();
        request.setId(ORDER_ID);
        ProjectOutsourcingOrderDO current = draftOrder();
        when(orderMapper.selectById(ORDER_ID)).thenReturn(current);
        when(planGateService.validateApprovedOutsourcingPlanForUpdate(PLAN_ID, PROJECT_ID))
                .thenReturn(approvedPlan(PLAN_ID, PROJECT_ID));
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID))
                .thenReturn(activeVendor(VENDOR_ID, "V-UPDATE", "Update Vendor"));
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(current);
        when(materialMapper.selectById(10L))
                .thenReturn(material(10L, "M-10", "Output Material", "S-10", "piece"));
        when(materialMapper.selectById(20L))
                .thenReturn(material(20L, "M-20", "Input Material", "S-20", "kg"));
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Collections.singletonList(
                orderItem(301L, ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole(), 20L,
                        "5.0000", ProjectOutsourcingSettlementBasisEnum.FIXED.getBasis(), null)));
        lenient().when(orderMapper.updateById(any(ProjectOutsourcingOrderDO.class))).thenReturn(1);
        lenient().when(itemMapper.deleteByOrderId(ORDER_ID)).thenReturn(1);
        long[] nextItemId = {401L};
        lenient().when(itemMapper.insert(any(ProjectOutsourcingOrderItemDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingOrderItemDO.class).setId(nextItemId[0]++);
            return 1;
        });
        return request;
    }

    private CancelFixture arrangeCancel(String status, String requestId) {
        ProjectOutsourcingOrderDO visible = order(status);
        ProjectOutsourcingOrderDO locked = order(status);
        Long releasedBy = null;
        LocalDateTime releasedAt = null;
        if (ProjectOutsourcingOrderStatusEnum.RELEASED.getStatus().equals(status)) {
            releasedBy = 901L;
            releasedAt = LocalDateTime.of(2026, 7, 27, 15, 30);
            visible.setReleasedBy(releasedBy);
            visible.setReleasedAt(releasedAt);
            locked.setReleasedBy(releasedBy);
            locked.setReleasedAt(releasedAt);
        }
        List<ProjectOutsourcingOrderItemDO> items = releaseItems();
        ProjectOutsourcingCommandDedupDO[] insertedDedup = new ProjectOutsourcingCommandDedupDO[1];
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(requestHasher.hash(any())).thenReturn("cancel-hash");
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            ProjectOutsourcingCommandDedupDO dedup = invocation.getArgument(0);
            dedup.setId(601L);
            insertedDedup[0] = dedup;
            return 1;
        });
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(locked);
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(items);
        lenient().when(orderMapper.updateById(any(ProjectOutsourcingOrderDO.class))).thenReturn(1);
        lenient().when(commandDedupMapper.updatePendingToSucceeded(eq(601L), eq(ORDER_ID), eq(ORDER_ID), any()))
                .thenReturn(1);
        return new CancelFixture(insertedDedup, releasedBy, releasedAt);
    }

    private void assertInvalidReleaseShape(String orderType, List<ProjectOutsourcingOrderItemDO> items,
                                           String requestId) {
        arrangeRelease(orderType, items);

        assertServiceException(() -> service.releaseOrder(ORDER_ID,
                action(requestId, "release invalid shape"), OPERATOR_ID), OUTSOURCING_ORDER_ITEM_INVALID);

        verify(itemMapper, never()).updateById(any(ProjectOutsourcingOrderItemDO.class));
        verify(orderMapper, never()).updateById(any(ProjectOutsourcingOrderDO.class));
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(operationLogService);
    }

    private ReleaseFixture arrangeRelease() {
        return arrangeRelease(ProjectOutsourcingOrderTypeEnum.PROCESSING.getType(), releaseItems());
    }

    private ReleaseFixture arrangeRepairRelease() {
        return arrangeRelease(ProjectOutsourcingOrderTypeEnum.REPAIR.getType(), repairReleaseItems());
    }

    private ReleaseFixture arrangeRelease(String orderType, List<ProjectOutsourcingOrderItemDO> items) {
        ProjectOutsourcingOrderDO visible = draftOrder();
        visible.setOrderType(orderType);
        ProjectOutsourcingOrderDO locked = draftOrder();
        locked.setOrderType(orderType);
        ProjectOutsourcingVendorDO vendor = activeVendor(VENDOR_ID, "V-FROZEN", "Frozen Vendor");
        ProjectOutsourcingCommandDedupDO[] insertedDedup = new ProjectOutsourcingCommandDedupDO[1];
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(requestHasher.hash(any())).thenReturn("release-hash");
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            ProjectOutsourcingCommandDedupDO dedup = invocation.getArgument(0);
            dedup.setId(501L);
            insertedDedup[0] = dedup;
            return 1;
        });
        when(planGateService.validateApprovedOutsourcingPlanForUpdate(PLAN_ID, PROJECT_ID))
                .thenReturn(approvedPlan(PLAN_ID, PROJECT_ID));
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID)).thenReturn(vendor);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(locked);
        when(itemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(items);
        lenient().when(materialMapper.selectByIdForUpdate(10L))
                .thenReturn(material(10L, "M-10", "Output Material", "S-10", "piece"));
        lenient().when(materialMapper.selectByIdForUpdate(20L))
                .thenReturn(material(20L, "M-20", "Input Material", "S-20", "kg"));
        lenient().when(materialMapper.selectByIdForUpdate(30L))
                .thenReturn(material(30L, "M-30", "Repair Material", "S-30", "set"));
        lenient().when(itemMapper.updateById(any(ProjectOutsourcingOrderItemDO.class))).thenReturn(1);
        lenient().when(orderMapper.updateById(any(ProjectOutsourcingOrderDO.class))).thenReturn(1);
        lenient().when(commandDedupMapper.updatePendingToSucceeded(eq(501L), eq(ORDER_ID), eq(ORDER_ID), any()))
                .thenReturn(1);

        return new ReleaseFixture(insertedDedup);
    }

    private List<ProjectOutsourcingOrderItemDO> releaseItems() {
        ProjectOutsourcingOrderItemDO fixed = orderItem(301L,
                ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole(), 20L, "5.0000",
                ProjectOutsourcingSettlementBasisEnum.FIXED.getBasis(), null);
        ProjectOutsourcingOrderItemDO processed = orderItem(302L,
                ProjectOutsourcingOrderItemRoleEnum.OUTPUT.getRole(), 10L, "3.0000",
                ProjectOutsourcingSettlementBasisEnum.PROCESSED_OUTPUT.getBasis(), null);
        return Arrays.asList(fixed, processed);
    }

    private List<ProjectOutsourcingOrderItemDO> repairReleaseItems() {
        ProjectOutsourcingOrderItemDO repairInput = orderItem(303L,
                ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole(), 30L, "1.5000",
                ProjectOutsourcingSettlementBasisEnum.REPAIRED_RETURN.getBasis(), null);
        ProjectOutsourcingOrderItemDO repairOutput = orderItem(304L,
                ProjectOutsourcingOrderItemRoleEnum.OUTPUT.getRole(), 30L, "1.5000",
                ProjectOutsourcingSettlementBasisEnum.FIXED.getBasis(), 303L);
        return Arrays.asList(repairInput, repairOutput);
    }

    private Map<Long, ProjectOutsourcingOrderItemDO> capturedUpdatedItems(int expectedCount) {
        ArgumentCaptor<ProjectOutsourcingOrderItemDO> captor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderItemDO.class);
        verify(itemMapper, org.mockito.Mockito.times(expectedCount)).updateById(captor.capture());
        java.util.LinkedHashMap<Long, ProjectOutsourcingOrderItemDO> byId = new java.util.LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : captor.getAllValues()) {
            byId.put(item.getId(), item);
        }
        return byId;
    }

    private ProjectOperationLogCreateReqDTO captureLog() {
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(captor.capture());
        return captor.getValue();
    }

    private void assertCompleteLog(ProjectOperationLogCreateReqDTO log, String actionType, String reason,
                                   String beforeStatus, String afterStatus) {
        assertEquals("project_outsourcing_order", log.getObjectCode());
        assertEquals(ORDER_ID, log.getBizId());
        assertEquals(PROJECT_ID, log.getProjectId());
        assertEquals(actionType, log.getActionType());
        assertNotNull(log.getActionName());
        assertFalse(log.getActionName().trim().isEmpty());
        assertEquals(reason, log.getReason());
        assertEquals(OPERATOR_ID, log.getOperatorUserId());
        assertNotNull(log.getBeforeSnapshot());
        assertNotNull(log.getAfterSnapshot());
        assertEquals(beforeStatus, log.getBeforeSnapshot().get("status"));
        assertEquals(afterStatus, log.getAfterSnapshot().get("status"));
        assertEquals(ORDER_ID, log.getBeforeSnapshot().get("id"));
        assertEquals(PROJECT_ID, log.getBeforeSnapshot().get("projectId"));
        assertCompleteOrderSnapshot(log.getBeforeSnapshot());
        if (afterStatus != null) {
            assertCompleteOrderSnapshot(log.getAfterSnapshot());
        }
    }

    private void assertCompleteOrderSnapshot(Map<String, Object> snapshot) {
        for (String field : Arrays.asList("id", "orderNo", "projectId", "planApprovalId", "vendorId",
                "vendorCodeSnapshot", "vendorNameSnapshot", "orderType", "currency", "plannedStartDate",
                "plannedEndDate", "status", "releasedBy", "releasedAt", "reconciliationTime",
                "cancelReason", "remark", "items")) {
            assertTrue(snapshot.containsKey(field), "missing order snapshot field: " + field);
        }
    }

    private void assertCompleteItemsSnapshot(Map<String, Object> snapshot, int expectedCount) {
        assertTrue(snapshot.get("items") instanceof List);
        List<?> items = (List<?>) snapshot.get("items");
        assertEquals(expectedCount, items.size());
        for (Object itemObject : items) {
            assertTrue(itemObject instanceof Map);
            Map<?, ?> item = (Map<?, ?>) itemObject;
            for (String field : Arrays.asList("id", "orderId", "itemRole", "returnOfItemId", "materialId",
                    "materialCodeSnapshot", "materialNameSnapshot", "specModelSnapshot", "unitSnapshot",
                    "plannedQuantity", "cancelledQuantity", "settlementBasis", "settlementQuantity",
                    "taxIncludedUnitPrice", "taxRate", "remark")) {
                assertTrue(item.containsKey(field), "missing order item snapshot field: " + field);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> snapshotItems(Map<String, Object> snapshot) {
        assertTrue(snapshot.get("items") instanceof List);
        return (List<Map<String, Object>>) snapshot.get("items");
    }

    private void verifyNoMapperInteractions() {
        verifyNoInteractions(orderMapper, itemMapper, vendorMapper, commandDedupMapper, materialMapper,
                childFactGuardMapper, planGateService, statePolicy, requestHasher, operationLogService);
    }

    private ProjectOutsourcingOrderSaveDTO saveRequest() {
        ProjectOutsourcingOrderItemDTO item = new ProjectOutsourcingOrderItemDTO();
        item.setItemRole(ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole());
        item.setMaterialId(20L);
        item.setPlannedQuantity(new BigDecimal("5.0000"));
        item.setSettlementBasis(ProjectOutsourcingSettlementBasisEnum.FIXED.getBasis());
        item.setTaxIncludedUnitPrice(new BigDecimal("100.00"));
        item.setTaxRate(new BigDecimal("13.0000"));
        ProjectOutsourcingOrderSaveDTO request = new ProjectOutsourcingOrderSaveDTO();
        request.setOrderNo("OUT-20260727-001");
        request.setProjectId(PROJECT_ID);
        request.setPlanApprovalId(PLAN_ID);
        request.setVendorId(VENDOR_ID);
        request.setOrderType(ProjectOutsourcingOrderTypeEnum.PROCESSING.getType());
        request.setPlannedStartDate(LocalDate.of(2026, 7, 28));
        request.setPlannedEndDate(LocalDate.of(2026, 8, 8));
        request.setRemark("order test");
        ProjectOutsourcingOrderItemDTO output = new ProjectOutsourcingOrderItemDTO();
        output.setItemRole(ProjectOutsourcingOrderItemRoleEnum.OUTPUT.getRole());
        output.setMaterialId(10L);
        output.setPlannedQuantity(new BigDecimal("3.0000"));
        output.setSettlementBasis(ProjectOutsourcingSettlementBasisEnum.PROCESSED_OUTPUT.getBasis());
        output.setTaxIncludedUnitPrice(new BigDecimal("100.00"));
        output.setTaxRate(new BigDecimal("13.0000"));
        request.setItems(Arrays.asList(item, output));
        return request;
    }

    private ProjectOutsourcingActionDTO action(String requestId, String reason) {
        ProjectOutsourcingActionDTO action = new ProjectOutsourcingActionDTO();
        action.setRequestId(requestId);
        action.setReason(reason);
        return action;
    }

    private ProjectOutsourcingOrderDO draftOrder() {
        return order(ProjectOutsourcingOrderStatusEnum.DRAFT.getStatus());
    }

    private ProjectOutsourcingOrderDO order(String status) {
        return ProjectOutsourcingOrderDO.builder()
                .id(ORDER_ID)
                .orderNo("OUT-20260727-001")
                .projectId(PROJECT_ID)
                .planApprovalId(PLAN_ID)
                .vendorId(VENDOR_ID)
                .vendorCodeSnapshot("V-OLD")
                .vendorNameSnapshot("Old Vendor")
                .orderType(ProjectOutsourcingOrderTypeEnum.PROCESSING.getType())
                .currency("CNY")
                .plannedStartDate(LocalDate.of(2026, 7, 28))
                .plannedEndDate(LocalDate.of(2026, 8, 8))
                .status(status)
                .remark("order test")
                .build();
    }

    private ProjectPlanApprovalDO approvedPlan(Long id, Long projectId) {
        return ProjectPlanApprovalDO.builder()
                .id(id)
                .projectId(projectId)
                .planType("outsourcing")
                .status("approved")
                .build();
    }

    private ProjectOutsourcingVendorDO activeVendor(Long id, String code, String name) {
        return ProjectOutsourcingVendorDO.builder()
                .id(id)
                .vendorCode(code)
                .vendorName(name)
                .status(ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus())
                .defaultTaxRate(new BigDecimal("13.0000"))
                .build();
    }

    private ProjectOutsourcingOrderItemDO orderItem(Long id, String role, Long materialId,
                                                     String plannedQuantity, String settlementBasis,
                                                     Long returnOfItemId) {
        return ProjectOutsourcingOrderItemDO.builder()
                .id(id)
                .orderId(ORDER_ID)
                .itemRole(role)
                .returnOfItemId(returnOfItemId)
                .materialId(materialId)
                .materialCodeSnapshot("OLD-" + materialId)
                .materialNameSnapshot("Old Material")
                .specModelSnapshot("OLD-SPEC")
                .unitSnapshot("old-unit")
                .plannedQuantity(new BigDecimal(plannedQuantity))
                .cancelledQuantity(BigDecimal.ZERO)
                .settlementBasis(settlementBasis)
                .settlementQuantity(BigDecimal.ZERO)
                .taxIncludedUnitPrice(new BigDecimal("100.00"))
                .taxRate(new BigDecimal("13.0000"))
                .build();
    }

    private ProjectMaterialDO material(Long id, String code, String name, String spec, String unit) {
        return ProjectMaterialDO.builder()
                .id(id)
                .materialCode(code)
                .materialName(name)
                .specModel(spec)
                .unit(unit)
                .status(1)
                .build();
    }

    private void assertMaterialSnapshot(ProjectOutsourcingOrderItemDO item, String code,
                                        String name, String spec, String unit) {
        assertEquals(code, item.getMaterialCodeSnapshot());
        assertEquals(name, item.getMaterialNameSnapshot());
        assertEquals(spec, item.getSpecModelSnapshot());
        assertEquals(unit, item.getUnitSnapshot());
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private String supplementaryText(int codePointCount) {
        String codePoint = new String(Character.toChars(0x1F527));
        StringBuilder text = new StringBuilder(codePoint.length() * codePointCount);
        for (int i = 0; i < codePointCount; i++) {
            text.append(codePoint);
        }
        return text.toString();
    }

    private static final class ReleaseFixture {

        private final ProjectOutsourcingCommandDedupDO[] insertedDedup;

        private ReleaseFixture(ProjectOutsourcingCommandDedupDO[] insertedDedup) {
            this.insertedDedup = insertedDedup;
        }

        private ProjectOutsourcingCommandDedupDO dedup() {
            return insertedDedup[0];
        }

    }

    private static final class CancelFixture {

        private final ProjectOutsourcingCommandDedupDO[] insertedDedup;
        private final Long releasedBy;
        private final LocalDateTime releasedAt;

        private CancelFixture(ProjectOutsourcingCommandDedupDO[] insertedDedup, Long releasedBy,
                              LocalDateTime releasedAt) {
            this.insertedDedup = insertedDedup;
            this.releasedBy = releasedBy;
            this.releasedAt = releasedAt;
        }

        private ProjectOutsourcingCommandDedupDO dedup() {
            return insertedDedup[0];
        }

    }

}
