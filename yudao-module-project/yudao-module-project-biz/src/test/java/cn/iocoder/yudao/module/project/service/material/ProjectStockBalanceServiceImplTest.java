package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectInventoryWarningEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectStockBalanceServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectStockBalanceServiceImpl projectStockBalanceService;

    @Mock
    private ProjectStockBalanceMapper projectStockBalanceMapper;
    @Mock
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;
    @Mock
    private ProjectWarehouseService warehouseService;
    // 本类隔离验证记账编排；跨仓总量和事务由 ProjectRealWarehouseStockTest 使用真实 Mapper 验证。
    @Mock
    private ProjectUnifiedStockService unifiedStockService;

    @BeforeEach
    void setContext() {
        LoginUser user = new LoginUser();
        user.setId(7L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        lenient().when(warehouseService.requireAvailableByCode(eq("A01"), anyString()))
                .thenReturn(ProjectWarehouseDO.builder().id(1L).code("A01").name("成品仓").status(0).build());
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testIncreaseStock_createsBalanceAndLedger() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-100-300", new BigDecimal("3.0000"));
        when(projectStockBalanceMapper.insert(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(1);

        projectStockBalanceService.increaseStock(reqDTO);

        ArgumentCaptor<ProjectStockBalanceDO> balanceCaptor = ArgumentCaptor.forClass(ProjectStockBalanceDO.class);
        verify(projectStockBalanceMapper).insert(balanceCaptor.capture());
        assertEquals(10L, balanceCaptor.getValue().getMaterialId());
        assertEquals(0L, balanceCaptor.getValue().getProjectId());
        assertEquals("A01", balanceCaptor.getValue().getWarehouseCode());
        assertBigDecimal("3.0000", balanceCaptor.getValue().getCurrentQty());
        assertBigDecimal("3.0000", balanceCaptor.getValue().getAvailableQty());
        assertBigDecimal("0.0000", balanceCaptor.getValue().getLockedQty());

        ArgumentCaptor<ProjectStockLedgerDO> ledgerCaptor = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        verify(projectStockLedgerMapper).insert(ledgerCaptor.capture());
        assertEquals("in", ledgerCaptor.getValue().getDirection());
        assertEquals("A01", ledgerCaptor.getValue().getWarehouseCode());
        assertEquals(ProjectBizTypeConstants.PRODUCT_INBOUND, ledgerCaptor.getValue().getBizType());
        assertEquals(100L, ledgerCaptor.getValue().getBizId());
        assertEquals(300L, ledgerCaptor.getValue().getBizItemId());
        assertEquals("stock-in-100-300", ledgerCaptor.getValue().getIdempotencyKey());
        assertBigDecimal("3.0000", ledgerCaptor.getValue().getChangeQty());
        assertBigDecimal("0.0000", ledgerCaptor.getValue().getBeforeQty());
        assertBigDecimal("3.0000", ledgerCaptor.getValue().getAfterQty());
        assertNotNull(ledgerCaptor.getValue().getCreateTime());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-1"})
    void testIncreaseStock_nonPositiveQtyFailsBeforePersistence(String qty) {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-invalid", qty == null ? null : new BigDecimal(qty));

        ServiceException failure = assertThrows(ServiceException.class,
                () -> projectStockBalanceService.increaseStock(reqDTO));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("数量"));
        verifyNoInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-1"})
    void testDecreaseStock_nonPositiveQtyFailsBeforePersistence(String qty) {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-out-invalid", qty == null ? null : new BigDecimal(qty));

        ServiceException failure = assertThrows(ServiceException.class,
                () -> projectStockBalanceService.decreaseStock(reqDTO));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("数量"));
        verifyNoInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testIncreaseStock_idempotentWithExistingLedger() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-100-300", new BigDecimal("3.0000"));
        when(projectStockLedgerMapper.selectByIdempotencyKey(anyString())).thenAnswer(invocation ->
                "stock-in-100-300".equals(invocation.getArgument(0))
                        ? ledger(reqDTO, "in", 900L) : null);

        projectStockBalanceService.increaseStock(reqDTO);

        InOrder inOrder = inOrder(projectStockBalanceMapper, projectStockLedgerMapper);
        inOrder.verify(projectStockBalanceMapper).selectByScopeForUpdate(eq(10L), eq(0L), eq("A01"));
        inOrder.verify(projectStockLedgerMapper).selectByIdempotencyKey(eq("stock-in-100-300"));
        verify(projectStockBalanceMapper, never()).insert(any(ProjectStockBalanceDO.class));
        verify(projectStockBalanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testDecreaseStock_updatesBalanceAndWritesNegativeLedger() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-out-101-301", new BigDecimal("3.0000"));
        reqDTO.setBizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND);
        reqDTO.setBizNo("CK-001");
        reqDTO.setBizId(101L);
        reqDTO.setBizItemId(301L);
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(1);

        projectStockBalanceService.decreaseStock(reqDTO);

        ArgumentCaptor<ProjectStockBalanceDO> balanceCaptor = ArgumentCaptor.forClass(ProjectStockBalanceDO.class);
        verify(projectStockBalanceMapper).updateById(balanceCaptor.capture());
        assertEquals(500L, balanceCaptor.getValue().getId());
        assertBigDecimal("7.0000", balanceCaptor.getValue().getCurrentQty());
        assertBigDecimal("5.0000", balanceCaptor.getValue().getAvailableQty());
        assertEquals(3, balanceCaptor.getValue().getVersion());

        ArgumentCaptor<ProjectStockLedgerDO> ledgerCaptor = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        verify(projectStockLedgerMapper).insert(ledgerCaptor.capture());
        assertEquals("out", ledgerCaptor.getValue().getDirection());
        assertBigDecimal("-3.0000", ledgerCaptor.getValue().getChangeQty());
        assertBigDecimal("10.0000", ledgerCaptor.getValue().getBeforeQty());
        assertBigDecimal("7.0000", ledgerCaptor.getValue().getAfterQty());

        ArgumentCaptor<ProjectInventoryWarningEvent> eventCaptor =
                ArgumentCaptor.forClass(ProjectInventoryWarningEvent.class);
        InOrder order = inOrder(projectStockBalanceMapper, projectStockLedgerMapper, applicationEventPublisher);
        order.verify(projectStockBalanceMapper).selectByScopeForUpdate(eq(10L), eq(0L), eq("A01"));
        order.verify(projectStockLedgerMapper).selectByIdempotencyKey(eq("stock-out-101-301"));
        order.verify(projectStockBalanceMapper).updateById(any(ProjectStockBalanceDO.class));
        order.verify(projectStockLedgerMapper).insert(any(ProjectStockLedgerDO.class));
        order.verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(10L, eventCaptor.getValue().getMaterialId());
    }

    @Test
    void testDecreaseStock_idempotentWithExistingLedgerDoesNotPublishEvent() {
        ProjectStockAdjustReqDTO reqDTO = outboundReq("stock-out-101-301");
        when(projectStockLedgerMapper.selectByIdempotencyKey(eq("stock-out-101-301")))
                .thenReturn(ledger(reqDTO, "out", 900L));

        projectStockBalanceService.decreaseStock(reqDTO);

        verify(projectStockBalanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectInventoryWarningEvent.class));
    }

    @Test
    void testIncreaseStock_newBalanceInsertZeroFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-100-300", new BigDecimal("3.0000"));
        when(projectStockBalanceMapper.insert(any(ProjectStockBalanceDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "余额新增");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).insert(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectInventoryWarningEvent.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testIncreaseStock_newBalanceInsertMoreThanOneFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-100-300", new BigDecimal("3.0000"));
        when(projectStockBalanceMapper.insert(any(ProjectStockBalanceDO.class))).thenReturn(2);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "余额新增");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).insert(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectInventoryWarningEvent.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testIncreaseStock_existingBalanceUpdateZeroFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-100-300", new BigDecimal("3.0000"));
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "余额更新");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testIncreaseStock_existingBalanceUpdateMoreThanOneFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-100-300", new BigDecimal("3.0000"));
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(2);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "余额更新");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testDecreaseStock_balanceUpdateZeroFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = outboundReq("stock-out-101-301");
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.decreaseStock(reqDTO), "余额更新");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectInventoryWarningEvent.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testDecreaseStock_balanceUpdateMoreThanOneFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = outboundReq("stock-out-101-301");
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(2);

        assertWriteFailure(() -> projectStockBalanceService.decreaseStock(reqDTO), "余额更新");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectInventoryWarningEvent.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testDecreaseStock_ledgerInsertFailureDoesNotPublishEvent() {
        ProjectStockAdjustReqDTO reqDTO = outboundReq("stock-out-101-301");
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.decreaseStock(reqDTO), "流水写入");

        verify(applicationEventPublisher, never()).publishEvent(any(ProjectInventoryWarningEvent.class));
    }

    @Test
    void testIncreaseStock_ledgerInsertZeroFailsAfterBalanceWrite() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-100-300", new BigDecimal("3.0000"));
        when(projectStockBalanceMapper.insert(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "流水写入");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).insert(any(ProjectStockBalanceDO.class));
        inOrder.verify(projectStockLedgerMapper).insert(any(ProjectStockLedgerDO.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testIncreaseStock_ledgerInsertMoreThanOneFailsAfterBalanceWrite() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-100-300", new BigDecimal("3.0000"));
        when(projectStockBalanceMapper.insert(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(2);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "流水写入");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).insert(any(ProjectStockBalanceDO.class));
        inOrder.verify(projectStockLedgerMapper).insert(any(ProjectStockLedgerDO.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testReverseInbound_balanceUpdateZeroFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = reverseInboundReq();
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.decreaseStock(reqDTO), "余额更新");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testReverseInbound_ledgerInsertZeroFailsAfterBalanceWrite() {
        ProjectStockAdjustReqDTO reqDTO = reverseInboundReq();
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.decreaseStock(reqDTO), "流水写入");

        ArgumentCaptor<ProjectStockLedgerDO> ledgerCaptor = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).updateById(any(ProjectStockBalanceDO.class));
        inOrder.verify(projectStockLedgerMapper).insert(ledgerCaptor.capture());
        assertEquals("out", ledgerCaptor.getValue().getDirection());
        assertEquals(true, ledgerCaptor.getValue().getReverseFlag());
        assertEquals(900L, ledgerCaptor.getValue().getReverseSourceId());
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testReverseOutbound_newBalanceInsertZeroFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = reverseOutboundReq();
        when(projectStockBalanceMapper.insert(any(ProjectStockBalanceDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "余额新增");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).insert(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testReverseOutbound_existingBalanceUpdateZeroFailsBeforeLedger() {
        ProjectStockAdjustReqDTO reqDTO = reverseOutboundReq();
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());
        when(projectStockBalanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "余额更新");

        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testReverseOutbound_ledgerInsertZeroFailsAfterBalanceWrite() {
        ProjectStockAdjustReqDTO reqDTO = reverseOutboundReq();
        when(projectStockBalanceMapper.insert(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(projectStockLedgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(0);

        assertWriteFailure(() -> projectStockBalanceService.increaseStock(reqDTO), "流水写入");

        ArgumentCaptor<ProjectStockLedgerDO> ledgerCaptor = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        InOrder inOrder = verifyReadAndLockOrder(reqDTO);
        inOrder.verify(projectStockBalanceMapper).insert(any(ProjectStockBalanceDO.class));
        inOrder.verify(projectStockLedgerMapper).insert(ledgerCaptor.capture());
        assertEquals("in", ledgerCaptor.getValue().getDirection());
        assertEquals(true, ledgerCaptor.getValue().getReverseFlag());
        assertEquals(901L, ledgerCaptor.getValue().getReverseSourceId());
        verifyNoMoreInteractions(projectStockBalanceMapper, projectStockLedgerMapper);
    }

    @Test
    void testReverseStock_missingOriginalLedgerFailsBeforeBalanceWrite() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-reverse-100-300", new BigDecimal("3.0000"));
        reqDTO.setReverseFlag(true);
        reqDTO.setReverseSourceIdempotencyKey("stock-in-100-300");
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(existingBalance());

        ServiceException failure = assertThrows(ServiceException.class,
                () -> projectStockBalanceService.decreaseStock(reqDTO));

        assertTrue(failure.getMessage().contains("库存冲销失败"));
        assertTrue(failure.getMessage().contains("原流水"));
        verify(projectStockBalanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectInventoryWarningEvent.class));
    }

    @Test
    void testDecreaseStock_stockNotEnough() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-out-101-301", new BigDecimal("3.0000"));
        reqDTO.setBizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND);
        when(projectStockBalanceMapper.selectByScopeForUpdate(eq(10L), eq(0L), eq("A01")))
                .thenReturn(ProjectStockBalanceDO.builder()
                        .id(500L)
                        .currentQty(new BigDecimal("2.0000"))
                        .availableQty(new BigDecimal("2.0000"))
                        .build());

        ServiceException failure = assertThrows(ServiceException.class,
                () -> projectStockBalanceService.decreaseStock(reqDTO));

        assertEquals(MATERIAL_STOCK_NOT_ENOUGH.getCode(), failure.getCode());
        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("库存不足"));
        verify(projectStockBalanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(projectStockLedgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any(ProjectInventoryWarningEvent.class));
    }

    private InOrder verifyReadAndLockOrder(ProjectStockAdjustReqDTO reqDTO) {
        InOrder inOrder = inOrder(projectStockLedgerMapper, projectStockBalanceMapper);
        inOrder.verify(projectStockBalanceMapper).selectByScopeForUpdate(eq(10L), eq(0L), eq("A01"));
        inOrder.verify(projectStockLedgerMapper).selectByIdempotencyKey(eq(reqDTO.getIdempotencyKey()));
        if (Boolean.TRUE.equals(reqDTO.getReverseFlag())) {
            inOrder.verify(projectStockLedgerMapper)
                    .selectByIdempotencyKey(eq(reqDTO.getReverseSourceIdempotencyKey()));
        }
        return inOrder;
    }

    private void assertWriteFailure(Runnable action, String operation) {
        ServiceException exception = assertThrows(ServiceException.class, action::run);
        assertNotNull(exception.getMessage());
        assertTrue(exception.getMessage().contains("库存记账失败"));
        assertTrue(exception.getMessage().contains(operation),
                () -> "write failure should identify operation '" + operation + "', but was: " + exception.getMessage());
    }

    private ProjectStockBalanceDO existingBalance() {
        return ProjectStockBalanceDO.builder()
                .id(500L)
                .materialId(10L)
                .projectId(0L)
                .warehouseCode("A01")
                .currentQty(new BigDecimal("10.0000"))
                .availableQty(new BigDecimal("8.0000"))
                .lockedQty(BigDecimal.ZERO)
                .version(2)
                .build();
    }

    private ProjectStockAdjustReqDTO outboundReq(String idempotencyKey) {
        ProjectStockAdjustReqDTO reqDTO = adjustReq(idempotencyKey, new BigDecimal("3.0000"));
        reqDTO.setBizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND);
        reqDTO.setBizNo("CK-001");
        reqDTO.setBizId(101L);
        reqDTO.setBizItemId(301L);
        return reqDTO;
    }

    private ProjectStockAdjustReqDTO reverseInboundReq() {
        ProjectStockAdjustReqDTO reqDTO = adjustReq("stock-in-reverse-100-300", new BigDecimal("3.0000"));
        reqDTO.setReverseFlag(true);
        reqDTO.setReverseSourceIdempotencyKey("stock-in-100-300");
        when(projectStockLedgerMapper.selectByIdempotencyKey(anyString())).thenAnswer(invocation ->
                "stock-in-100-300".equals(invocation.getArgument(0))
                        ? ledger(reqDTO, "in", 900L) : null);
        return reqDTO;
    }

    private ProjectStockAdjustReqDTO reverseOutboundReq() {
        ProjectStockAdjustReqDTO reqDTO = outboundReq("stock-out-reverse-101-301");
        reqDTO.setReverseFlag(true);
        reqDTO.setReverseSourceIdempotencyKey("stock-out-101-301");
        when(projectStockLedgerMapper.selectByIdempotencyKey(anyString())).thenAnswer(invocation ->
                "stock-out-101-301".equals(invocation.getArgument(0))
                        ? ledger(reqDTO, "out", 901L) : null);
        return reqDTO;
    }

    private ProjectStockLedgerDO ledger(ProjectStockAdjustReqDTO request, String direction, Long id) {
        return ProjectStockLedgerDO.builder().id(id).materialId(request.getMaterialId())
                .projectId(request.getProjectId()).warehouseCode(request.getWarehouseCode())
                .warehouseName("成品仓").bizType(request.getBizType()).bizNo(request.getBizNo())
                .bizId(request.getBizId()).bizItemId(request.getBizItemId()).direction(direction)
                .changeQty("out".equals(direction) ? request.getQty().negate() : request.getQty())
                .unitPrice(request.getUnitPrice()).amount(request.getAmount())
                .idempotencyKey(request.getIdempotencyKey()).reverseFlag(false).build();
    }

    private ProjectStockAdjustReqDTO adjustReq(String idempotencyKey, BigDecimal qty) {
        return ProjectStockAdjustReqDTO.builder()
                .materialId(10L)
                .projectId(200L)
                .warehouseCode("A01")
                .warehouseName("成品仓")
                .unit("台")
                .qty(qty)
                .unitPrice(new BigDecimal("2.00"))
                .amount(new BigDecimal("6.00"))
                .bizType(ProjectBizTypeConstants.PRODUCT_INBOUND)
                .bizNo("RK-001")
                .bizId(100L)
                .bizItemId(300L)
                .idempotencyKey(idempotencyKey)
                .build();
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
