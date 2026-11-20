package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingChildFactGuardMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostResultDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingQuantityPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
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
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_IN_PROGRESS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_WAREHOUSE_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

class ProjectOutsourcingIssueServiceImplTest extends BaseMockitoUnitTest {

    private static final Long ISSUE_ID = 100L;
    private static final Long ORDER_ID = 200L;
    private static final Long ORDER_ITEM_ID = 300L;
    private static final Long PROJECT_ID = 400L;
    private static final Long MATERIAL_ID = 500L;
    private static final Long VENDOR_ID = 600L;
    private static final Long OPERATOR_ID = 700L;
    private static final Long TENANT_ID = 920078L;

    @InjectMocks
    private ProjectOutsourcingIssueServiceImpl service;
    @Mock
    private ProjectOutsourcingIssueMapper issueMapper;
    @Mock
    private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Mock
    private ProjectOutsourcingOrderMapper orderMapper;
    @Mock
    private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Mock
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Mock
    private ProjectOutsourcingChildFactGuardMapper childFactGuardMapper;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private ProjectStockBalanceMapper stockBalanceMapper;
    @Mock
    private ProjectStockBatchPostingService stockPostingService;
    @Mock
    private ProjectOutsourcingQuantityPolicy quantityPolicy;
    @Mock
    private ProjectOutsourcingStatePolicy statePolicy;
    @Mock
    private ProjectOutsourcingRequestHasher requestHasher;
    @Mock
    private ProjectOperationLogService operationLogService;
    @Spy
    private ProjectOutsourcingIssueCommandValidator commandValidator =
            new ProjectOutsourcingIssueCommandValidator();
    @Spy
    private ProjectOutsourcingIssueSnapshotAssembler snapshotAssembler =
            new ProjectOutsourcingIssueSnapshotAssembler();
    @Spy
    private ProjectOutsourcingIssuePostingFactory postingFactory =
            new ProjectOutsourcingIssuePostingFactory();
    @Spy
    @InjectMocks
    private ProjectOutsourcingIssueDedupCoordinator dedupCoordinator;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
        lenient().when(requestHasher.hash(any())).thenReturn("draft-hash");
        lenient().when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class)))
                .thenAnswer(invocation -> {
                    invocation.getArgument(0, ProjectOutsourcingCommandDedupDO.class).setId(800L);
                    return 1;
                });
        lenient().when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any()))
                .thenReturn(1);
        lenient().when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-A"))
                .thenReturn(stockBalance(PROJECT_ID, "WH-A", "Warehouse A"));
        lenient().when(orderMapper.selectById(ORDER_ID)).thenReturn(order("RELEASED"));
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void testCreateAndUpdate_deriveProjectAndAllowDraftOnly() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RELEASED"));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID))
                .thenReturn(Collections.singletonList(orderItem()));
        when(issueMapper.insert(any(ProjectOutsourcingIssueDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingIssueDO.class).setId(ISSUE_ID);
            return 1;
        });
        when(issueItemMapper.insert(any(ProjectOutsourcingIssueItemDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingIssueItemDO.class).setId(101L);
            return 1;
        });

        assertEquals(ISSUE_ID, service.createIssue(createRequest(), OPERATOR_ID));

        ArgumentCaptor<ProjectOutsourcingIssueDO> header = ArgumentCaptor.forClass(ProjectOutsourcingIssueDO.class);
        verify(issueMapper).insert(header.capture());
        assertEquals(PROJECT_ID, header.getValue().getProjectId());
        assertEquals("DRAFT", header.getValue().getStatus());
        ArgumentCaptor<ProjectOutsourcingIssueItemDO> item =
                ArgumentCaptor.forClass(ProjectOutsourcingIssueItemDO.class);
        verify(issueItemMapper).insert(item.capture());
        assertEquals(MATERIAL_ID, item.getValue().getMaterialId());
        assertEquals("WH-A", item.getValue().getSourceWarehouseCode());
        assertEquals("Warehouse A", item.getValue().getSourceWarehouseName());
        assertEquals("outsourcing:" + VENDOR_ID, item.getValue().getTargetWarehouseCode());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> createLog =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(createLog.capture());
        assertNotNull(createLog.getValue().getBeforeSnapshot());
        assertNotNull(createLog.getValue().getAfterSnapshot());

        ProjectOutsourcingIssueDO confirmed = issue("CONFIRMED");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(confirmed);
        assertServiceException(() -> service.updateIssue(updateRequest(), OPERATOR_ID),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_STATUS_INVALID);
        verify(issueItemMapper, never()).deleteByIssueId(ISSUE_ID);
    }

    @Test
    void testCreate_rejectsSourceWarehouseMissingFromProjectStockBalance() {
        arrangeCreate();
        ProjectOutsourcingIssueCreateDTO request = createRequest();
        request.getItems().get(0).setSourceWarehouseCode("WH-MISSING");

        assertServiceException(() -> service.createIssue(request, OPERATOR_ID),
                OUTSOURCING_WAREHOUSE_INVALID);

        verify(stockBalanceMapper).selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-MISSING");
        verify(issueMapper, never()).insert(any(ProjectOutsourcingIssueDO.class));
        verify(issueItemMapper, never()).insert(any(ProjectOutsourcingIssueItemDO.class));
    }

    @Test
    void testCreate_prevalidatesEverySourceWarehouseBeforePersistingAnyRow() {
        arrangeCreate();
        ProjectOutsourcingOrderItemDO secondOrderItem = orderItem(ORDER_ITEM_ID + 1);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID))
                .thenReturn(Arrays.asList(orderItem(), secondOrderItem));
        ProjectOutsourcingIssueCreateDTO request = createRequest();
        request.setItems(Arrays.asList(request.getItems().get(0), new ProjectOutsourcingIssueItemDTO()
                .setOrderItemId(secondOrderItem.getId()).setQuantity(new BigDecimal("1.0000"))
                .setSourceWarehouseCode("WH-MISSING")));

        assertServiceException(() -> service.createIssue(request, OPERATOR_ID),
                OUTSOURCING_WAREHOUSE_INVALID);

        InOrder validationOrder = inOrder(stockBalanceMapper);
        validationOrder.verify(stockBalanceMapper)
                .selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-A");
        validationOrder.verify(stockBalanceMapper)
                .selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-MISSING");
        verify(issueMapper, never()).insert(any(ProjectOutsourcingIssueDO.class));
        verify(issueItemMapper, never()).insert(any(ProjectOutsourcingIssueItemDO.class));
    }

    @Test
    void testCreate_resolvesEveryWarehouseSnapshotBeforeFirstPersistence() {
        arrangeCreate();
        ProjectOutsourcingOrderItemDO secondOrderItem = orderItem(ORDER_ITEM_ID + 1);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID))
                .thenReturn(Arrays.asList(orderItem(), secondOrderItem));
        when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-B"))
                .thenReturn(stockBalance(PROJECT_ID, "WH-B", "Warehouse B"));
        ProjectOutsourcingIssueCreateDTO request = createRequest();
        request.setItems(Arrays.asList(request.getItems().get(0), new ProjectOutsourcingIssueItemDTO()
                .setOrderItemId(secondOrderItem.getId()).setQuantity(new BigDecimal("1.0000"))
                .setSourceWarehouseCode(" wh-b ")));

        assertEquals(ISSUE_ID, service.createIssue(request, OPERATOR_ID));

        InOrder persistenceOrder = inOrder(stockBalanceMapper, issueMapper, issueItemMapper);
        persistenceOrder.verify(stockBalanceMapper)
                .selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-A");
        persistenceOrder.verify(stockBalanceMapper)
                .selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-B");
        persistenceOrder.verify(issueMapper).insert(any(ProjectOutsourcingIssueDO.class));
        persistenceOrder.verify(issueItemMapper, times(2)).insert(any(ProjectOutsourcingIssueItemDO.class));
    }

    @Test
    void testUpdate_rejectsSourceWarehouseOwnedByAnotherProject() {
        arrangeUpdate();
        ProjectOutsourcingIssueUpdateDTO request = updateRequest();
        request.getItems().get(0).setSourceWarehouseCode("WH-FOREIGN");
        when(stockBalanceMapper.selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-FOREIGN"))
                .thenReturn(stockBalance(PROJECT_ID + 1, "WH-FOREIGN", "Foreign Warehouse"));

        assertServiceException(() -> service.updateIssue(request, OPERATOR_ID),
                OUTSOURCING_WAREHOUSE_INVALID);

        verify(stockBalanceMapper).selectAnyByProjectAndWarehouse(PROJECT_ID, "WH-FOREIGN");
        verify(issueMapper, never()).updateById(any(ProjectOutsourcingIssueDO.class));
        verify(issueItemMapper, never()).deleteByIssueId(ISSUE_ID);
        verify(issueItemMapper, never()).insert(any(ProjectOutsourcingIssueItemDO.class));
    }

    @Test
    void testCreate_prevalidatesBeforeMappersAndRejectsDuplicateNumber() {
        ProjectOutsourcingIssueCreateDTO invalid = createRequest();
        invalid.getItems().get(0).setQuantity(BigDecimal.ZERO);
        assertServiceException(() -> service.createIssue(invalid, OPERATOR_ID), OUTSOURCING_QUANTITY_INVALID);
        verifyNoInteractions(issueMapper, issueItemMapper, orderMapper, orderItemMapper);

        when(issueMapper.selectByIssueNo("ISS-001")).thenReturn(issue("DRAFT"));
        assertServiceException(() -> service.createIssue(createRequest(), OPERATOR_ID),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_NO_DUPLICATE);
        verify(orderMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    void testCreate_requestIdReplaysSamePayloadAndRejectsDifferentPayload() {
        arrangeCreate();
        ProjectOutsourcingRequestHasher realHasher = new ProjectOutsourcingRequestHasher();
        when(requestHasher.hash(any())).thenAnswer(invocation -> realHasher.hash(invocation.getArgument(0)));
        ProjectOutsourcingCommandDedupDO[] inserted = new ProjectOutsourcingCommandDedupDO[1];
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            ProjectOutsourcingCommandDedupDO command = invocation.getArgument(0);
            if (inserted[0] != null) {
                throw new DuplicateKeyException("dedup");
            }
            command.setId(801L);
            inserted[0] = command;
            return 1;
        });
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("create-1", "CREATE_ISSUE"))
                .thenAnswer(invocation -> inserted[0]);
        when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(1);

        assertEquals(ISSUE_ID, service.createIssue(createRequest(), OPERATOR_ID));
        assertEquals(ISSUE_ID, service.createIssue(createRequest(), OPERATOR_ID));
        verify(issueMapper, times(1)).insert(any(ProjectOutsourcingIssueDO.class));
        verify(commandDedupMapper, times(2)).insert(any(ProjectOutsourcingCommandDedupDO.class));

        ProjectOutsourcingIssueCreateDTO changed = createRequest().setRemark("different");
        assertServiceException(() -> service.createIssue(changed, OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);
        verify(issueMapper, times(1)).insert(any(ProjectOutsourcingIssueDO.class));
    }

    @Test
    void testUpdate_requestIdReplaysSamePayloadAndRejectsDifferentPayload() {
        arrangeUpdate();
        ProjectOutsourcingRequestHasher realHasher = new ProjectOutsourcingRequestHasher();
        when(requestHasher.hash(any())).thenAnswer(invocation -> realHasher.hash(invocation.getArgument(0)));
        ProjectOutsourcingCommandDedupDO[] inserted = new ProjectOutsourcingCommandDedupDO[1];
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            ProjectOutsourcingCommandDedupDO command = invocation.getArgument(0);
            if (inserted[0] != null) {
                throw new DuplicateKeyException("dedup");
            }
            command.setId(802L);
            inserted[0] = command;
            return 1;
        });
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("update-1", "UPDATE_ISSUE"))
                .thenAnswer(invocation -> inserted[0]);
        when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(1);

        service.updateIssue(updateRequest(), OPERATOR_ID);
        service.updateIssue(updateRequest(), OPERATOR_ID);
        verify(issueMapper, times(1)).updateById(any(ProjectOutsourcingIssueDO.class));

        ProjectOutsourcingIssueUpdateDTO changed = updateRequest().setRemark("different");
        assertServiceException(() -> service.updateIssue(changed, OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);
        verify(issueMapper, times(1)).updateById(any(ProjectOutsourcingIssueDO.class));
    }

    @Test
    void testCreate_rejectsInvisibleOrderBeforeStartingDedup() {
        when(orderMapper.selectById(ORDER_ID)).thenReturn(null);

        assertServiceException(() -> service.createIssue(createRequest(), OPERATOR_ID),
                OUTSOURCING_ORDER_NOT_EXISTS);

        verify(orderMapper).selectById(ORDER_ID);
        verify(orderMapper, never()).selectByIdForUpdate(ORDER_ID);
        verifyNoInteractions(commandDedupMapper);
        verify(issueMapper, never()).insert(any(ProjectOutsourcingIssueDO.class));
        verifyNoInteractions(orderItemMapper, issueItemMapper, operationLogService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "project", "tenant"})
    void testCreate_rejectsOrderContextChangedAfterDedupBeforePersisting(String field) {
        ProjectOutsourcingOrderDO visible = order("RELEASED");
        ProjectOutsourcingOrderDO locked = order("RELEASED");
        if ("id".equals(field)) {
            locked.setId(ORDER_ID + 1);
        } else if ("project".equals(field)) {
            locked.setProjectId(PROJECT_ID + 1);
        } else {
            locked.setTenantId(TENANT_ID + 1);
        }
        when(orderMapper.selectById(ORDER_ID)).thenReturn(visible);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(locked);

        assertServiceException(() -> service.createIssue(createRequest(), OPERATOR_ID),
                OUTSOURCING_ORDER_STATUS_INVALID);

        InOrder order = inOrder(orderMapper, commandDedupMapper);
        order.verify(orderMapper).selectById(ORDER_ID);
        order.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        order.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        verify(issueMapper, never()).insert(any(ProjectOutsourcingIssueDO.class));
    }

    @Test
    void testUpdate_rejectsInvisibleIssueBeforeStartingDedup() {
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(null);

        assertServiceException(() -> service.updateIssue(updateRequest(), OPERATOR_ID),
                OUTSOURCING_ISSUE_NOT_EXISTS);

        verify(issueMapper).selectVisibleById(ISSUE_ID);
        verifyNoInteractions(commandDedupMapper);
        verify(issueMapper, never()).updateById(any(ProjectOutsourcingIssueDO.class));
        verifyNoInteractions(orderMapper, orderItemMapper, issueItemMapper, operationLogService);
    }

    @Test
    void testCreateAndActions_prevalidateRequiredTextUnicodeLengthAndPhysicalSource() {
        ProjectOutsourcingIssueCreateDTO invalid = createRequest().setRemark("\u3000");
        assertThrows(IllegalArgumentException.class, () -> service.createIssue(invalid, OPERATOR_ID));
        verifyNoInteractions(issueMapper, issueItemMapper, orderMapper, orderItemMapper);

        org.mockito.Mockito.reset(issueMapper, issueItemMapper, orderMapper, orderItemMapper);
        ProjectOutsourcingIssueCreateDTO virtualSource = createRequest();
        virtualSource.getItems().get(0).setSourceWarehouseCode("OutSourcing:600");
        assertServiceException(() -> service.createIssue(virtualSource, OPERATOR_ID), OUTSOURCING_WAREHOUSE_INVALID);
        verifyNoInteractions(issueMapper, issueItemMapper, orderMapper, orderItemMapper);

        org.mockito.Mockito.reset(issueMapper, issueItemMapper, orderMapper, orderItemMapper);
        ProjectOutsourcingActionDTO invalidAction = action("confirm-invalid").setReason(" ");
        assertThrows(IllegalArgumentException.class,
                () -> service.confirmIssue(ISSUE_ID, invalidAction, OPERATOR_ID));
        verifyNoInteractions(issueMapper, issueItemMapper, orderMapper, orderItemMapper);

        org.mockito.Mockito.reset(issueMapper, issueItemMapper, orderMapper, orderItemMapper);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order("RELEASED"));
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RELEASED"));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Collections.singletonList(orderItem()));
        when(issueMapper.insert(any(ProjectOutsourcingIssueDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingIssueDO.class).setId(ISSUE_ID);
            return 1;
        });
        when(issueItemMapper.insert(any(ProjectOutsourcingIssueItemDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingIssueItemDO.class).setId(101L);
            return 1;
        });
        assertEquals(ISSUE_ID, service.createIssue(
                createRequest().setRemark(repeatCodePoint(0x1F680, 500)), OPERATOR_ID));
    }

    @Test
    void testUpdateDraft_locksOrderBeforeIssueAndDeleteUsesSameParentFirstOrder() {
        ProjectOutsourcingIssueDO draft = issue("DRAFT");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RELEASED"));
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(draft);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Collections.singletonList(orderItem()));
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(issueItem()));
        when(issueMapper.updateById(draft)).thenReturn(1);
        when(issueItemMapper.deleteByIssueId(ISSUE_ID)).thenReturn(1);
        when(issueItemMapper.insert(any(ProjectOutsourcingIssueItemDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingIssueItemDO.class).setId(102L);
            return 1;
        });

        service.updateIssue(updateRequest(), OPERATOR_ID);

        ArgumentCaptor<ProjectOutsourcingIssueItemDO> updatedItem =
                ArgumentCaptor.forClass(ProjectOutsourcingIssueItemDO.class);
        verify(issueItemMapper).insert(updatedItem.capture());
        assertEquals("WH-A", updatedItem.getValue().getSourceWarehouseCode());
        assertEquals("Warehouse A", updatedItem.getValue().getSourceWarehouseName());

        InOrder updateLocks = inOrder(issueMapper, orderMapper, issueItemMapper);
        updateLocks.verify(issueMapper).selectVisibleById(ISSUE_ID);
        updateLocks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        updateLocks.verify(issueMapper).selectByIdForUpdate(ISSUE_ID);
        updateLocks.verify(issueItemMapper).selectListByIssueIdForUpdate(ISSUE_ID);

        org.mockito.Mockito.reset(issueMapper, issueItemMapper, orderMapper, operationLogService);
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RELEASED"));
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(draft);
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(issueItem()));
        when(issueItemMapper.deleteByIssueId(ISSUE_ID)).thenReturn(1);
        when(issueMapper.deleteById(ISSUE_ID)).thenReturn(1);

        service.deleteIssue(ISSUE_ID, action("delete-1"), OPERATOR_ID);

        InOrder deleteLocks = inOrder(issueMapper, orderMapper, issueItemMapper);
        deleteLocks.verify(issueMapper).selectVisibleById(ISSUE_ID);
        deleteLocks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        deleteLocks.verify(issueMapper).selectByIdForUpdate(ISSUE_ID);
        deleteLocks.verify(issueItemMapper).selectListByIssueIdForUpdate(ISSUE_ID);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> deleteLog =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(deleteLog.capture());
        assertNotNull(deleteLog.getValue().getBeforeSnapshot());
        assertNotNull(deleteLog.getValue().getAfterSnapshot());
    }

    @Test
    void testDelete_completedReplayUsesDeletedRowVisibilityBeforeStartingDedup() {
        ProjectOutsourcingIssueDO draft = issue("DRAFT");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RELEASED"));
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(draft);
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(issueItem()));
        when(issueItemMapper.deleteByIssueId(ISSUE_ID)).thenReturn(1);
        when(issueMapper.deleteById(ISSUE_ID)).thenReturn(1);
        AtomicReference<ProjectOutsourcingCommandDedupDO> commandRef = new AtomicReference<>();
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            ProjectOutsourcingCommandDedupDO command = invocation.getArgument(0);
            command.setId(800L);
            commandRef.set(command);
            return 1;
        });

        service.deleteIssue(ISSUE_ID, action("delete-replay"), OPERATOR_ID);

        assertEquals("DELETE_ISSUE", commandRef.get().getAction());
        assertEquals("SUCCEEDED", commandRef.get().getStatus());
        assertEquals("DELETED", commandRef.get().getResultJson().get("status"));
        org.mockito.Mockito.clearInvocations(issueMapper, issueItemMapper, orderMapper, operationLogService,
                commandDedupMapper);
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(null);
        when(issueMapper.selectVisibleByIdIncludingDeleted(ISSUE_ID)).thenReturn(draft);
        doThrow(new DuplicateKeyException("duplicate"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("delete-replay", "DELETE_ISSUE"))
                .thenReturn(commandRef.get());

        service.deleteIssue(ISSUE_ID, action("delete-replay"), OPERATOR_ID);

        verify(issueMapper).selectVisibleById(ISSUE_ID);
        verify(issueMapper).selectVisibleByIdIncludingDeleted(ISSUE_ID);
        verify(commandDedupMapper).selectByRequestIdAndActionForUpdate("delete-replay", "DELETE_ISSUE");
        verifyNoInteractions(issueItemMapper, orderMapper, operationLogService);

        when(requestHasher.hash(any())).thenReturn("different-hash");
        assertServiceException(() -> service.deleteIssue(
                ISSUE_ID, action("delete-replay"), OPERATOR_ID), OUTSOURCING_IDEMPOTENCY_CONFLICT);
    }

    @Test
    void testDelete_crossTenantOrInvisibleDeletedRowDoesNotTouchDedup() {
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(null);
        when(issueMapper.selectVisibleByIdIncludingDeleted(ISSUE_ID)).thenReturn(null);

        assertServiceException(() -> service.deleteIssue(
                ISSUE_ID, action("hidden-delete"), OPERATOR_ID), OUTSOURCING_ISSUE_NOT_EXISTS);

        verify(issueMapper).selectVisibleById(ISSUE_ID);
        verify(issueMapper).selectVisibleByIdIncludingDeleted(ISSUE_ID);
        verifyNoInteractions(commandDedupMapper);
    }

    @Test
    void testConfirm_locksCanonicalOrderPostsOneTwoLegBatchAndMapsLedgerIdsByKey() {
        arrangeConfirm();
        Map<String, Long> ids = new LinkedHashMap<>();
        ids.put("OSI:100:101:SRC:P", 901L);
        ids.put("OSI:100:101:TGT:P", 902L);
        ProjectStockBatchPostResultDTO result = new ProjectStockBatchPostResultDTO();
        result.setLedgerIdByIdempotencyKey(ids);
        Map<String, String> names = new LinkedHashMap<>();
        names.put("OSI:100:101:SRC:P", "Warehouse A");
        names.put("OSI:100:101:TGT:P", "Vendor A");
        result.setWarehouseNameByIdempotencyKey(names);
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(result);

        service.confirmIssue(ISSUE_ID, action("confirm-1"), OPERATOR_ID);

        InOrder locks = inOrder(issueMapper, commandDedupMapper, orderMapper, issueItemMapper,
                orderItemMapper, materialMapper, stockPostingService);
        locks.verify(issueMapper).selectVisibleById(ISSUE_ID);
        locks.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        locks.verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        locks.verify(issueMapper).selectByIdForUpdate(ISSUE_ID);
        locks.verify(orderItemMapper).selectListByOrderIdForUpdate(ORDER_ID);
        locks.verify(issueItemMapper).selectListByIssueIdForUpdate(ISSUE_ID);
        locks.verify(materialMapper).selectByIdForUpdate(MATERIAL_ID);
        locks.verify(stockPostingService).postBatch(any(ProjectStockBatchPostReqDTO.class));

        ArgumentCaptor<ProjectOutsourcingCommandDedupDO> command =
                ArgumentCaptor.forClass(ProjectOutsourcingCommandDedupDO.class);
        verify(commandDedupMapper).insert(command.capture());
        assertEquals(TENANT_ID, command.getValue().getTenantId());

        ArgumentCaptor<ProjectStockBatchPostReqDTO> batch =
                ArgumentCaptor.forClass(ProjectStockBatchPostReqDTO.class);
        verify(stockPostingService).postBatch(batch.capture());
        assertEquals(2, batch.getValue().getMutations().size());
        assertMutation(batch.getValue().getMutations().get(0), "OUT", "WH-A", "OSI:100:101:SRC:P", null);
        assertMutation(batch.getValue().getMutations().get(1), "IN", "outsourcing:600",
                "OSI:100:101:TGT:P", null);
        verify(issueItemMapper).updateConfirmationFacts(101L, new BigDecimal("12.34"),
                "Warehouse A", 901L, 902L);
        verify(orderMapper).updateStatus(ORDER_ID, "RELEASED", "IN_PROGRESS");
        verify(stockPostingService, times(1)).postBatch(any(ProjectStockBatchPostReqDTO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testConfirm_beforeSnapshotIsCapturedBeforeValuationFactsAreFrozen() {
        arrangeConfirm();
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(postResult());

        service.confirmIssue(ISSUE_ID, action("confirm-snapshot"), OPERATOR_ID);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> log =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(log.capture());
        List<Map<String, Object>> beforeItems =
                (List<Map<String, Object>>) log.getValue().getBeforeSnapshot().get("items");
        List<Map<String, Object>> afterItems =
                (List<Map<String, Object>>) log.getValue().getAfterSnapshot().get("items");
        assertNull(beforeItems.get(0).get("inventoryUnitCost"));
        assertEquals(new BigDecimal("12.34"), afterItems.get(0).get("inventoryUnitCost"));
    }

    @Test
    void testConfirm_successReplayReturnsWithoutSecondMutationWhilePartialOrDifferentPayloadConflicts() {
        ProjectOutsourcingIssueDO visible = issue("CONFIRMED");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(visible);
        when(requestHasher.hash(any())).thenReturn("same-hash");
        doThrow(new DuplicateKeyException("dedup")).when(commandDedupMapper)
                .insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("confirm-replay", "CONFIRM_ISSUE"))
                .thenReturn(dedup("SUCCEEDED", "same-hash"));
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(visible);

        service.confirmIssue(ISSUE_ID, action("confirm-replay"), OPERATOR_ID);
        verifyNoInteractions(stockPostingService, operationLogService);

        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("confirm-conflict", "CONFIRM_ISSUE"))
                .thenReturn(dedup("SUCCEEDED", "different-hash"));
        assertServiceException(() -> service.confirmIssue(ISSUE_ID, action("confirm-conflict"), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("confirm-pending", "CONFIRM_ISSUE"))
                .thenReturn(dedup("PENDING", "same-hash"));
        assertServiceException(() -> service.confirmIssue(ISSUE_ID, action("confirm-pending"), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
    }

    @Test
    void testConfirm_delegatesLockedSourceValidationAndPropagatesFailureBeforeConfirmation() {
        arrangeConfirm();
        doThrow(exception(OUTSOURCING_WAREHOUSE_INVALID)).when(stockPostingService)
                .postBatch(any(ProjectStockBatchPostReqDTO.class));

        assertServiceException(() -> service.confirmIssue(
                ISSUE_ID, action("warehouse-invalid"), OPERATOR_ID), OUTSOURCING_WAREHOUSE_INVALID);

        verify(issueMapper, never()).markConfirmed(eq(ISSUE_ID), any(), any(), any());
    }

    @Test
    void testConfirm_rejectsPersistedTargetWarehouseForDifferentVendorBeforePosting() {
        arrangeConfirm();
        ProjectOutsourcingIssueItemDO corrupted = issueItem();
        corrupted.setTargetWarehouseCode("outsourcing:999");
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(corrupted));

        assertServiceException(() -> service.confirmIssue(
                ISSUE_ID, action("wrong-target-vendor"), OPERATOR_ID), OUTSOURCING_WAREHOUSE_INVALID);

        verifyNoInteractions(stockPostingService);
        verify(issueMapper, never()).markConfirmed(eq(ISSUE_ID), any(), any(), any());
    }

    @Test
    void testConfirm_allowsPartiallyReceivedOrderWithoutRewritingOrderStatus() {
        arrangeConfirm();
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("PARTIALLY_RECEIVED"));
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(postResult());

        service.confirmIssue(ISSUE_ID, action("confirm-after-partial-receipt"), OPERATOR_ID);

        verify(orderMapper, never()).updateStatus(any(), any(), any());
        verify(issueMapper).markConfirmed(eq(ISSUE_ID), eq("confirm-after-partial-receipt"),
                eq(OPERATOR_ID), any());
    }

    @Test
    void testConfirm_rejectsNegativeInventoryValuationBeforePosting() {
        arrangeConfirm();
        ProjectMaterialDO material = material();
        material.setReferencePrice(new BigDecimal("-0.01"));
        when(materialMapper.selectByIdForUpdate(MATERIAL_ID)).thenReturn(material);

        assertServiceException(() -> service.confirmIssue(
                ISSUE_ID, action("negative-cost"), OPERATOR_ID), OUTSOURCING_ORDER_ITEM_INVALID);

        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));
    }

    @Test
    void testConfirm_rejectsInventoryAmountOutsideLedgerPrecisionBeforePosting() {
        arrangeConfirm();
        ProjectOutsourcingIssueItemDO item = issueItem()
                .setQuantity(new BigDecimal("99999999999999.9999"));
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(item));
        ProjectMaterialDO material = material();
        material.setReferencePrice(new BigDecimal("9999999999999999.99"));
        when(materialMapper.selectByIdForUpdate(MATERIAL_ID)).thenReturn(material);

        assertServiceException(() -> service.confirmIssue(
                ISSUE_ID, action("overflow-cost"), OPERATOR_ID), OUTSOURCING_ORDER_ITEM_INVALID);

        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));
    }

    @Test
    void testConfirm_acceptsInventoryUnitCostWithOnlyTrailingFractionZeros() {
        arrangeConfirm();
        ProjectMaterialDO material = material();
        material.setReferencePrice(new BigDecimal("12.3400"));
        when(materialMapper.selectByIdForUpdate(MATERIAL_ID)).thenReturn(material);
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(postResult());

        service.confirmIssue(ISSUE_ID, action("trailing-zero-cost"), OPERATOR_ID);

        verify(issueItemMapper).updateConfirmationFacts(101L, new BigDecimal("12.34"),
                "Warehouse A", 901L, 902L);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testConfirm_confirmationFactsMustAffectExactlyOneRow(int affectedRows) {
        arrangeConfirm();
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(postResult());
        when(issueItemMapper.updateConfirmationFacts(eq(101L), any(BigDecimal.class),
                eq("Warehouse A"), eq(901L), eq(902L))).thenReturn(affectedRows);

        assertServiceException(() -> service.confirmIssue(
                ISSUE_ID, action("facts-" + affectedRows), OPERATOR_ID), OUTSOURCING_PERSISTENCE_FAILED);

        verify(issueMapper, never()).markConfirmed(eq(ISSUE_ID), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testConfirm_headerTransitionMustAffectExactlyOneRow(int affectedRows) {
        arrangeConfirm();
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(postResult());
        when(issueMapper.markConfirmed(eq(ISSUE_ID), any(), eq(OPERATOR_ID), any()))
                .thenReturn(affectedRows);

        assertServiceException(() -> service.confirmIssue(
                ISSUE_ID, action("header-" + affectedRows), OPERATOR_ID), OUTSOURCING_PERSISTENCE_FAILED);

        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
    }

    @Test
    void testConfirm_overIssueIdentifiesDisplayedRowAndProduct() {
        assertOverIssueIdentifiesRow("UI制作测试件", "UI制作测试件");
    }

    @Test
    void testConfirm_overIssueIdentifiesDisplayedRowWithoutProductName() {
        assertOverIssueIdentifiesRow(null, "未命名产品");
    }

    private void assertOverIssueIdentifiesRow(String productName, String displayedName) {
        ReflectionTestUtils.setField(service, "quantityPolicy", new ProjectOutsourcingQuantityPolicy());
        ProjectOutsourcingIssueDO draft = issue("DRAFT");
        ProjectOutsourcingOrderDO order = order("RELEASED").setVirtualFlow(true)
                .setOrderType("REPAIR").setProductNameSnapshot(productName);
        ProjectOutsourcingOrderItemDO exceeded = orderItem().setMaterialNameSnapshot(null);
        ProjectOutsourcingOrderItemDO other = orderItem(301L);
        ProjectOutsourcingIssueItemDO first = issueItem().setOrderItemId(other.getId());
        ProjectOutsourcingIssueItemDO second = issueItem().setId(102L).setQuantity(new BigDecimal("3.0000"));
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(draft);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Arrays.asList(exceeded, other));
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID)).thenReturn(Arrays.asList(first, second));
        when(issueItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(Arrays.asList(ORDER_ITEM_ID, other.getId())))
                .thenReturn(Collections.singletonMap(ORDER_ITEM_ID, new BigDecimal("3.0000")));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.confirmIssue(ISSUE_ID, action("over-issue-row"), OPERATOR_ID));

        assertEquals(OUTSOURCING_QUANTITY_EXCEEDED.getCode(), error.getCode());
        assertEquals("外协发出确认失败：发出明细第 2 行（" + displayedName + "），填写 3，剩余可发 2", error.getMessage());
        assertEquals("DRAFT", draft.getStatus());
        verify(issueMapper, never()).markConfirmed(any(), any(), any(), any());
    }

    @Test
    void testConfirm_overIssueStockFailureAndLogFailureExposeRollbackBoundaries() {
        arrangeConfirm();
        doThrow(exception(OUTSOURCING_QUANTITY_EXCEEDED)).when(quantityPolicy)
                .validateIssueCandidate(any(ProjectOutsourcingOrderItemDO.class), any(BigDecimal.class),
                        any(BigDecimal.class), any(String.class));
        assertServiceException(() -> service.confirmIssue(ISSUE_ID, action("over"), OPERATOR_ID),
                OUTSOURCING_QUANTITY_EXCEEDED);
        verify(stockPostingService, never()).postBatch(any(ProjectStockBatchPostReqDTO.class));

        arrangeConfirm();
        doAnswer(invocation -> null).when(quantityPolicy)
                .validateIssueCandidate(any(ProjectOutsourcingOrderItemDO.class), any(BigDecimal.class),
                        any(BigDecimal.class), any(String.class));
        doThrow(exception(OUTSOURCING_STOCK_NOT_ENOUGH)).when(stockPostingService)
                .postBatch(any(ProjectStockBatchPostReqDTO.class));
        assertServiceException(() -> service.confirmIssue(ISSUE_ID, action("stock"), OPERATOR_ID),
                OUTSOURCING_STOCK_NOT_ENOUGH);
        verify(issueMapper, never()).markConfirmed(eq(ISSUE_ID), any(), any(), any());

        arrangeConfirm();
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(postResult());
        doThrow(new IllegalStateException("operation log failed")).when(operationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.confirmIssue(ISSUE_ID, action("log"), OPERATOR_ID));
        assertEquals("operation log failed", failure.getMessage());
    }

    @Test
    void testReverse_postsExactLinkedLegsAndBlocksLaterIssueReceiptOrReconciliation() {
        ProjectOutsourcingIssueDO confirmed = issue("CONFIRMED");
        confirmed.setConfirmedAt(LocalDateTime.of(2026, 7, 28, 10, 0));
        ProjectOutsourcingIssueItemDO item = issueItem();
        item.setInventoryUnitCost(new BigDecimal("12.34"));
        item.setSourceStockLedgerId(901L);
        item.setTargetStockLedgerId(902L);
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(confirmed);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(confirmed);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("IN_PROGRESS"));
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID)).thenReturn(Collections.singletonList(item));
        when(requestHasher.hash(any())).thenReturn("reverse-hash");
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingCommandDedupDO.class).setId(801L);
            return 1;
        });
        when(issueMapper.isLatestConfirmedIssueForUpdate(ORDER_ID, ISSUE_ID)).thenReturn(true);
        when(childFactGuardMapper.hasConfirmedReceiptOrReconciliationForUpdate(ORDER_ID)).thenReturn(false);
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(postResult());
        when(issueMapper.markReversed(eq(ISSUE_ID), any(), eq(OPERATOR_ID), any(), any())).thenReturn(1);
        when(orderMapper.updateStatus(ORDER_ID, "IN_PROGRESS", "RELEASED")).thenReturn(1);
        when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(1);

        service.reverseIssue(ISSUE_ID, action("reverse-1"), OPERATOR_ID);

        ArgumentCaptor<ProjectStockBatchPostReqDTO> batch =
                ArgumentCaptor.forClass(ProjectStockBatchPostReqDTO.class);
        verify(stockPostingService).postBatch(batch.capture());
        assertMutation(batch.getValue().getMutations().get(0), "IN", "WH-A", "OSI:100:101:SRC:R", 901L);
        assertMutation(batch.getValue().getMutations().get(1), "OUT", "outsourcing:600",
                "OSI:100:101:TGT:R", 902L);

        ProjectOutsourcingIssueDO nonLatest = issue("CONFIRMED");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(nonLatest);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(nonLatest);
        when(issueMapper.isLatestConfirmedIssueForUpdate(ORDER_ID, ISSUE_ID)).thenReturn(false);
        assertServiceException(() -> service.reverseIssue(ISSUE_ID, action("reverse-lifo"), OPERATOR_ID),
                OUTSOURCING_REVERSAL_ORDER_INVALID);

        ProjectOutsourcingIssueDO withChildFacts = issue("CONFIRMED");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(withChildFacts);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(withChildFacts);
        when(issueMapper.isLatestConfirmedIssueForUpdate(ORDER_ID, ISSUE_ID)).thenReturn(true);
        when(childFactGuardMapper.hasConfirmedReceiptOrReconciliationForUpdate(ORDER_ID)).thenReturn(true);
        assertServiceException(() -> service.reverseIssue(ISSUE_ID, action("reverse-child"), OPERATOR_ID),
                OUTSOURCING_REVERSAL_ORDER_INVALID);
        verify(issueMapper, times(3)).isLatestConfirmedIssueForUpdate(ORDER_ID, ISSUE_ID);
        verify(childFactGuardMapper, times(2)).hasConfirmedReceiptOrReconciliationForUpdate(ORDER_ID);
        verify(stockPostingService, times(1)).postBatch(any(ProjectStockBatchPostReqDTO.class));
    }

    @Test
    void testGetIssueDetail_assemblesAuthoritativeQuantityFacts() {
        ProjectOutsourcingIssueDO draft = issue("DRAFT");
        ProjectOutsourcingIssueItemDO current = issueItem();
        ProjectOutsourcingOrderItemDO orderItem = orderItem();
        orderItem.setPlannedQuantity(new BigDecimal("5.0000"));
        orderItem.setCancelledQuantity(new BigDecimal("1.0000"));
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(draft);
        when(issueItemMapper.selectListByIssueId(ISSUE_ID)).thenReturn(Collections.singletonList(current));
        when(orderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(Collections.singletonList(orderItem));
        when(issueItemMapper.sumConfirmedNetQuantityByOrderItemIds(
                Collections.singletonList(ORDER_ITEM_ID)))
                .thenReturn(Collections.singletonMap(ORDER_ITEM_ID, new BigDecimal("2.0000")));

        ProjectOutsourcingIssueDetailDTO result = service.getIssueDetail(ISSUE_ID);

        assertEquals(ISSUE_ID, result.getIssue().getId());
        assertEquals(new BigDecimal("5.0000"), result.getItems().get(0).getPlannedQuantity());
        assertEquals(new BigDecimal("1.0000"), result.getItems().get(0).getCancelledQuantity());
        assertEquals(new BigDecimal("2.0000"), result.getItems().get(0).getConfirmedNetQuantity());
        assertEquals(new BigDecimal("2.0000"), result.getItems().get(0).getRemainingIssueQuantity());
    }

    @Test
    void testGetFractionalOrderItemIds_usesExistingFractionalFactsForInputsOnly() {
        ProjectOutsourcingOrderDO order = order("PARTIALLY_RECEIVED");
        order.setVirtualFlow(true);
        order.setOrderType("REPAIR");
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order);
        long largeId = 9007199254740993L;
        ProjectOutsourcingOrderItemDO fractionalPlan = orderItem(largeId);
        fractionalPlan.setPlannedQuantity(new BigDecimal("5.1234"));
        ProjectOutsourcingOrderItemDO fractionalCancellation = orderItem(301L);
        fractionalCancellation.setCancelledQuantity(new BigDecimal("0.5000"));
        ProjectOutsourcingOrderItemDO fractionalIssue = orderItem(302L);
        ProjectOutsourcingOrderItemDO wholeItem = orderItem(303L);
        ProjectOutsourcingOrderItemDO output = orderItem(304L);
        output.setItemRole("OUTPUT");
        output.setPlannedQuantity(new BigDecimal("5.5000"));
        when(orderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(Arrays.asList(
                fractionalPlan, fractionalCancellation, fractionalIssue, wholeItem, output));
        Map<Long, BigDecimal> confirmed = new LinkedHashMap<>();
        confirmed.put(302L, new BigDecimal("2.2500"));
        confirmed.put(303L, new BigDecimal("2.0000"));
        when(issueItemMapper.sumConfirmedNetQuantityByOrderItemIds(Arrays.asList(largeId, 301L, 302L, 303L)))
                .thenReturn(confirmed);

        assertEquals(Arrays.asList("9007199254740993", "301", "302"),
                service.getFractionalOrderItemIds(ORDER_ID));
    }

    @Test
    void testGetFractionalOrderItemIds_rejectsAnInvisibleOrderBeforeReadingFacts() {
        when(orderMapper.selectById(ORDER_ID)).thenReturn(null);

        assertServiceException(() -> service.getFractionalOrderItemIds(ORDER_ID), OUTSOURCING_ORDER_NOT_EXISTS);
        verifyNoInteractions(orderItemMapper, issueItemMapper);
    }

    @Test
    void testGetFractionalOrderItemIds_keepsPhysicalHistoryReadOnly() {
        ProjectOutsourcingOrderDO order = order("RELEASED");
        order.setVirtualFlow(false);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order);

        assertThrows(ServiceException.class, () -> service.getFractionalOrderItemIds(ORDER_ID));
        verifyNoInteractions(orderItemMapper, issueItemMapper);
    }

    @Test
    void testCreateIssueDraft_rejectsFractionWithoutAnExistingOrderFact() {
        arrangeCreate();
        arrangeVirtualDraftOrder(orderItem());
        lenient().when(issueItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(
                Collections.singletonList(ORDER_ITEM_ID)))
                .thenReturn(Collections.singletonMap(ORDER_ITEM_ID, new BigDecimal("1.0000")));
        ProjectOutsourcingIssueCreateDTO request = createRequest();
        request.getItems().get(0).setQuantity(new BigDecimal("1.2500"));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.createIssue(request, OPERATOR_ID));

        assertEquals(OUTSOURCING_QUANTITY_INVALID.getCode(), error.getCode());
        assertEquals("外协发料草稿保存失败：普通订单明细的发料数量须为正整数", error.getMessage());
        verify(issueMapper, never()).insert(any(ProjectOutsourcingIssueDO.class));
        verify(issueItemMapper, never()).insert(any(ProjectOutsourcingIssueItemDO.class));
    }

    @Test
    void testCreateIssueDraft_allowsRemainingFractionFromLockedConfirmedNet() {
        arrangeCreate();
        arrangeVirtualDraftOrder(orderItem());
        when(issueItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(
                Collections.singletonList(ORDER_ITEM_ID)))
                .thenReturn(Collections.singletonMap(ORDER_ITEM_ID, new BigDecimal("4.7500")));
        ProjectOutsourcingIssueCreateDTO request = createRequest();
        request.getItems().get(0).setQuantity(new BigDecimal("0.2500"));

        assertEquals(ISSUE_ID, service.createIssue(request, OPERATOR_ID));

        InOrder order = inOrder(orderItemMapper, issueItemMapper, issueMapper);
        order.verify(orderItemMapper).selectListByOrderIdForUpdate(ORDER_ID);
        order.verify(issueItemMapper).sumConfirmedNetQuantityByOrderItemIdsForUpdate(
                Collections.singletonList(ORDER_ITEM_ID));
        order.verify(issueMapper).insert(any(ProjectOutsourcingIssueDO.class));
    }

    @Test
    void testCreateIssueDraft_treatsOnlyTrailingZeroesAsIntegerWithoutExtraReads() {
        arrangeCreate();
        arrangeVirtualDraftOrder(orderItem());

        assertEquals(ISSUE_ID, service.createIssue(createRequest(), OPERATOR_ID));

        verify(issueItemMapper, never()).sumConfirmedNetQuantityByOrderItemIdsForUpdate(any());
    }

    @Test
    void testUpdateIssueDraft_preservesTheSameStoredFractionWithoutExtraReads() {
        arrangeUpdate();
        arrangeVirtualDraftOrder(orderItem());
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(issueItem().setQuantity(new BigDecimal("1.2500"))));
        ProjectOutsourcingIssueUpdateDTO request = updateRequest();
        request.getItems().get(0).setQuantity(new BigDecimal("1.25"));

        service.updateIssue(request, OPERATOR_ID);

        verify(issueItemMapper, never()).sumConfirmedNetQuantityByOrderItemIdsForUpdate(any());
        ArgumentCaptor<ProjectOutsourcingIssueItemDO> saved = ArgumentCaptor.forClass(ProjectOutsourcingIssueItemDO.class);
        verify(issueItemMapper).insert(saved.capture());
        assertEquals(0, new BigDecimal("1.2500").compareTo(saved.getValue().getQuantity()));
    }

    @Test
    void testUpdateIssueDraft_doesNotTransferAnExistingDraftFractionToAnotherOrderItem() {
        arrangeUpdate();
        long otherId = ORDER_ITEM_ID + 1;
        arrangeVirtualDraftOrder(orderItem(), orderItem(otherId));
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(issueItem().setQuantity(new BigDecimal("1.2500"))));
        lenient().when(issueItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(Collections.singletonList(otherId)))
                .thenReturn(Collections.emptyMap());
        ProjectOutsourcingIssueUpdateDTO request = updateRequest();
        request.getItems().get(0).setOrderItemId(otherId).setQuantity(new BigDecimal("1.25"));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.updateIssue(request, OPERATOR_ID));

        assertEquals(OUTSOURCING_QUANTITY_INVALID.getCode(), error.getCode());
        verify(issueMapper, never()).updateById(any(ProjectOutsourcingIssueDO.class));
        verify(issueItemMapper, never()).deleteByIssueId(ISSUE_ID);
    }

    @Test
    void testOrderStatus_firstConfirmEntersInProgressAndLastReverseReturnsReleased() {
        arrangeConfirm();
        when(stockPostingService.postBatch(any(ProjectStockBatchPostReqDTO.class))).thenReturn(postResult());
        service.confirmIssue(ISSUE_ID, action("status-confirm"), OPERATOR_ID);
        verify(orderMapper).updateStatus(ORDER_ID, "RELEASED", "IN_PROGRESS");

        ProjectOutsourcingIssueDO confirmed = issue("CONFIRMED");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(confirmed);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(confirmed);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("IN_PROGRESS"));
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(issueItemWithLedgers()));
        when(issueMapper.isLatestConfirmedIssueForUpdate(ORDER_ID, ISSUE_ID)).thenReturn(true);
        when(childFactGuardMapper.hasConfirmedReceiptOrReconciliationForUpdate(ORDER_ID)).thenReturn(false);
        when(issueMapper.countOtherConfirmedIssuesForUpdate(ORDER_ID, ISSUE_ID)).thenReturn(0L);
        when(issueMapper.markReversed(eq(ISSUE_ID), any(), eq(OPERATOR_ID), any(), any())).thenReturn(1);
        when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(1);
        when(orderMapper.updateStatus(ORDER_ID, "IN_PROGRESS", "RELEASED")).thenReturn(1);
        service.reverseIssue(ISSUE_ID, action("status-reverse"), OPERATOR_ID);
        verify(orderMapper).updateStatus(ORDER_ID, "IN_PROGRESS", "RELEASED");
    }

    private void arrangeConfirm() {
        ProjectOutsourcingIssueDO draft = issue("DRAFT");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(draft);
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RELEASED"));
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(issueItem()));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID))
                .thenReturn(Collections.singletonList(orderItem()));
        lenient().when(materialMapper.selectByIdForUpdate(MATERIAL_ID)).thenReturn(material());
        lenient().when(issueItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(
                Collections.singletonList(ORDER_ITEM_ID))).thenReturn(Collections.singletonMap(ORDER_ITEM_ID,
                new BigDecimal("1.0000")));
        when(requestHasher.hash(any())).thenReturn("confirm-hash");
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingCommandDedupDO.class).setId(801L);
            return 1;
        });
        lenient().when(issueItemMapper.updateConfirmationFacts(eq(101L), any(BigDecimal.class),
                eq("Warehouse A"), eq(901L), eq(902L))).thenReturn(1);
        lenient().when(issueMapper.markConfirmed(eq(ISSUE_ID), any(), eq(OPERATOR_ID), any())).thenReturn(1);
        lenient().when(orderMapper.updateStatus(any(), any(), any())).thenReturn(1);
        lenient().when(commandDedupMapper.updatePendingToSucceeded(any(), any(), any(), any())).thenReturn(1);
    }

    private void arrangeCreate() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RELEASED"));
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Collections.singletonList(orderItem()));
        lenient().when(issueMapper.insert(any(ProjectOutsourcingIssueDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingIssueDO.class).setId(ISSUE_ID);
            return 1;
        });
        lenient().when(issueItemMapper.insert(any(ProjectOutsourcingIssueItemDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingIssueItemDO.class).setId(101L);
            return 1;
        });
    }

    private void arrangeVirtualDraftOrder(ProjectOutsourcingOrderItemDO... items) {
        ProjectOutsourcingOrderDO order = order("RELEASED").setVirtualFlow(true).setOrderType("REPAIR");
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Arrays.asList(items));
    }

    private void arrangeUpdate() {
        ProjectOutsourcingIssueDO draft = issue("DRAFT");
        when(issueMapper.selectVisibleById(ISSUE_ID)).thenReturn(draft);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order("RELEASED"));
        when(issueMapper.selectByIdForUpdate(ISSUE_ID)).thenReturn(draft);
        when(orderItemMapper.selectListByOrderIdForUpdate(ORDER_ID)).thenReturn(Collections.singletonList(orderItem()));
        when(issueItemMapper.selectListByIssueIdForUpdate(ISSUE_ID))
                .thenReturn(Collections.singletonList(issueItem()));
        lenient().when(issueMapper.updateById(any(ProjectOutsourcingIssueDO.class))).thenReturn(1);
        lenient().when(issueItemMapper.deleteByIssueId(ISSUE_ID)).thenReturn(1);
        lenient().when(issueItemMapper.insert(any(ProjectOutsourcingIssueItemDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectOutsourcingIssueItemDO.class).setId(102L);
            return 1;
        });
    }

    private ProjectOutsourcingIssueCreateDTO createRequest() {
        return new ProjectOutsourcingIssueCreateDTO().setIssueNo("ISS-001").setOrderId(ORDER_ID)
                .setRequestId("create-1").setRemark("issue")
                .setItems(Collections.singletonList(new ProjectOutsourcingIssueItemDTO()
                        .setOrderItemId(ORDER_ITEM_ID).setQuantity(new BigDecimal("2.0000"))
                        .setSourceWarehouseCode(" wh-a ")));
    }

    private ProjectOutsourcingIssueUpdateDTO updateRequest() {
        return new ProjectOutsourcingIssueUpdateDTO().setId(ISSUE_ID).setRequestId("update-1")
                .setRemark("updated").setItems(createRequest().getItems());
    }

    private ProjectOutsourcingActionDTO action(String requestId) {
        return ProjectOutsourcingActionDTO.builder().requestId(requestId).reason("approved").build();
    }

    private ProjectOutsourcingOrderDO order(String status) {
        ProjectOutsourcingOrderDO order = ProjectOutsourcingOrderDO.builder().id(ORDER_ID)
                .projectId(PROJECT_ID).vendorId(VENDOR_ID)
                .vendorNameSnapshot("Vendor A").status(status).build();
        order.setTenantId(TENANT_ID);
        return order;
    }

    private ProjectOutsourcingOrderItemDO orderItem() {
        return orderItem(ORDER_ITEM_ID);
    }

    private ProjectOutsourcingOrderItemDO orderItem(Long id) {
        return ProjectOutsourcingOrderItemDO.builder().id(id).orderId(ORDER_ID).itemRole("INPUT")
                .materialId(MATERIAL_ID).materialCodeSnapshot("MAT-1").materialNameSnapshot("Material")
                .unitSnapshot("kg").plannedQuantity(new BigDecimal("5.0000"))
                .cancelledQuantity(BigDecimal.ZERO).build();
    }

    private ProjectOutsourcingIssueDO issue(String status) {
        return ProjectOutsourcingIssueDO.builder().id(ISSUE_ID).issueNo("ISS-001").orderId(ORDER_ID)
                .projectId(PROJECT_ID).status(status).build();
    }

    private ProjectOutsourcingIssueItemDO issueItem() {
        return ProjectOutsourcingIssueItemDO.builder().id(101L).issueId(ISSUE_ID).orderItemId(ORDER_ITEM_ID)
                .materialId(MATERIAL_ID).unitSnapshot("kg").quantity(new BigDecimal("2.0000"))
                .sourceWarehouseCode("WH-A").sourceWarehouseName("Warehouse A")
                .targetWarehouseCode("outsourcing:" + VENDOR_ID).targetWarehouseName("Vendor A").build();
    }

    private ProjectOutsourcingIssueItemDO issueItemWithLedgers() {
        return issueItem().setInventoryUnitCost(new BigDecimal("12.34"))
                .setSourceStockLedgerId(901L).setTargetStockLedgerId(902L);
    }

    private ProjectMaterialDO material() {
        return ProjectMaterialDO.builder().id(MATERIAL_ID).materialCode("MAT-1").materialName("Material")
                .unit("kg").referencePrice(new BigDecimal("12.34")).build();
    }

    private ProjectStockBalanceDO stockBalance(Long projectId, String warehouseCode, String warehouseName) {
        return ProjectStockBalanceDO.builder().id(990L).projectId(projectId).materialId(MATERIAL_ID)
                .warehouseCode(warehouseCode).warehouseName(warehouseName).build();
    }

    private ProjectOutsourcingCommandDedupDO dedup(String status, String hash) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("issueId", ISSUE_ID);
        result.put("status", "CONFIRMED");
        return ProjectOutsourcingCommandDedupDO.builder().id(801L).requestId("request")
                .action("CONFIRM_ISSUE").businessType("OUTSOURCING_ISSUE").businessId(ISSUE_ID)
                .requestHash(hash).status(status).resultId(ISSUE_ID).resultJson(result).build();
    }

    private ProjectStockBatchPostResultDTO postResult() {
        ProjectStockBatchPostResultDTO result = new ProjectStockBatchPostResultDTO();
        result.setLedgerIds(Arrays.asList(901L, 902L));
        Map<String, Long> ids = new LinkedHashMap<>();
        ids.put("OSI:100:101:SRC:P", 901L);
        ids.put("OSI:100:101:TGT:P", 902L);
        result.setLedgerIdByIdempotencyKey(ids);
        Map<String, String> names = new LinkedHashMap<>();
        names.put("OSI:100:101:SRC:P", "Warehouse A");
        names.put("OSI:100:101:TGT:P", "Vendor A");
        result.setWarehouseNameByIdempotencyKey(names);
        return result;
    }

    private static String repeatCodePoint(int codePoint, int count) {
        StringBuilder value = new StringBuilder();
        for (int i = 0; i < count; i++) {
            value.appendCodePoint(codePoint);
        }
        return value.toString();
    }

    private void assertMutation(ProjectStockMutationDTO mutation, String direction, String warehouse,
                                String idempotencyKey, Long reverseSourceLedgerId) {
        assertEquals(direction, mutation.getDirection());
        assertEquals(warehouse, mutation.getWarehouseCode());
        assertEquals(PROJECT_ID, mutation.getProjectId());
        assertEquals(MATERIAL_ID, mutation.getMaterialId());
        assertEquals(new BigDecimal("2.0000"), mutation.getQuantity());
        assertEquals(new BigDecimal("12.34"), mutation.getUnitPrice());
        assertEquals(idempotencyKey, mutation.getIdempotencyKey());
        assertEquals(reverseSourceLedgerId, mutation.getReverseSourceLedgerId());
    }

}
