package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_WAREHOUSE_INVALID;

class ProjectStockBatchPostingServiceImplTest extends BaseMockitoUnitTest {

    private static final Long PROJECT_ID = 200L;

    @InjectMocks
    private ProjectStockBatchPostingServiceImpl service;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private ProjectStockBalanceMapper balanceMapper;
    @Mock
    private ProjectStockLedgerMapper ledgerMapper;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private ProjectWarehouseService warehouseService;
    // 本类隔离验证批量编排；跨仓总量和事务由 ProjectRealWarehouseStockTest 使用真实 Mapper 验证。
    @Mock
    private ProjectUnifiedStockService unifiedStockService;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(920077L);
        LoginUser user = new LoginUser();
        user.setId(7L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        Map<String, ProjectWarehouseDO> catalog = new LinkedHashMap<>();
        lenient().when(warehouseService.requireAvailableByCode(anyString(), anyString())).thenAnswer(invocation -> {
            String code = invocation.getArgument(0, String.class).trim().toUpperCase(Locale.ROOT);
            if (code.isEmpty() || "DEFAULT".equals(code) || code.startsWith("OUTSOURCING:")) {
                throw new ServiceException(OUTSOURCING_WAREHOUSE_INVALID.getCode(), "库存记账失败：请选择可用真实仓库");
            }
            return catalog.computeIfAbsent(code, key -> ProjectWarehouseDO.builder()
                    .id((long) catalog.size() + 1).code(key).name("Warehouse " + key).status(0).build());
        });
        lenient().when(warehouseService.getWarehouseByCode(anyString())).thenAnswer(invocation -> {
            ProjectWarehouseDO warehouse = warehouseService.requireAvailableByCode(
                    invocation.getArgument(0), "库存记账");
            catalog.put(warehouse.getCode(), warehouse);
            return warehouse;
        });
        lenient().when(warehouseService.requireAvailable(any(), anyString())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            ProjectWarehouseDO warehouse = catalog.values().stream()
                    .filter(item -> item.getId().equals(id)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("测试仓库档案不存在：" + id));
            return warehouseService.requireAvailableByCode(warehouse.getCode(), invocation.getArgument(1));
        });
        lenient().when(warehouseService.requireAvailableInOrder(anyCollection(), anyString())).thenCallRealMethod();
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void testPostBatch_locksUniqueMaterialsThenEnsuresAndLocksUniqueNormalizedScopesInOrder() {
        ProjectStockBatchPostReqDTO req = request("sort", "POST",
                mutation(20L, PROJECT_ID, "B01", "out", "1", "twenty-b", null),
                mutation(10L, PROJECT_ID, "B02", "in", "1", "ten-b", null),
                mutation(10L, null, "Z01", "in", "1", "null-project", null),
                mutation(10L, PROJECT_ID, "A01", "in", "1", "dup-a", null),
                mutation(20L, PROJECT_ID, "A01", "in", "1", "twenty-a", null),
                mutation(10L, PROJECT_ID, "A01", "in", "2", "dup-b", null));
        stubMaterials(10L, 20L);
        stubEnsureScopeExists();
        stubBalance(501L, 10L, 0L, "Z01", "5", "5");
        stubBalance(502L, 10L, PROJECT_ID, "A01", "5", "5");
        stubBalance(503L, 10L, PROJECT_ID, "B02", "5", "5");
        stubBalance(504L, 20L, PROJECT_ID, "A01", "5", "5");
        stubBalance(505L, 20L, PROJECT_ID, "B01", "5", "5");
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        assignLedgerIds(1001L);

        service.postBatch(req);

        InOrder order = inOrder(materialMapper, balanceMapper);
        order.verify(materialMapper).selectByIdForUpdate(10L);
        order.verify(materialMapper).selectByIdForUpdate(20L);
        ArgumentCaptor<ProjectStockBalanceDO> ensured = ArgumentCaptor.forClass(ProjectStockBalanceDO.class);
        order.verify(balanceMapper, times(5)).ensureScopeExists(ensured.capture());
        order.verify(balanceMapper).selectByScopeForUpdate(10L, 0L, "A01");
        order.verify(balanceMapper).selectByScopeForUpdate(10L, 0L, "B02");
        order.verify(balanceMapper).selectByScopeForUpdate(10L, 0L, "Z01");
        order.verify(balanceMapper).selectByScopeForUpdate(20L, 0L, "A01");
        order.verify(balanceMapper).selectByScopeForUpdate(20L, 0L, "B01");
        assertEquals(Arrays.asList("10/0/A01", "10/0/B02", "10/0/Z01", "20/0/A01", "20/0/B01"),
                ensured.getAllValues().stream().map(this::scopeKey).collect(Collectors.toList()));
        verify(balanceMapper, times(5)).ensureScopeExists(any(ProjectStockBalanceDO.class));
        verify(materialMapper).selectByIdForUpdate(10L);
        verify(materialMapper).selectByIdForUpdate(20L);
        verify(balanceMapper, never()).insert(any(ProjectStockBalanceDO.class));
    }

    @Test
    void testPostBatch_usesCatalogCanonicalWarehouseCodeForOneScope() {
        ProjectStockMutationDTO upper = mutation(10L, PROJECT_ID, "A01", "in", "1", "case-upper", null);
        ProjectStockMutationDTO lower = mutation(10L, PROJECT_ID, "a01", "in", "2", "case-lower", null);
        lower.setWarehouseName(upper.getWarehouseName());
        ProjectStockBatchPostReqDTO req = request("case-insensitive-warehouse", "POST", upper, lower);
        stubMaterials(10L);
        stubEnsureScopeExists();
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01"))
                .thenReturn(balance(501L, 10L, PROJECT_ID, "A01", "5", "5"));
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        assignLedgerIds(1051L);

        service.postBatch(req);

        assertEquals("A01", upper.getWarehouseCode());
        assertEquals("A01", lower.getWarehouseCode());
        verify(balanceMapper).ensureScopeExists(any(ProjectStockBalanceDO.class));
        verify(balanceMapper).selectByScopeForUpdate(10L, 0L, "A01");
        verify(balanceMapper, times(2)).updateById(any(ProjectStockBalanceDO.class));
        verify(ledgerMapper, times(2)).insert(any(ProjectStockLedgerDO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OUTSOURCING:600", "OuTsOuRcInG:600", "outsourcing:9223372036854775807"})
    void testPostBatch_rejectsVirtualWarehouseWithoutTouchingRealInventory(String warehouseCode) {
        ProjectStockBatchPostReqDTO req = request("virtual-warehouse-case", "POST",
                mutation(10L, PROJECT_ID, warehouseCode, "in", "1", "virtual-warehouse-case", null));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        verifyNoInteractions(materialMapper, balanceMapper, ledgerMapper);
    }

    @ParameterizedTest(name = "malformed virtual warehouse: {0}")
    @ValueSource(strings = {"outsourcing:", "outsourcing:0", "outsourcing:01", "outsourcing:-1",
            "outsourcing:vendor", "outsourcing:1.5", "outsourcing:1:2", "outsourcing:9223372036854775808"})
    void testPostBatch_rejectsMalformedVirtualWarehouseNamespace(String warehouseCode) {
        ProjectStockBatchPostReqDTO req = request("invalid-virtual-warehouse", "POST",
                mutation(10L, PROJECT_ID, warehouseCode, "in", "1", "invalid-virtual-warehouse", null));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertEquals(OUTSOURCING_WAREHOUSE_INVALID.getCode(), failure.getCode());
        verifyNoInteractions(materialMapper, balanceMapper, ledgerMapper);
    }

    @Test
    void testPostBatch_rejectsDefaultWithoutCreatingFallbackWarehouse() {
        ProjectStockBatchPostReqDTO req = request("default-rejected", "POST",
                mutation(10L, PROJECT_ID, "default", "in", "1", "default-rejected", null));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        verifyNoInteractions(materialMapper, balanceMapper, ledgerMapper);
    }

    @Test
    void testPostBatch_normalizesDirectionUsingLocaleRootUnderTurkishLocale() {
        Locale originalLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            ProjectStockMutationDTO mutation = mutation(10L, PROJECT_ID, "A01", "IN", "1",
                    "turkish-direction", null);
            ProjectStockBatchPostReqDTO req = request("turkish-direction", "POST", mutation);
            stubMaterials(10L);
            stubEnsureScopeExists();
            stubBalance(501L, 10L, PROJECT_ID, "A01", "5", "5");
            when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
            assignLedgerIds(1061L);

            service.postBatch(req);

            assertEquals("in", mutation.getDirection());
        } finally {
            Locale.setDefault(originalLocale);
        }
    }

    @ParameterizedTest(name = "invalid stock batch parameter: {0}")
    @ValueSource(strings = {"invalid-direction", "blank-warehouse-code",
            "blank-unit", "blank-idempotency-key", "null-material-id", "blank-request-id",
            "blank-action", "blank-biz-type", "null-biz-id", "empty-mutations"})
    void testPostBatch_rejectsInvalidRequiredFieldsWithPreciseCode(String scenario) {
        ProjectStockMutationDTO mutation = mutation(10L, PROJECT_ID, "A01", "in", "1",
                "invalid-required", null);
        ProjectStockBatchPostReqDTO req = request("invalid-required", "POST", mutation);
        int expectedCode = OUTSOURCING_ORDER_ITEM_INVALID.getCode();
        if ("invalid-direction".equals(scenario)) {
            mutation.setDirection("sideways");
        } else if ("blank-warehouse-code".equals(scenario)) {
            mutation.setWarehouseCode(" ");
            expectedCode = OUTSOURCING_WAREHOUSE_INVALID.getCode();
        } else if ("blank-unit".equals(scenario)) {
            mutation.setUnit(" ");
        } else if ("blank-idempotency-key".equals(scenario)) {
            mutation.setIdempotencyKey(" ");
        } else if ("null-material-id".equals(scenario)) {
            mutation.setMaterialId(null);
        } else if ("blank-request-id".equals(scenario)) {
            req.setRequestId(" ");
        } else if ("blank-action".equals(scenario)) {
            req.setAction(" ");
        } else if ("blank-biz-type".equals(scenario)) {
            req.setBizType(" ");
        } else if ("null-biz-id".equals(scenario)) {
            req.setBizId(null);
        } else if ("empty-mutations".equals(scenario)) {
            req.setMutations(Collections.emptyList());
        }

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertEquals(expectedCode, failure.getCode());
        verifyNoInteractions(materialMapper, balanceMapper, ledgerMapper);
    }

    @Test
    void testPostBatch_catalogNameOverridesRequestAndBalanceAndReplayKeepsLedgerSnapshot() {
        ProjectStockMutationDTO mutation = mutation(10L, PROJECT_ID, "A01", "out", "1",
                "locked-name", null);
        mutation.setExistingScopeRequired(true);
        mutation.setWarehouseName(" ");
        when(warehouseService.requireAvailableByCode(eq("A01"), anyString()))
                .thenReturn(ProjectWarehouseDO.builder().id(1L).code("A01").name("Current Warehouse").status(0).build());
        ProjectStockBatchPostReqDTO req = request("locked-name", "POST", mutation);
        stubMaterials(10L);
        stubEnsureScopeExists();
        ProjectStockBalanceDO locked = balance(501L, 10L, PROJECT_ID, "A01", "5", "5");
        locked.setWarehouseName("Old balance name");
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01")).thenReturn(locked);
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        assignLedgerIds(1001L);

        ProjectStockBatchPostResultDTO result = service.postBatch(req);

        ArgumentCaptor<ProjectStockLedgerDO> ledger = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        verify(ledgerMapper).insert(ledger.capture());
        assertEquals("Current Warehouse", ledger.getValue().getWarehouseName());
        assertEquals("Current Warehouse", result.getWarehouseNameByIdempotencyKey().get("locked-name"));
        verify(balanceMapper).ensureScopeExists(any(ProjectStockBalanceDO.class));

        ProjectStockMutationDTO replayMutation = mutation(10L, PROJECT_ID, "A01", "out", "1",
                "locked-name", null);
        replayMutation.setExistingScopeRequired(true);
        replayMutation.setWarehouseName("stale replay name");
        ProjectStockBatchPostReqDTO replayRequest = request("locked-name", "POST", replayMutation);
        when(warehouseService.requireAvailableByCode(eq("A01"), anyString()))
                .thenReturn(ProjectWarehouseDO.builder().id(1L).code("A01").name("Renamed Warehouse").status(0).build());
        ProjectStockLedgerDO existing = existingLedger(1001L, replayRequest, replayMutation);
        existing.setWarehouseName("Current Warehouse");
        when(ledgerMapper.selectByIdempotencyKeyForUpdate("locked-name")).thenReturn(existing);

        ProjectStockBatchPostResultDTO replay = service.postBatch(replayRequest);

        assertEquals("Current Warehouse", replay.getWarehouseNameByIdempotencyKey().get("locked-name"));
        verify(ledgerMapper, times(1)).insert(any(ProjectStockLedgerDO.class));
        verify(balanceMapper, times(1)).updateById(any(ProjectStockBalanceDO.class));
    }

    @Test
    void testPostBatch_existingScopeReplayUsesPersistedLedgerWhenMaterialAndBalanceAreNoLongerVisible() {
        ProjectStockMutationDTO mutation = mutation(10L, PROJECT_ID, "A01", "out", "1",
                "missing-scope-replay", null);
        mutation.setExistingScopeRequired(true);
        mutation.setWarehouseName("stale request name");
        ProjectStockBatchPostReqDTO req = request("missing-scope-replay", "POST", mutation);
        ProjectStockLedgerDO existing = existingLedger(1002L, req, mutation);
        existing.setWarehouseName("Persisted Warehouse");
        doReturn(existing).when(ledgerMapper).selectByIdempotencyKey("missing-scope-replay");

        ProjectStockBatchPostResultDTO result = service.postBatch(req);

        assertEquals(Arrays.asList(1002L), result.getLedgerIds());
        assertEquals("Persisted Warehouse",
                result.getWarehouseNameByIdempotencyKey().get("missing-scope-replay"));
        verifyNoInteractions(materialMapper, balanceMapper);
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_virtualTargetRejectsWholeBatchBeforeRealSourceWrites() {
        ProjectStockMutationDTO target = mutation(10L, PROJECT_ID, "outsourcing:600", "in", "2",
                "required-target", null);
        ProjectStockMutationDTO source = mutation(10L, PROJECT_ID, "WH-A", "out", "2",
                "required-source", null);
        source.setExistingScopeRequired(true);
        ProjectStockBatchPostReqDTO req = request("required-existing", "POST", source, target);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        verifyNoInteractions(materialMapper, balanceMapper, ledgerMapper);
    }

    @Test
    void testPostBatch_usesExplicitAmountAndUpdatesCurrentAndAvailableWithCompleteLedgerBaseline() {
        ProjectStockBatchPostReqDTO req = request("amount", "POST",
                mutation(10L, PROJECT_ID, "A01", "in", "3", "amount-in", null, "7.35"));
        stubMaterials(10L);
        stubEnsureScopeExists();
        ProjectStockBalanceDO incoming = balance(501L, 10L, PROJECT_ID, "A01", "5", "5");
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01")).thenReturn(incoming);
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        assignLedgerIds(1101L);

        service.postBatch(req);

        assertDecimal("8", incoming.getCurrentQty());
        assertDecimal("8", incoming.getAvailableQty());
        ArgumentCaptor<ProjectStockLedgerDO> captor = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        verify(ledgerMapper).insert(captor.capture());
        assertDecimal("3", captor.getValue().getChangeQty());
        assertDecimal("5", captor.getValue().getBeforeQty());
        assertDecimal("8", captor.getValue().getAfterQty());
        assertDecimal("2.00", captor.getValue().getUnitPrice());
        assertDecimal("7.35", captor.getValue().getAmount());
    }

    @Test
    void testPostBatch_availableStockInsufficientRejectsWholeBatchWithoutBalanceOrLedgerUpdates() {
        ProjectStockBatchPostReqDTO req = request("available-short", "POST",
                mutation(10L, PROJECT_ID, "A01", "out", "2", "available-short", null));
        stubMaterials(10L);
        stubEnsureScopeExists();
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01"))
                .thenReturn(balance(501L, 10L, PROJECT_ID, "A01", "10", "1"));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("库存不足"));
        verify(balanceMapper, never()).insert(any(ProjectStockBalanceDO.class));
        verify(balanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_aggregateOutgoingQuantityIsValidatedBeforeAnyWrite() {
        ProjectStockBatchPostReqDTO req = request("aggregate-short", "POST",
                mutation(10L, PROJECT_ID, "A01", "out", "3", "aggregate-a", null),
                mutation(10L, PROJECT_ID, "A01", "out", "3", "aggregate-b", null));
        stubMaterials(10L);
        stubEnsureScopeExists();
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01"))
                .thenReturn(balance(501L, 10L, PROJECT_ID, "A01", "5", "5"));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("库存不足"));
        verify(balanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_sameKeyAndCompletePayloadReturnsOriginalScopeOrderedIdsWithoutWrites() {
        ProjectStockMutationDTO materialTwenty = mutation(20L, null, "B01", "out", "2", "retry-out", null);
        ProjectStockMutationDTO materialTen = mutation(10L, PROJECT_ID, "A01", "in", "3", "retry-in", null);
        ProjectStockBatchPostReqDTO req = request("retry", "POST", materialTwenty, materialTen);
        when(ledgerMapper.selectByIdempotencyKey("retry-in"))
                .thenReturn(existingLedger(1201L, req, materialTen));
        when(ledgerMapper.selectByIdempotencyKey("retry-out"))
                .thenReturn(existingLedger(1202L, req, materialTwenty));

        ProjectStockBatchPostResultDTO result = service.postBatch(req);

        assertEquals(Arrays.asList(1201L, 1202L), result.getLedgerIds());
        verifyNoInteractions(materialMapper, balanceMapper);
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_shuffledInputMapsEachIdempotencyKeyAndReplayReturnsSameMapping() {
        ProjectStockMutationDTO materialTwenty = mutation(20L, PROJECT_ID, "B01", "in", "2",
                "map-twenty", null);
        ProjectStockMutationDTO materialTen = mutation(10L, PROJECT_ID, "A01", "in", "3",
                "map-ten", null);
        ProjectStockBatchPostReqDTO req = request("ledger-map", "POST", materialTwenty, materialTen);
        stubMaterials(10L, 20L);
        stubEnsureScopeExists();
        stubBalance(521L, 10L, PROJECT_ID, "A01", "5", "5");
        stubBalance(522L, 20L, PROJECT_ID, "B01", "6", "6");
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        assignLedgerIds(1221L);

        ProjectStockBatchPostResultDTO first = service.postBatch(req);
        Map<String, Long> expected = new LinkedHashMap<>();
        expected.put("map-ten", 1221L);
        expected.put("map-twenty", 1222L);
        assertEquals(expected, ledgerIdMap(first));

        when(ledgerMapper.selectByIdempotencyKey("map-ten"))
                .thenReturn(existingLedger(1221L, req, materialTen));
        when(ledgerMapper.selectByIdempotencyKey("map-twenty"))
                .thenReturn(existingLedger(1222L, req, materialTwenty));

        ProjectStockBatchPostResultDTO replay = service.postBatch(req);

        assertEquals(expected, ledgerIdMap(replay));
        assertEquals(ledgerIdMap(first), ledgerIdMap(replay));
        verify(ledgerMapper, times(2)).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_sameKeyReplayDoesNotDependOnCurrentMaterialUnit() {
        ProjectStockMutationDTO mutation = mutation(10L, PROJECT_ID, "A01", "in", "3",
                "retry-unit", null);
        ProjectStockBatchPostReqDTO req = request("retry-unit", "POST", mutation);
        ProjectStockLedgerDO existing = existingLedger(1203L, req, mutation);
        mutation.setUnit("kg");
        when(ledgerMapper.selectByIdempotencyKey("retry-unit")).thenReturn(existing);

        ProjectStockBatchPostResultDTO result = service.postBatch(req);

        assertEquals(Arrays.asList(1203L), result.getLedgerIds());
        verifyNoInteractions(materialMapper, balanceMapper);
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_partialIdempotencySetIsExplicitConflictWithoutLocksOrWrites() {
        ProjectStockMutationDTO first = mutation(10L, PROJECT_ID, "A01", "out", "2",
                "partial-existing", null);
        ProjectStockMutationDTO second = mutation(20L, PROJECT_ID, "B01", "in", "2",
                "partial-missing", null);
        ProjectStockBatchPostReqDTO req = request("partial", "POST", second, first);
        when(ledgerMapper.selectByIdempotencyKey("partial-existing"))
                .thenReturn(existingLedger(1204L, req, first));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存幂等校验失败"));
        verifyNoInteractions(materialMapper, balanceMapper);
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_lockedRetryUsesCurrentReadsOnlyAfterEveryBalanceLock() {
        ProjectStockMutationDTO firstMutation = mutation(10L, PROJECT_ID, "A01", "out", "2",
                "locked-retry-out", null);
        ProjectStockMutationDTO secondMutation = mutation(20L, PROJECT_ID, "B01", "in", "3",
                "locked-retry-in", null);
        ProjectStockBatchPostReqDTO req = request("locked-retry", "POST", secondMutation, firstMutation);
        stubMaterials(10L, 20L);
        stubEnsureScopeExists();
        stubBalance(501L, 10L, PROJECT_ID, "A01", "8", "8");
        stubBalance(502L, 20L, PROJECT_ID, "B01", "6", "6");
        when(ledgerMapper.selectByIdempotencyKeyForUpdate("locked-retry-out"))
                .thenReturn(existingLedger(1211L, req, firstMutation));
        when(ledgerMapper.selectByIdempotencyKeyForUpdate("locked-retry-in"))
                .thenReturn(existingLedger(1212L, req, secondMutation));

        ProjectStockBatchPostResultDTO result = service.postBatch(req);

        assertEquals(Arrays.asList(1211L, 1212L), result.getLedgerIds());
        InOrder order = inOrder(materialMapper, balanceMapper, ledgerMapper);
        order.verify(materialMapper).selectByIdForUpdate(10L);
        order.verify(materialMapper).selectByIdForUpdate(20L);
        order.verify(balanceMapper, times(2)).ensureScopeExists(any(ProjectStockBalanceDO.class));
        order.verify(balanceMapper).selectByScopeForUpdate(10L, 0L, "A01");
        order.verify(balanceMapper).selectByScopeForUpdate(20L, 0L, "B01");
        order.verify(ledgerMapper).selectByIdempotencyKeyForUpdate("locked-retry-out");
        order.verify(ledgerMapper).selectByIdempotencyKeyForUpdate("locked-retry-in");
        verify(balanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_transientLockFailureRetriesInFreshTransaction() {
        ProjectStockBatchPostReqDTO req = request("deadlock-retry", "POST",
                mutation(10L, PROJECT_ID, "A01", "in", "1", "deadlock-retry", null));
        stubMaterials(10L);
        stubEnsureScopeExists();
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01"))
                .thenReturn(balance(501L, 10L, PROJECT_ID, "A01", "5", "5"),
                        balance(501L, 10L, PROJECT_ID, "A01", "5", "5"));
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(ledgerMapper.insert(any(ProjectStockLedgerDO.class)))
                .thenThrow(new CannotAcquireLockException("simulated deadlock"))
                .thenAnswer(invocation -> {
                    invocation.getArgument(0, ProjectStockLedgerDO.class).setId(1213L);
                    return 1;
                });

        ProjectStockBatchPostResultDTO result = service.postBatch(req);

        assertEquals(Arrays.asList(1213L), result.getLedgerIds());
        verify(transactionManager, times(2)).getTransaction(any());
        verify(transactionManager).rollback(any());
        verify(transactionManager).commit(any());
        verify(ledgerMapper, times(2)).insert(any(ProjectStockLedgerDO.class));
    }

    @ParameterizedTest(name = "conflicting persisted field: {0}")
    @ValueSource(strings = {"requestId", "action", "bizType", "bizId", "materialId", "projectId",
            "warehouse", "direction", "quantity", "unitPrice", "amount",
            "reverseSourceLedgerId"})
    void testPostBatch_sameKeyWithAnyDifferentPayloadFieldRaisesExplicitConflict(String field) {
        ProjectStockMutationDTO mutation = mutation(10L, null, "A01", "out", "4", "same-key", null, "7.35");
        ProjectStockBatchPostReqDTO req = request("conflict", "POST", mutation);
        ProjectStockLedgerDO existing = existingLedger(1301L, req, mutation);
        makePayloadDifferent(existing, field);
        when(ledgerMapper.selectByIdempotencyKey("same-key")).thenReturn(existing);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存幂等校验失败"));
        verifyNoInteractions(materialMapper, balanceMapper);
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_validReverseWritesEverySourceLinkAndRestoresBothBalanceDimensions() {
        ProjectStockBatchPostReqDTO req = request("reverse", "REVERSE",
                mutation(20L, PROJECT_ID, "B01", "in", "2", "reverse-out", 1402L),
                mutation(10L, PROJECT_ID, "A01", "out", "3", "reverse-in", 1401L));
        stubMaterials(10L, 20L);
        stubEnsureScopeExists();
        ProjectStockLedgerDO sourceOne = originalLedger(1401L, 10L, PROJECT_ID, "A01", "in", "3");
        sourceOne.setWarehouseName("原入库时仓库名称");
        ProjectStockLedgerDO sourceTwo = originalLedger(1402L, 20L, PROJECT_ID, "B01", "out", "-2");
        when(ledgerMapper.selectById(1401L)).thenReturn(sourceOne);
        when(ledgerMapper.selectById(1402L)).thenReturn(sourceTwo);
        when(ledgerMapper.selectByIdForUpdate(1401L)).thenReturn(sourceOne);
        when(ledgerMapper.selectByIdForUpdate(1402L)).thenReturn(sourceTwo);
        ProjectStockBalanceDO first = balance(501L, 10L, PROJECT_ID, "A01", "8", "8");
        ProjectStockBalanceDO second = balance(502L, 20L, PROJECT_ID, "B01", "6", "6");
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01")).thenReturn(first);
        when(balanceMapper.selectByScopeForUpdate(20L, 0L, "B01")).thenReturn(second);
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        assignLedgerIds(1411L);

        service.postBatch(req);

        assertDecimal("5", first.getCurrentQty());
        assertDecimal("5", first.getAvailableQty());
        assertDecimal("8", second.getCurrentQty());
        assertDecimal("8", second.getAvailableQty());
        ArgumentCaptor<ProjectStockLedgerDO> captor = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        verify(ledgerMapper, times(2)).insert(captor.capture());
        assertEquals(Arrays.asList(1401L, 1402L), captor.getAllValues().stream()
                .map(ProjectStockLedgerDO::getReverseSourceId).collect(Collectors.toList()));
        assertTrue(captor.getAllValues().stream().allMatch(it -> Boolean.TRUE.equals(it.getReverseFlag())));
        assertDecimal("6", captor.getAllValues().get(0).getAmount());
        assertDecimal("4", captor.getAllValues().get(1).getAmount());
        assertDecimal("2.00", captor.getAllValues().get(0).getUnitPrice());
        assertDecimal("2.00", captor.getAllValues().get(1).getUnitPrice());
        InOrder lockOrder = inOrder(balanceMapper, ledgerMapper);
        lockOrder.verify(balanceMapper).selectByScopeForUpdate(10L, 0L, "A01");
        lockOrder.verify(balanceMapper).selectByScopeForUpdate(20L, 0L, "B01");
        lockOrder.verify(ledgerMapper).selectByIdForUpdate(1401L);
        lockOrder.verify(ledgerMapper).selectByIdForUpdate(1402L);
        lockOrder.verify(ledgerMapper).selectByReverseSourceIdForUpdate(1401L);
        lockOrder.verify(ledgerMapper).selectByReverseSourceIdForUpdate(1402L);
    }

    @Test
    void testPostBatch_reverseIgnoresChangedMaterialAndBalanceUnits() {
        Long sourceId = 1451L;
        ProjectStockBatchPostReqDTO req = request("reverse-frozen-unit", "REVERSE",
                mutation(10L, PROJECT_ID, "A01", "out", "3", "reverse-frozen-unit", sourceId));
        when(materialMapper.selectByIdForUpdate(10L)).thenReturn(ProjectMaterialDO.builder()
                .id(10L).materialCode("M-10").materialName("Material 10").unit("box").build());
        stubEnsureScopeExists();
        ProjectStockLedgerDO source = originalLedger(sourceId, 10L, PROJECT_ID, "A01", "in", "3");
        when(ledgerMapper.selectById(sourceId)).thenReturn(source);
        when(ledgerMapper.selectByIdForUpdate(sourceId)).thenReturn(source);
        ProjectStockBalanceDO changedBalance = balance(501L, 10L, PROJECT_ID, "A01", "8", "8");
        changedBalance.setUnit("box");
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01"))
                .thenReturn(changedBalance);
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        assignLedgerIds(1452L);

        service.postBatch(req);

        verify(ledgerMapper).insert(any(ProjectStockLedgerDO.class));
    }

    @ParameterizedTest(name = "invalid reverse: {0}")
    @ValueSource(strings = {"missing-source-id", "source-not-found", "source-already-reversed",
            "scope-material-mismatch", "scope-project-mismatch", "scope-warehouse-mismatch",
            "direction-not-inverted", "quantity-not-exact", "unit-price-mismatch", "amount-mismatch",
            "duplicate-source"})
    void testPostBatch_invalidReverseFailsExplicitlyWithoutWrites(String scenario) {
        Long sourceId = 1501L;
        ProjectStockMutationDTO valid = mutation(10L, PROJECT_ID, "A01", "out", "3", "reverse-key", sourceId);
        ProjectStockBatchPostReqDTO req;
        ProjectStockLedgerDO source = originalLedger(sourceId, 10L, PROJECT_ID, "A01", "in", "3");
        if ("missing-source-id".equals(scenario)) {
            req = request("invalid-reverse", "REVERSE",
                    mutation(10L, PROJECT_ID, "A01", "out", "3", "reverse-key", null));
        } else if ("duplicate-source".equals(scenario)) {
            req = request("invalid-reverse", "REVERSE", valid,
                    mutation(10L, PROJECT_ID, "A01", "out", "3", "reverse-key-2", sourceId));
        } else {
            req = request("invalid-reverse", "REVERSE", valid);
            if (!"source-not-found".equals(scenario)) {
                when(ledgerMapper.selectById(sourceId)).thenReturn(source);
            }
            if ("source-already-reversed".equals(scenario)) {
                ProjectStockLedgerDO priorReverse = originalLedger(1502L, 10L, PROJECT_ID,
                        "A01", "out", "-3");
                priorReverse.setReverseFlag(true);
                priorReverse.setReverseSourceId(sourceId);
                when(ledgerMapper.selectOne(
                        ArgumentMatchers.<SFunction<ProjectStockLedgerDO, ?>>any(), eq(sourceId)))
                        .thenReturn(priorReverse);
            } else if ("scope-material-mismatch".equals(scenario)) {
                source.setMaterialId(11L);
            } else if ("scope-project-mismatch".equals(scenario)) {
                source.setProjectId(PROJECT_ID + 1);
            } else if ("scope-warehouse-mismatch".equals(scenario)) {
                source.setWarehouseCode("OTHER");
            } else if ("direction-not-inverted".equals(scenario)) {
                source.setDirection("out");
                source.setChangeQty(new BigDecimal("-3"));
            } else if ("quantity-not-exact".equals(scenario)) {
                source.setChangeQty(new BigDecimal("4"));
            } else if ("unit-price-mismatch".equals(scenario)) {
                source.setUnitPrice(new BigDecimal("3.00"));
            } else if ("amount-mismatch".equals(scenario)) {
                source.setAmount(new BigDecimal("7.00"));
            }
        }

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存冲销失败"));
        verifyNoInteractions(materialMapper, balanceMapper);
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 2})
    void testPostBatch_scopeEnsureRejectsUnexpectedAffectedRowsBeforeLock(int rows) {
        ProjectStockBatchPostReqDTO req = request("ensure-count", "POST",
                mutation(10L, PROJECT_ID, "A01", "in", "1", "ensure-count", null));
        stubMaterials(10L);
        when(balanceMapper.ensureScopeExists(any(ProjectStockBalanceDO.class))).thenReturn(rows);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertEquals(OUTSOURCING_PERSISTENCE_FAILED.getCode(), failure.getCode());
        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("余额确保写入"));
        verify(balanceMapper).ensureScopeExists(any(ProjectStockBalanceDO.class));
        verify(balanceMapper, never()).selectByScopeForUpdate(any(), any(), any());
        verify(balanceMapper, never()).insert(any(ProjectStockBalanceDO.class));
        verify(balanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @Test
    void testPostBatch_scopeEnsureZeroRequiresExistingLockedBalance() {
        ProjectStockBatchPostReqDTO req = request("ensure-zero-missing", "POST",
                mutation(10L, PROJECT_ID, "A01", "in", "1", "ensure-zero-missing", null));
        stubMaterials(10L);
        when(balanceMapper.ensureScopeExists(any(ProjectStockBalanceDO.class))).thenReturn(0);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("未找到仓库余额"));
        verify(balanceMapper).selectByScopeForUpdate(10L, 0L, "A01");
        verify(balanceMapper, never()).updateById(any(ProjectStockBalanceDO.class));
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void testPostBatch_scopeEnsureExistingBalancePostsForZeroOrOneAffectedRows(int rows) {
        ProjectStockBatchPostReqDTO req = request("ensure-existing", "POST",
                mutation(10L, PROJECT_ID, "A01", "in", "2", "ensure-existing", null));
        stubMaterials(10L);
        when(balanceMapper.ensureScopeExists(any(ProjectStockBalanceDO.class))).thenReturn(rows);
        ProjectStockBalanceDO existing = balance(501L, 10L, "A01", "5");
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01")).thenReturn(existing);
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        assignLedgerIds(1601L);

        ProjectStockBatchPostResultDTO result = service.postBatch(req);

        assertDecimal("7", existing.getCurrentQty());
        assertDecimal("7", existing.getAvailableQty());
        assertEquals(Collections.singletonList(1601L), result.getLedgerIds());
        ArgumentCaptor<ProjectStockLedgerDO> ledger = ArgumentCaptor.forClass(ProjectStockLedgerDO.class);
        verify(ledgerMapper).insert(ledger.capture());
        assertEquals("A01", ledger.getValue().getWarehouseCode());
        assertEquals(PROJECT_ID, ledger.getValue().getProjectId());
        assertDecimal("2", ledger.getValue().getChangeQty());
        assertDecimal("5", ledger.getValue().getBeforeQty());
        assertDecimal("7", ledger.getValue().getAfterQty());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testPostBatch_balanceUpdateAffectedRowsMustEqualOne(int rows) {
        ProjectStockBatchPostReqDTO req = request("update-count", "POST",
                mutation(10L, "A01", "in", "1", "update-count", null));
        stubMaterials(10L);
        stubEnsureScopeExists();
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01"))
                .thenReturn(balance(501L, 10L, "A01", "5"));
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(rows);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertEquals(OUTSOURCING_PERSISTENCE_FAILED.getCode(), failure.getCode());
        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("余额更新"));
        verify(ledgerMapper, never()).insert(any(ProjectStockLedgerDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testPostBatch_ledgerInsertAffectedRowsMustEqualOne(int rows) {
        ProjectStockBatchPostReqDTO req = request("ledger-count", "POST",
                mutation(10L, "A01", "in", "1", "ledger-count", null));
        stubMaterials(10L);
        stubEnsureScopeExists();
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01"))
                .thenReturn(balance(501L, 10L, "A01", "5"));
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(ledgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(rows);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertEquals(OUTSOURCING_PERSISTENCE_FAILED.getCode(), failure.getCode());
        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("流水写入"));
    }

    @Test
    void testPostBatch_ledgerInsertWithoutGeneratedIdFailsExplicitly() {
        ProjectStockBatchPostReqDTO req = request("ledger-null-id", "POST",
                mutation(10L, "A01", "in", "1", "ledger-null-id", null));
        stubMaterials(10L);
        stubEnsureScopeExists();
        when(balanceMapper.selectByScopeForUpdate(10L, 0L, "A01"))
                .thenReturn(balance(531L, 10L, "A01", "5"));
        when(balanceMapper.updateById(any(ProjectStockBalanceDO.class))).thenReturn(1);
        when(ledgerMapper.insert(any(ProjectStockLedgerDO.class))).thenReturn(1);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().contains("库存记账失败"));
        assertTrue(failure.getMessage().contains("流水"));
    }

    private ProjectStockBatchPostReqDTO request(String requestId, String action,
                                                 ProjectStockMutationDTO... mutations) {
        return ProjectStockBatchPostReqDTO.builder().requestId(requestId).action(action)
                .bizType("STOCK_BATCH_TEST").bizId(9001L).mutations(Arrays.asList(mutations)).build();
    }

    private ProjectStockMutationDTO mutation(Long materialId, String warehouse, String direction,
                                             String quantity, String key, Long reverseSourceId) {
        return mutation(materialId, PROJECT_ID, warehouse, direction, quantity, key, reverseSourceId);
    }

    private ProjectStockMutationDTO mutation(Long materialId, Long projectId, String warehouse, String direction,
                                             String quantity, String key, Long reverseSourceId) {
        BigDecimal amount = new BigDecimal(quantity).multiply(new BigDecimal("2.00"));
        return mutation(materialId, projectId, warehouse, direction, quantity, key, reverseSourceId,
                amount.toPlainString());
    }

    private ProjectStockMutationDTO mutation(Long materialId, Long projectId, String warehouse, String direction,
                                             String quantity, String key, Long reverseSourceId, String amount) {
        return ProjectStockMutationDTO.builder().materialId(materialId).projectId(projectId)
                .warehouseCode(warehouse).warehouseName("Warehouse " + warehouse).direction(direction)
                .quantity(new BigDecimal(quantity)).unit("piece").unitPrice(new BigDecimal("2.00"))
                .amount(new BigDecimal(amount)).idempotencyKey(key).reverseSourceLedgerId(reverseSourceId).build();
    }

    private void stubMaterials(Long... ids) {
        for (Long id : ids) {
            when(materialMapper.selectByIdForUpdate(id)).thenReturn(ProjectMaterialDO.builder()
                    .id(id).materialCode("M-" + id).materialName("Material " + id).unit("piece").build());
        }
    }

    private void stubEnsureScopeExists() {
        when(balanceMapper.ensureScopeExists(any(ProjectStockBalanceDO.class))).thenReturn(1);
    }

    private void stubBalance(Long id, Long materialId, Long projectId, String warehouse,
                             String currentQty, String availableQty) {
        when(balanceMapper.selectByScopeForUpdate(materialId, 0L, warehouse))
                .thenReturn(balance(id, materialId, projectId, warehouse, currentQty, availableQty));
    }

    private ProjectStockBalanceDO balance(Long id, Long materialId, String warehouse, String quantity) {
        return balance(id, materialId, PROJECT_ID, warehouse, quantity, quantity);
    }

    private ProjectStockBalanceDO balance(Long id, Long materialId, Long projectId, String warehouse,
                                          String currentQty, String availableQty) {
        return ProjectStockBalanceDO.builder().id(id).materialId(materialId).projectId(0L)
                .warehouseCode(warehouse).warehouseName("Warehouse " + warehouse)
                .currentQty(new BigDecimal(currentQty)).availableQty(new BigDecimal(availableQty))
                .lockedQty(BigDecimal.ZERO).unit("piece").version(1).build();
    }

    private ProjectStockLedgerDO existingLedger(Long id, ProjectStockBatchPostReqDTO req,
                                                 ProjectStockMutationDTO mutation) {
        BigDecimal change = "out".equals(mutation.getDirection())
                ? mutation.getQuantity().negate() : mutation.getQuantity();
        return ProjectStockLedgerDO.builder().id(id).materialId(mutation.getMaterialId())
                .projectId(mutation.getProjectId() == null ? 0L : mutation.getProjectId())
                .bizType(req.getBizType()).bizNo(req.getRequestId())
                .bizId(req.getBizId()).direction(mutation.getDirection())
                .warehouseCode(mutation.getWarehouseCode()).warehouseName(mutation.getWarehouseName())
                .changeQty(change).unitPrice(mutation.getUnitPrice())
                .amount(mutation.getAmount())
                .idempotencyKey(mutation.getIdempotencyKey()).reverseFlag("REVERSE".equals(req.getAction()))
                .reverseSourceId(mutation.getReverseSourceLedgerId()).build();
    }

    private ProjectStockLedgerDO originalLedger(Long id, Long materialId, Long projectId, String warehouse,
                                                 String direction, String changeQty) {
        return ProjectStockLedgerDO.builder().id(id).materialId(materialId).projectId(projectId)
                .warehouseCode(warehouse).warehouseName("Warehouse " + warehouse)
                .direction(direction).changeQty(new BigDecimal(changeQty))
                .unitPrice(new BigDecimal("2.00")).amount(new BigDecimal(changeQty).abs()
                        .multiply(new BigDecimal("2.00"))).reverseFlag(false).build();
    }

    private void makePayloadDifferent(ProjectStockLedgerDO ledger, String field) {
        if ("requestId".equals(field)) {
            ledger.setBizNo("other-request");
        } else if ("action".equals(field)) {
            ledger.setReverseFlag(true);
        } else if ("bizType".equals(field)) {
            ledger.setBizType("OTHER_BIZ_TYPE");
        } else if ("bizId".equals(field)) {
            ledger.setBizId(9002L);
        } else if ("materialId".equals(field)) {
            ledger.setMaterialId(11L);
        } else if ("projectId".equals(field)) {
            ledger.setProjectId(PROJECT_ID);
        } else if ("warehouse".equals(field)) {
            ledger.setWarehouseCode("OTHER");
        } else if ("direction".equals(field)) {
            ledger.setDirection("in");
        } else if ("quantity".equals(field)) {
            ledger.setChangeQty(new BigDecimal("-5"));
        } else if ("unitPrice".equals(field)) {
            ledger.setUnitPrice(new BigDecimal("3.00"));
        } else if ("amount".equals(field)) {
            ledger.setAmount(new BigDecimal("8.35"));
        } else if ("reverseSourceLedgerId".equals(field)) {
            ledger.setReverseSourceId(999L);
        } else {
            throw new AssertionError("unknown payload field: " + field);
        }
    }

    private void assignLedgerIds(long firstId) {
        AtomicLong ids = new AtomicLong(firstId);
        when(ledgerMapper.insert(any(ProjectStockLedgerDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectStockLedgerDO.class).setId(ids.getAndIncrement());
            return 1;
        });
    }

    @SuppressWarnings("unchecked")
    private Map<String, Long> ledgerIdMap(ProjectStockBatchPostResultDTO result) {
        try {
            Object value = result.getClass().getMethod("getLedgerIdByIdempotencyKey").invoke(result);
            assertTrue(value instanceof Map, "ledgerIdByIdempotencyKey must be a Map");
            return (Map<String, Long>) value;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("ProjectStockBatchPostResultDTO must expose ledgerIdByIdempotencyKey",
                    exception);
        }
    }

    private String scopeKey(ProjectStockBalanceDO scope) {
        return scope.getMaterialId() + "/" + scope.getProjectId() + "/" + scope.getWarehouseCode();
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
