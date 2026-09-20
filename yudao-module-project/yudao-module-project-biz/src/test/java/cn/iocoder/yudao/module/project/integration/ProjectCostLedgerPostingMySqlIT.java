package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostReqDTO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

@Import({ProjectCostLedgerPostingServiceImpl.class,
        ProjectCostLedgerPostingMySqlIT.TenantDatabaseTestConfiguration.class})
class ProjectCostLedgerPostingMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 930077L;
    private static final Long PROJECT_ID = 930001L;
    private static final LocalDate OCCUR_DATE = LocalDate.of(2026, 7, 23);

    @Resource
    private ProjectCostLedgerPostingService service;

    @SpyBean
    private ProjectCostLedgerMapper ledgerMapper;

    @Resource
    private SqlSessionFactory sqlSessionFactory;

    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;

    @Resource
    private TenantLineInnerInterceptor tenantLineInnerInterceptor;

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
        assertTrue(!tenantLineInnerInterceptor.getTenantLineHandler().ignoreTable("project_cost_ledger"));
    }

    @Test
    void testPost_usesProductionTenantInterceptorForOriginalAndReverse() {
        String token = token("tenant");
        Long sourceId = 101L;

        Long originalId = service.post(original(token + "-original", sourceId,
                "outsourcing_service", "80.00"));
        Long reverseId = service.post(reverse(token + "-reverse", sourceId,
                "outsourcing_service", "-80.00", originalId));

        ProjectCostLedgerDO original = ledgerMapper.selectById(originalId);
        ProjectCostLedgerDO reverse = ledgerMapper.selectById(reverseId);
        assertNotNull(original);
        assertNotNull(reverse);
        assertEquals(TENANT_ID, original.getTenantId());
        assertEquals(TENANT_ID, reverse.getTenantId());
        assertEquals(Boolean.FALSE, original.getReverseFlag());
        assertEquals(Boolean.TRUE, reverse.getReverseFlag());
        assertEquals(originalId, reverse.getReverseSourceId());
        assertDecimal(original.getAmount().negate(), reverse.getAmount());
        assertNotNull(original.getCreateTime());
        assertNotNull(reverse.getCreateTime());
    }

    @Test
    void testPost_concurrentSameKeyAndPayloadReturnsOneLegalFactAndSameId() throws Exception {
        String token = token("same-key");
        ProjectCostLedgerPostReqDTO first = original(token, 201L,
                "outsourcing_service", "80.00");
        ProjectCostLedgerPostReqDTO second = original(token, 201L,
                "outsourcing_service", "80.00");
        ProjectCostLedgerMapper realMapper =
                new SqlSessionTemplate(sqlSessionFactory).getMapper(ProjectCostLedgerMapper.class);
        CountDownLatch competingReads = new CountDownLatch(2);
        AtomicInteger arrivals = new AtomicInteger();
        doAnswer(invocation -> competingIdempotencyRead(realMapper, token,
                competingReads, arrivals)).when(ledgerMapper).selectByIdempotencyKey(eq(token));

        List<Outcome> outcomes = concurrent(() -> service.post(first), () -> service.post(second));

        assertTrue(arrivals.get() >= 2, "both first attempts must reach the idempotency read probe");
        assertEquals(2L, outcomes.stream().filter(it -> it.failure == null).count(), outcomes.toString());
        assertEquals(outcomes.get(0).id, outcomes.get(1).id);
        List<ProjectCostLedgerDO> rows = ledgerMapper.selectList(
                ProjectCostLedgerDO::getIdempotencyKey, first.getIdempotencyKey());
        assertEquals(1, rows.size());
        assertEquals(outcomes.get(0).id, rows.get(0).getId());
        assertEquals(TENANT_ID, rows.get(0).getTenantId());
    }

    @Test
    void testPost_concurrentSameKeyDifferentPayloadReturnsExplicitConflict() throws Exception {
        String sharedKey = token("different-payload");
        ProjectCostLedgerPostReqDTO first = original(sharedKey, 251L,
                "outsourcing_service", "80.00");
        ProjectCostLedgerPostReqDTO second = original(sharedKey, 251L,
                "outsourcing_service", "81.00");
        ProjectCostLedgerMapper realMapper =
                new SqlSessionTemplate(sqlSessionFactory).getMapper(ProjectCostLedgerMapper.class);
        CountDownLatch competingReads = new CountDownLatch(2);
        AtomicInteger arrivals = new AtomicInteger();
        doAnswer(invocation -> {
            ProjectCostLedgerDO existing = realMapper.selectByIdempotencyKey(sharedKey);
            arrivals.incrementAndGet();
            competingReads.countDown();
            if (!competingReads.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("idempotency read competition timeout");
            }
            return existing;
        }).when(ledgerMapper).selectByIdempotencyKey(eq(sharedKey));

        List<Outcome> outcomes = concurrent(() -> service.post(first), () -> service.post(second));

        assertTrue(arrivals.get() >= 2, "both first attempts must reach the idempotency read probe");
        assertEquals(1L, outcomes.stream().filter(it -> it.failure == null).count(), outcomes.toString());
        Outcome rejected = outcomes.stream().filter(it -> it.failure != null).findFirst()
                .orElseThrow(() -> new AssertionError("one request must be rejected"));
        assertTrue(rejected.failure instanceof ServiceException, rejected.toString());
        List<ProjectCostLedgerDO> rows = ledgerMapper.selectList(
                ProjectCostLedgerDO::getIdempotencyKey, sharedKey);
        assertEquals(1, rows.size());
        Outcome winner = outcomes.stream().filter(it -> it.failure == null).findFirst()
                .orElseThrow(() -> new AssertionError("one request must win"));
        assertEquals(winner.id, rows.get(0).getId());
        BigDecimal persistedAmount = rows.get(0).getAmount();
        assertTrue(persistedAmount.compareTo(first.getAmount()) == 0
                || persistedAmount.compareTo(second.getAmount()) == 0);
    }

    @Test
    void testPost_concurrentDifferentKeysCanReverseSameSourceOnlyOnce() throws Exception {
        String token = token("same-source");
        Long sourceId = 301L;
        Long originalId = service.post(original(token + "-original", sourceId,
                "outsourcing_adjustment", "-12.34"));
        ProjectCostLedgerPostReqDTO first = reverse(token + "-reverse-a", sourceId,
                "outsourcing_adjustment", "12.34", originalId);
        ProjectCostLedgerPostReqDTO second = reverse(token + "-reverse-b", sourceId,
                "outsourcing_adjustment", "12.34", originalId);
        ProjectCostLedgerMapper realMapper =
                new SqlSessionTemplate(sqlSessionFactory).getMapper(ProjectCostLedgerMapper.class);
        CountDownLatch competingReads = new CountDownLatch(2);
        AtomicInteger arrivals = new AtomicInteger();
        doAnswer(invocation -> competingIdempotencyRead(realMapper,
                invocation.getArgument(0, String.class), competingReads, arrivals))
                .when(ledgerMapper).selectByIdempotencyKey(eq(first.getIdempotencyKey()));
        doAnswer(invocation -> competingIdempotencyRead(realMapper,
                invocation.getArgument(0, String.class), competingReads, arrivals))
                .when(ledgerMapper).selectByIdempotencyKey(eq(second.getIdempotencyKey()));

        List<Outcome> outcomes = concurrent(() -> service.post(first), () -> service.post(second));

        assertTrue(arrivals.get() >= 2, "both reversals must reach the idempotency read probe");
        assertEquals(1L, outcomes.stream().filter(it -> it.failure == null).count(), outcomes.toString());
        assertEquals(1L, outcomes.stream().filter(it -> it.failure != null).count(), outcomes.toString());
        Outcome rejected = outcomes.stream().filter(it -> it.failure != null).findFirst()
                .orElseThrow(() -> new AssertionError("one reverse must be rejected"));
        assertTrue(rejected.failure instanceof ServiceException, rejected.toString());
        String rejectedKey = outcomes.get(0).failure == null
                ? second.getIdempotencyKey() : first.getIdempotencyKey();
        assertTrue(ledgerMapper.selectList(ProjectCostLedgerDO::getIdempotencyKey, rejectedKey).isEmpty());
        List<ProjectCostLedgerDO> reversals = ledgerMapper.selectList(
                ProjectCostLedgerDO::getReverseSourceId, originalId);
        assertEquals(1, reversals.size());
        Outcome winner = outcomes.stream().filter(it -> it.failure == null).findFirst()
                .orElseThrow(() -> new AssertionError("one reverse must win"));
        assertEquals(winner.id, reversals.get(0).getId());
        assertEquals(Boolean.TRUE, reversals.get(0).getReverseFlag());
        assertDecimal(new BigDecimal("12.34"), reversals.get(0).getAmount());
        assertEquals(TENANT_ID, reversals.get(0).getTenantId());
        ProjectCostLedgerDO source = ledgerMapper.selectById(originalId);
        assertEquals(Boolean.FALSE, source.getReverseFlag());
        assertDecimal(new BigDecimal("-12.34"), source.getAmount());
        assertEquals(2, ledgerMapper.selectList(ProjectCostLedgerDO::getSourceId, sourceId).size());
    }

    @Test
    void testPost_concurrentSameReverseKeyAndPayloadReturnsSameId() throws Exception {
        String token = token("same-reverse-key");
        Long sourceId = 351L;
        Long originalId = service.post(original(token + "-original", sourceId,
                "outsourcing_service", "80.00"));
        ProjectCostLedgerPostReqDTO first = reverse(token + "-reverse", sourceId,
                "outsourcing_service", "-80.00", originalId);
        ProjectCostLedgerPostReqDTO second = reverse(token + "-reverse", sourceId,
                "outsourcing_service", "-80.00", originalId);
        ProjectCostLedgerMapper realMapper =
                new SqlSessionTemplate(sqlSessionFactory).getMapper(ProjectCostLedgerMapper.class);
        CountDownLatch competingReads = new CountDownLatch(2);
        AtomicInteger arrivals = new AtomicInteger();
        doAnswer(invocation -> competingIdempotencyRead(realMapper, first.getIdempotencyKey(),
                competingReads, arrivals)).when(ledgerMapper)
                .selectByIdempotencyKey(eq(first.getIdempotencyKey()));

        List<Outcome> outcomes = concurrent(() -> service.post(first), () -> service.post(second));

        assertTrue(arrivals.get() >= 2, "both reversals must reach the idempotency read probe");
        assertEquals(2L, outcomes.stream().filter(it -> it.failure == null).count(), outcomes.toString());
        assertEquals(outcomes.get(0).id, outcomes.get(1).id);
        List<ProjectCostLedgerDO> reversals = ledgerMapper.selectList(
                ProjectCostLedgerDO::getReverseSourceId, originalId);
        assertEquals(1, reversals.size());
        assertEquals(outcomes.get(0).id, reversals.get(0).getId());
    }

    @Test
    void testPost_tenantIsolationAllowsSameKeyAndRejectsCrossTenantReverse() {
        String key = token("tenant-isolation");
        Long firstTenantId = service.post(original(key, 401L,
                "outsourcing_service", "80.00"));
        Long otherTenantId = TENANT_ID + 1;
        TenantContextHolder.setTenantId(otherTenantId);
        try {
            Long secondTenantId = service.post(original(key, 401L,
                    "outsourcing_service", "80.00"));

            assertTrue(!firstTenantId.equals(secondTenantId));
            ProjectCostLedgerDO secondTenantRow = ledgerMapper.selectById(secondTenantId);
            assertNotNull(secondTenantRow);
            assertEquals(otherTenantId, secondTenantRow.getTenantId());
            ServiceException failure = org.junit.jupiter.api.Assertions.assertThrows(ServiceException.class,
                    () -> service.post(reverse(key + "-cross-reverse", 401L,
                            "outsourcing_service", "-80.00", firstTenantId)));
            assertTrue(failure.getMessage() != null && !failure.getMessage().trim().isEmpty());
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }
    }

    private ProjectCostLedgerPostReqDTO original(String key, Long sourceId,
                                                  String costType, String amount) {
        return post(key, "outsourcing_reconciliation", sourceId, costType, amount, null);
    }

    private ProjectCostLedgerPostReqDTO reverse(String key, Long sourceId, String costType,
                                                 String amount, Long reverseSourceId) {
        return post(key, "outsourcing_reconciliation_reverse", sourceId,
                costType, amount, reverseSourceId);
    }

    private ProjectCostLedgerPostReqDTO post(String key, String sourceType, Long sourceId,
                                              String costType, String amount, Long reverseSourceId) {
        return ProjectCostLedgerPostReqDTO.builder()
                .idempotencyKey(key)
                .projectId(PROJECT_ID)
                .sourceType(sourceType)
                .sourceId(sourceId)
                .costType(costType)
                .amount(new BigDecimal(amount))
                .occurDate(OCCUR_DATE)
                .remark("cost posting MySQL test")
                .reverseSourceId(reverseSourceId)
                .build();
    }

    private List<Outcome> concurrent(Callable<Long> first, Callable<Long> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Outcome> one = executor.submit(() -> afterBarrier(first, ready, start));
            Future<Outcome> two = executor.submit(() -> afterBarrier(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            return Arrays.asList(one.get(30, TimeUnit.SECONDS), two.get(30, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private ProjectCostLedgerDO competingIdempotencyRead(ProjectCostLedgerMapper realMapper,
                                                          String idempotencyKey,
                                                          CountDownLatch competingReads,
                                                          AtomicInteger arrivals) throws Exception {
        ProjectCostLedgerDO existing = realMapper.selectByIdempotencyKey(idempotencyKey);
        int arrival = arrivals.incrementAndGet();
        if (arrival <= 2) {
            competingReads.countDown();
            if (!competingReads.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("idempotency read competition timeout");
            }
        }
        return existing;
    }

    private Outcome afterBarrier(Callable<Long> action, CountDownLatch ready, CountDownLatch start) {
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

    private String token(String scenario) {
        return scenario + "-" + UUID.randomUUID().toString().replace("-", "");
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

    private static final class Outcome {
        private final Long id;
        private final Throwable failure;

        private Outcome(Long id, Throwable failure) {
            this.id = id;
            this.failure = failure;
        }

        @Override
        public String toString() {
            return failure == null ? "success:" + id
                    : failure.getClass().getSimpleName() + ": " + failure.getMessage();
        }
    }
}
