package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostResultDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@Import({ProjectStockBatchPostingServiceImpl.class,
        ProjectStockBatchPostingMySqlIT.TenantDatabaseTestConfiguration.class})
class ProjectStockBatchPostingMySqlIT extends BaseDbUnitTest {

    private static final Long PROJECT_ID = 920001L;
    private static final Long TENANT_ID = 920077L;
    private static final String TAIL_FAILURE = "batch-ledger-tail-failure";

    @Resource
    private ProjectStockBatchPostingService service;
    @SpyBean
    private ProjectMaterialMapper materialMapper;
    @Resource
    private ProjectStockBalanceMapper balanceMapper;
    @Resource
    private SqlSessionFactory sqlSessionFactory;
    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;
    @Resource
    private TenantLineInnerInterceptor tenantLineInnerInterceptor;
    @SpyBean
    private ProjectStockLedgerMapper ledgerMapper;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void testTenantSqlInterceptorConfiguration() {
        assertTrue(mybatisPlusInterceptor.getInterceptors().get(0) == tenantLineInnerInterceptor);
        assertTrue(!tenantLineInnerInterceptor.getTenantLineHandler().ignoreTable("project_material"));
        assertTrue(!tenantLineInnerInterceptor.getTenantLineHandler().ignoreTable("project_stock_balance"));
        assertTrue(!tenantLineInnerInterceptor.getTenantLineHandler().ignoreTable("project_stock_ledger"));
    }

    @Test
    void testPostBatch_missingScopeUsesProductionTenantInterceptor() {
        Fixture fixture = fixture("tenant", "10", "4");
        Scope missing = scopeWithoutBalance(fixture.token, "TENANT", "C01");
        ProjectStockMutationDTO mutation = mutation(missing, "in", "3", "tenant-in", null);

        service.postBatch(request(fixture, "tenant", "POST", mutation));

        ProjectStockBalanceDO actual = balanceMapper.selectOne(
                ProjectStockBalanceDO::getMaterialId, missing.material.getId(),
                ProjectStockBalanceDO::getProjectId, PROJECT_ID,
                ProjectStockBalanceDO::getWarehouseCode, missing.balance.getWarehouseCode());
        assertNotNull(actual);
        assertEquals(TENANT_ID, actual.getTenantId());
        ProjectStockLedgerDO ledger = ledgerMapper.selectByIdempotencyKey(mutation.getIdempotencyKey());
        assertNotNull(ledger);
        assertEquals(TENANT_ID, ledger.getTenantId());
    }

    @Test
    void testPostBatch_realTransactionRollsBackAllBalancesAndLedgersOnTailFailure() {
        Fixture fixture = fixture("transaction", "10", "4");
        Scope missing = scopeWithoutBalance(fixture.token, "MISSING", "C01");
        ProjectStockBatchPostReqDTO req = request(fixture, "tx", "POST",
                mutation(fixture.first, "out", "2", "tx-out", null),
                mutation(missing, "in", "3", "tx-in", null));
        ProjectStockLedgerMapper realMapper =
                new SqlSessionTemplate(sqlSessionFactory).getMapper(ProjectStockLedgerMapper.class);
        AtomicInteger inserts = new AtomicInteger();
        doAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            int rows = realMapper.insert(invocation.getArgument(0, ProjectStockLedgerDO.class));
            assertEquals(1, rows);
            if (inserts.incrementAndGet() == 2) {
                throw new IllegalStateException(TAIL_FAILURE);
            }
            return rows;
        }).when(ledgerMapper).insert((ProjectStockLedgerDO) any(ProjectStockLedgerDO.class));

        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> service.postBatch(req));

        assertEquals(TAIL_FAILURE, failure.getMessage());
        assertBalance(fixture.first, "10");
        assertBalance(fixture.second, "4");
        assertScopeAbsent(missing);
        assertNull(ledgerMapper.selectByIdempotencyKey(key(fixture.first, "tx-out")));
        assertNull(ledgerMapper.selectByIdempotencyKey(key(missing, "tx-in")));
    }

    @Test
    void testPostBatch_concurrentSameKeyWritesOneOrderedLedgerSet() throws Exception {
        Fixture fixture = fixture("concurrent", "10", "4");
        ProjectStockBatchPostReqDTO firstReq = request(fixture, "concurrent", "POST",
                mutation(fixture.second, "in", "3", "concurrent-in", null),
                mutation(fixture.first, "out", "2", "concurrent-out", null));
        ProjectStockBatchPostReqDTO secondReq = request(fixture, "concurrent", "POST",
                mutation(fixture.second, "in", "3", "concurrent-in", null),
                mutation(fixture.first, "out", "2", "concurrent-out", null));
        ProjectMaterialMapper realMapper =
                new SqlSessionTemplate(sqlSessionFactory).getMapper(ProjectMaterialMapper.class);
        CountDownLatch competing = new CountDownLatch(2);
        CountDownLatch releaseLocks = new CountDownLatch(1);
        AtomicInteger arrivals = new AtomicInteger();
        doAnswer(invocation -> {
            Long materialId = invocation.getArgument(0, Long.class);
            if (fixture.first.material.getId().equals(materialId)) {
                arrivals.incrementAndGet();
                competing.countDown();
                if (!releaseLocks.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("material lock competition timeout");
                }
            }
            return realMapper.selectByIdForUpdate(materialId);
        }).when(materialMapper).selectByIdForUpdate(any(Long.class));

        List<Outcome> outcomes = concurrent(() -> service.postBatch(firstReq), () -> service.postBatch(secondReq),
                competing, releaseLocks);

        assertEquals(2, arrivals.get());
        assertEquals(2L, outcomes.stream().filter(it -> it.failure == null).count(), outcomes.toString());
        assertEquals(outcomes.get(0).result.getLedgerIds(), outcomes.get(1).result.getLedgerIds());
        ProjectStockLedgerDO outgoing = ledgerMapper.selectByIdempotencyKey(key(fixture.first, "concurrent-out"));
        ProjectStockLedgerDO incoming = ledgerMapper.selectByIdempotencyKey(key(fixture.second, "concurrent-in"));
        assertNotNull(outgoing);
        assertNotNull(incoming);
        assertEquals(Arrays.asList(outgoing.getId(), incoming.getId()), outcomes.get(0).result.getLedgerIds());
        assertEquals(2, ledgerMapper.selectListByBiz(firstReq.getBizType(), firstReq.getBizId()).size());
        assertBalance(fixture.first, "8");
        assertBalance(fixture.second, "7");
    }

    @Test
    void testPostBatch_concurrentSameKeyDifferentPayloadReturnsExplicitConflict() throws Exception {
        Fixture fixture = fixture("cc", "10", "4");
        String sharedKey = key(fixture.first, "concurrent-conflict");
        ProjectStockBatchPostReqDTO firstReq = request(fixture, "concurrent-conflict", "POST",
                mutation(fixture.first, "in", "1", "concurrent-conflict", null));
        ProjectStockBatchPostReqDTO secondReq = request(fixture, "concurrent-conflict", "POST",
                mutation(fixture.second, "in", "1", "concurrent-conflict", null));
        ProjectStockLedgerMapper realMapper =
                new SqlSessionTemplate(sqlSessionFactory).getMapper(ProjectStockLedgerMapper.class);
        CountDownLatch competing = new CountDownLatch(2);
        CountDownLatch releaseReads = new CountDownLatch(1);
        AtomicInteger arrivals = new AtomicInteger();
        doAnswer(invocation -> {
            String idempotencyKey = invocation.getArgument(0, String.class);
            if (sharedKey.equals(idempotencyKey)) {
                ProjectStockLedgerDO existing = realMapper.selectByIdempotencyKey(idempotencyKey);
                arrivals.incrementAndGet();
                competing.countDown();
                if (!releaseReads.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("idempotency lock competition timeout");
                }
                return existing;
            }
            return realMapper.selectByIdempotencyKey(idempotencyKey);
        }).when(ledgerMapper).selectByIdempotencyKey(any(String.class));

        List<Outcome> outcomes = concurrent(() -> service.postBatch(firstReq), () -> service.postBatch(secondReq),
                competing, releaseReads);

        assertTrue(arrivals.get() >= 2, "both first attempts must read the idempotency key before posting");
        assertEquals(1L, outcomes.stream().filter(it -> it.failure == null).count(), outcomes.toString());
        Outcome rejected = outcomes.stream().filter(it -> it.failure != null).findFirst()
                .orElseThrow(() -> new AssertionError("one request must be rejected"));
        assertTrue(rejected.failure instanceof ServiceException, rejected.toString());
        assertTrue(rejected.failure.getMessage().toLowerCase().contains("idempotency"), rejected.toString());
        assertNotNull(ledgerMapper.selectByIdempotencyKey(sharedKey));
        BigDecimal total = balanceMapper.selectById(fixture.first.balance.getId()).getCurrentQty()
                .add(balanceMapper.selectById(fixture.second.balance.getId()).getCurrentQty());
        assertDecimal(new BigDecimal("15"), total);
    }

    @Test
    void testPostBatch_caseInsensitiveWarehouseLegsShareOneNegativeStockGuard() {
        Fixture fixture = fixture("case", "10", "4");
        ProjectStockMutationDTO upper = mutation(fixture.first, "out", "6", "case-upper", null);
        ProjectStockMutationDTO lower = mutation(fixture.first, "out", "5", "case-lower", null);
        lower.setWarehouseCode(fixture.first.balance.getWarehouseCode().toLowerCase());

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(
                request(fixture, "case", "POST", upper, lower)));

        assertTrue(failure.getMessage().toLowerCase().contains("stock"));
        assertBalance(fixture.first, "10");
        assertNull(ledgerMapper.selectByIdempotencyKey(upper.getIdempotencyKey()));
        assertNull(ledgerMapper.selectByIdempotencyKey(lower.getIdempotencyKey()));
    }

    @Test
    void testPostBatch_negativeStockIsForbiddenWithoutPartialPositiveLeg() {
        Fixture fixture = fixture("negative", "1", "4");
        ProjectStockBatchPostReqDTO req = request(fixture, "negative", "POST",
                mutation(fixture.second, "in", "3", "negative-in", null),
                mutation(fixture.first, "out", "2", "negative-out", null));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(req));

        assertTrue(failure.getMessage().toLowerCase().contains("stock"));
        assertBalance(fixture.first, "1");
        assertBalance(fixture.second, "4");
        assertNull(ledgerMapper.selectByIdempotencyKey(key(fixture.first, "negative-out")));
        assertNull(ledgerMapper.selectByIdempotencyKey(key(fixture.second, "negative-in")));
    }

    @Test
    void testPostBatch_reverseRestoresExactBaselineAndSourceCanReverseOnlyOnce() {
        Fixture fixture = fixture("reverse", "10", "4");
        ProjectStockBatchPostResultDTO posted = service.postBatch(request(fixture, "source", "POST",
                mutation(fixture.second, "in", "3", "source-in", null),
                mutation(fixture.first, "out", "2", "source-out", null)));

        ProjectStockBatchPostResultDTO reversed = service.postBatch(request(fixture, "reverse", "REVERSE",
                mutation(fixture.second, "out", "3", "reverse-in", posted.getLedgerIds().get(1)),
                mutation(fixture.first, "in", "2", "reverse-out", posted.getLedgerIds().get(0))));

        assertEquals(2, reversed.getLedgerIds().size());
        assertBalance(fixture.first, "10");
        assertBalance(fixture.second, "4");
        assertEquals(posted.getLedgerIds().get(0),
                ledgerMapper.selectByIdempotencyKey(key(fixture.first, "reverse-out")).getReverseSourceId());
        assertEquals(posted.getLedgerIds().get(1),
                ledgerMapper.selectByIdempotencyKey(key(fixture.second, "reverse-in")).getReverseSourceId());
        ProjectStockLedgerDO sourceOut = ledgerMapper.selectById(posted.getLedgerIds().get(0));
        ProjectStockLedgerDO sourceIn = ledgerMapper.selectById(posted.getLedgerIds().get(1));
        ProjectStockLedgerDO reverseOut = ledgerMapper.selectByIdempotencyKey(key(fixture.first, "reverse-out"));
        ProjectStockLedgerDO reverseIn = ledgerMapper.selectByIdempotencyKey(key(fixture.second, "reverse-in"));
        assertDecimal(sourceOut.getUnitPrice(), reverseOut.getUnitPrice());
        assertDecimal(sourceOut.getAmount(), reverseOut.getAmount());
        assertDecimal(sourceIn.getUnitPrice(), reverseIn.getUnitPrice());
        assertDecimal(sourceIn.getAmount(), reverseIn.getAmount());

        ServiceException failure = assertThrows(ServiceException.class, () -> service.postBatch(
                request(fixture, "reverse-again", "REVERSE",
                        mutation(fixture.first, "in", "2", "again-out", posted.getLedgerIds().get(0)),
                        mutation(fixture.second, "out", "3", "again-in", posted.getLedgerIds().get(1)))));
        assertTrue(failure.getMessage().toLowerCase().contains("reverse"));
        assertBalance(fixture.first, "10");
        assertBalance(fixture.second, "4");
        assertNull(ledgerMapper.selectByIdempotencyKey(key(fixture.first, "again-out")));
        assertNull(ledgerMapper.selectByIdempotencyKey(key(fixture.second, "again-in")));
    }

    private Fixture fixture(String scenario, String firstQty, String secondQty) {
        String token = scenario + "-" + UUID.randomUUID().toString().replace("-", "");
        Scope first = scope(token, "FIRST", "A01", firstQty);
        Scope second = scope(token, "SECOND", "B01", secondQty);
        return new Fixture(token, first, second);
    }

    private Scope scope(String token, String name, String warehouse, String quantity) {
        ProjectMaterialDO material = ProjectMaterialDO.builder().materialCode("BATCH-" + name + "-" + token)
                .materialName("Batch posting material").unit("piece").safeStock(BigDecimal.ZERO)
                .maxStock(new BigDecimal("1000")).currentStock(new BigDecimal(quantity))
                .availableStock(new BigDecimal(quantity)).referencePrice(new BigDecimal("2.00")).status(0).build();
        assertEquals(1, materialMapper.insert(material));
        assertNotNull(material.getId());
        BigDecimal qty = new BigDecimal(quantity);
        ProjectStockBalanceDO balance = ProjectStockBalanceDO.builder().materialId(material.getId())
                .projectId(PROJECT_ID).warehouseCode(warehouse).warehouseName("Warehouse " + warehouse)
                .currentQty(qty).availableQty(qty).lockedQty(BigDecimal.ZERO).unit("piece").version(1).build();
        assertEquals(1, balanceMapper.insert(balance));
        assertNotNull(balance.getId());
        ProjectStockBalanceDO persisted = balanceMapper.selectById(balance.getId());
        assertNotNull(persisted);
        assertEquals(TENANT_ID, persisted.getTenantId());
        return new Scope(token, material, balance);
    }

    private Scope scopeWithoutBalance(String token, String name, String warehouse) {
        ProjectMaterialDO material = ProjectMaterialDO.builder().materialCode("BATCH-" + name + "-" + token)
                .materialName("Batch posting material").unit("piece").safeStock(BigDecimal.ZERO)
                .maxStock(new BigDecimal("1000")).currentStock(BigDecimal.ZERO)
                .availableStock(BigDecimal.ZERO).referencePrice(new BigDecimal("2.00")).status(0).build();
        assertEquals(1, materialMapper.insert(material));
        assertNotNull(material.getId());
        ProjectStockBalanceDO balance = ProjectStockBalanceDO.builder().materialId(material.getId())
                .projectId(PROJECT_ID).warehouseCode(warehouse).warehouseName("Warehouse " + warehouse)
                .currentQty(BigDecimal.ZERO).availableQty(BigDecimal.ZERO).lockedQty(BigDecimal.ZERO)
                .unit("piece").version(1).build();
        return new Scope(token, material, balance);
    }

    private ProjectStockBatchPostReqDTO request(Fixture fixture, String requestId, String action,
                                                 ProjectStockMutationDTO... mutations) {
        return ProjectStockBatchPostReqDTO.builder().requestId(requestId + "-" + fixture.token).action(action)
                .bizType("STOCK_BATCH_IT").bizId(fixture.first.material.getId())
                .mutations(Arrays.asList(mutations)).build();
    }

    private ProjectStockMutationDTO mutation(Scope scope, String direction, String quantity,
                                                   String key, Long reverseSourceId) {
        BigDecimal qty = new BigDecimal(quantity);
        return ProjectStockMutationDTO.builder().materialId(scope.material.getId()).projectId(PROJECT_ID)
                .warehouseCode(scope.balance.getWarehouseCode()).warehouseName(scope.balance.getWarehouseName())
                .direction(direction).quantity(qty).unit(scope.material.getUnit())
                .unitPrice(scope.material.getReferencePrice()).amount(qty.multiply(scope.material.getReferencePrice()))
                .idempotencyKey(key(scope, key))
                .reverseSourceLedgerId(reverseSourceId).build();
    }

    private String key(Scope scope, String base) {
        return base + "-" + scope.token;
    }

    private void assertBalance(Scope scope, String expected) {
        ProjectStockBalanceDO actual = balanceMapper.selectById(scope.balance.getId());
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual.getCurrentQty()));
        assertEquals(0, new BigDecimal(expected).compareTo(actual.getAvailableQty()));
    }

    private void assertScopeAbsent(Scope scope) {
        assertNull(balanceMapper.selectOne(ProjectStockBalanceDO::getMaterialId, scope.material.getId(),
                ProjectStockBalanceDO::getProjectId, PROJECT_ID,
                ProjectStockBalanceDO::getWarehouseCode, scope.balance.getWarehouseCode()));
    }

    private List<Outcome> concurrent(Callable<ProjectStockBatchPostResultDTO> first,
                                     Callable<ProjectStockBatchPostResultDTO> second,
                                     CountDownLatch competing, CountDownLatch releaseLocks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Outcome> one = executor.submit(() -> afterBarrier(first, ready, start));
            Future<Outcome> two = executor.submit(() -> afterBarrier(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(competing.await(10, TimeUnit.SECONDS), "both calls must reach the same material lock");
            releaseLocks.countDown();
            return Arrays.asList(one.get(30, TimeUnit.SECONDS), two.get(30, TimeUnit.SECONDS));
        } finally {
            releaseLocks.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Outcome afterBarrier(Callable<ProjectStockBatchPostResultDTO> action,
                                 CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setTenantId(TENANT_ID);
        ready.countDown();
        try {
            if (!start.await(10, TimeUnit.SECONDS)) {
                return new Outcome(null, new AssertionError("concurrent start timeout"));
            }
            return new Outcome(action.call(), null);
        } catch (Throwable failure) {
            return new Outcome(null, failure);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void assertDecimal(BigDecimal expected, BigDecimal actual) {
        assertNotNull(expected);
        assertNotNull(actual);
        assertEquals(0, expected.compareTo(actual));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantDatabaseTestConfiguration {

        @Bean
        TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }
    }

    private static final class Fixture {
        private final String token;
        private final Scope first;
        private final Scope second;

        private Fixture(String token, Scope first, Scope second) {
            this.token = token;
            this.first = first;
            this.second = second;
        }
    }

    private static final class Scope {
        private final String token;
        private final ProjectMaterialDO material;
        private final ProjectStockBalanceDO balance;

        private Scope(String token, ProjectMaterialDO material, ProjectStockBalanceDO balance) {
            this.token = token;
            this.material = material;
            this.balance = balance;
        }
    }

    private static final class Outcome {
        private final ProjectStockBatchPostResultDTO result;
        private final Throwable failure;

        private Outcome(ProjectStockBatchPostResultDTO result, Throwable failure) {
            this.result = result;
            this.failure = failure;
        }

        @Override
        public String toString() {
            return failure == null ? "success" : failure.getClass().getSimpleName() + ": " + failure.getMessage();
        }
    }
}
