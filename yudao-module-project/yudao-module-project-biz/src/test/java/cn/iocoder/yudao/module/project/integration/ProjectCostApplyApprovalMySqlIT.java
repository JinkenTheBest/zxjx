package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationApprovalService;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationApprovalServiceImpl;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.COST_APPLY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

@Import({ProjectApplicationApprovalServiceImpl.class, ProjectCostLedgerServiceImpl.class})
class ProjectCostApplyApprovalMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 931011L;
    private static final Long PROJECT_ID = 931012L;

    @Resource
    private ProjectApplicationApprovalService approvalService;
    @Resource
    private ProjectCostApplyMapper costApplyMapper;
    @SpyBean
    private ProjectCostLedgerMapper ledgerMapper;
    @Resource
    private ProjectOperationLogMapper operationLogMapper;
    @SpyBean
    private ProjectCostLedgerServiceImpl ledgerService;
    @SpyBean
    private ProjectOperationLogServiceImpl operationLogService;
    @Resource
    private PlatformTransactionManager transactionManager;
    @MockBean
    private ProjectStatsService projectStatsService;

    private final List<Long> createdApplyIds = new ArrayList<>();

    @BeforeEach
    void setTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.setTenantId(TENANT_ID);
        for (Long applyId : createdApplyIds) {
            ProjectCostLedgerDO ledger = ledgerMapper.selectBySource(COST_APPLY, applyId);
            if (ledger != null) {
                ledgerMapper.deleteById(ledger.getId());
            }
            operationLogMapper.selectListByObjectCodeAndBizId(ProjectCostApplyApprovalMySqlIT.PROCESS_KEY,
                    applyId).forEach(log -> operationLogMapper.deleteById(log.getId()));
            costApplyMapper.deleteById(applyId);
        }
        createdApplyIds.clear();
        TenantContextHolder.clear();
    }

    private static final String PROCESS_KEY = "project_cost_apply";

    @Test
    void approveCostApply_planApprovalIdNullWritesOneLedgerAndOneLog() {
        ProjectCostApplyDO apply = insertProcessingApply();

        approvalService.approveCostApply(apply.getProcessInstanceId(), 931013L, "approved without plan");

        ProjectCostApplyDO persisted = costApplyMapper.selectById(apply.getId());
        ProjectCostLedgerDO ledger = ledgerMapper.selectBySource(COST_APPLY, apply.getId());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), persisted.getApprovalStatus());
        assertEquals(0, new BigDecimal("1234567890123456.78").compareTo(ledger.getAmount()));
        assertEquals(1, operationLogMapper.selectListByObjectCodeAndBizId(PROCESS_KEY, apply.getId()).size());
    }

    @Test
    void approveCostApply_replayedFinalEventWritesOneLedgerAndOneLog() {
        ProjectCostApplyDO apply = insertProcessingApply();

        approvalService.approveCostApply(apply.getProcessInstanceId(), 931013L, "approved");
        approvalService.approveCostApply(apply.getProcessInstanceId(), 931013L, null);

        ProjectCostApplyDO persisted = costApplyMapper.selectById(apply.getId());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), persisted.getApprovalStatus());
        assertEquals(1, ledgerMapper.selectListBySource(COST_APPLY, apply.getId()).size());
        assertEquals(1, operationLogMapper.selectListByObjectCodeAndBizId(PROCESS_KEY, apply.getId()).size());
        verify(projectStatsService).recalculateAll(eq(PROJECT_ID));
    }

    @Test
    void approveCostApply_statsFailureAfterLedgerRollsBackStatusLedgerAndLog() {
        ProjectCostApplyDO apply = insertProcessingApply();
        doThrow(new IllegalStateException("stats failure after ledger"))
                .when(projectStatsService).recalculateAll(eq(PROJECT_ID));

        assertThrows(IllegalStateException.class,
                () -> approvalService.approveCostApply(apply.getProcessInstanceId(), 931013L, "approved"));

        assertApprovalSideEffectsRolledBack(apply);
    }

    @Test
    void approveCostApply_crossTenantProcessInstanceIsNotVisible() {
        ProjectCostApplyDO apply = insertProcessingApply();

        TenantContextHolder.setTenantId(TENANT_ID + 1);
        ServiceException failure = assertThrows(ServiceException.class,
                () -> approvalService.approveCostApply(apply.getProcessInstanceId(), 931013L, "approved"));
        assertEquals(COST_APPLY_NOT_EXISTS.getCode(), failure.getCode());

        TenantContextHolder.setTenantId(TENANT_ID);
        assertApprovalSideEffectsRolledBack(apply);
    }

    @Test
    void approveCostApply_ledgerFailureAfterInsertRollsBackStatusLedgerAndLog() {
        ProjectCostApplyDO apply = insertProcessingApply();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("ledger failure after insert");
        }).when(ledgerService).createFromCostApply(any(ProjectCostApplyDO.class));

        assertThrows(IllegalStateException.class,
                () -> approvalService.approveCostApply(apply.getProcessInstanceId(), 931013L, "approved"));

        assertApprovalSideEffectsRolledBack(apply);
    }

    @Test
    void approveCostApply_operationLogFailureRollsBackStatusLedgerAndLog() {
        ProjectCostApplyDO apply = insertProcessingApply();
        doThrow(new IllegalStateException("operation log failure"))
                .when(operationLogService).createOperationLog(any());

        assertThrows(IllegalStateException.class,
                () -> approvalService.approveCostApply(apply.getProcessInstanceId(), 931013L, "approved"));

        assertApprovalSideEffectsRolledBack(apply);
    }

    @Test
    void createFromCostApply_concurrentTransactionsConvergeAndContinueAfterUniqueConflict() throws Exception {
        ProjectCostApplyDO apply = insertConfirmedApply();
        CountDownLatch initialReads = new CountDownLatch(2);
        AtomicInteger readCount = new AtomicInteger();
        doAnswer(invocation -> {
            ProjectCostLedgerDO existing = (ProjectCostLedgerDO) invocation.callRealMethod();
            if (readCount.incrementAndGet() <= 2) {
                initialReads.countDown();
                await(initialReads, "both transactions must read before either insert");
            }
            return existing;
        }).when(ledgerMapper).selectBySource(eq(COST_APPLY), eq(apply.getId()));

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        List<Outcome> outcomes = runConcurrent(
                () -> postLedgerAndContinue(transactionTemplate, apply, "first transaction continued"),
                () -> postLedgerAndContinue(transactionTemplate, apply, "second transaction continued"));

        assertEquals(2, outcomes.size());
        assertTrue(outcomes.stream().allMatch(outcome -> outcome.failure == null), outcomes.toString());
        assertEquals(outcomes.get(0).ledgerId, outcomes.get(1).ledgerId);
        assertEquals(1, ledgerMapper.selectListBySource(COST_APPLY, apply.getId()).size());
        String finalDescription = costApplyMapper.selectById(apply.getId()).getDescription();
        assertTrue(Arrays.asList("first transaction continued", "second transaction continued")
                .contains(finalDescription));
    }

    private Long postLedgerAndContinue(TransactionTemplate transactionTemplate,
            ProjectCostApplyDO apply, String description) {
        return transactionTemplate.execute(status -> {
            TenantContextHolder.setTenantId(TENANT_ID);
            try {
                Long ledgerId = ledgerService.createFromCostApply(apply);
                assertEquals(1, costApplyMapper.updateById(ProjectCostApplyDO.builder()
                        .id(apply.getId()).description(description).build()));
                return ledgerId;
            } finally {
                TenantContextHolder.clear();
            }
        });
    }

    private void assertApprovalSideEffectsRolledBack(ProjectCostApplyDO apply) {
        ProjectCostApplyDO persisted = costApplyMapper.selectById(apply.getId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), persisted.getApprovalStatus());
        assertNull(ledgerMapper.selectBySource(COST_APPLY, apply.getId()));
        assertTrue(operationLogMapper.selectListByObjectCodeAndBizId(PROCESS_KEY, apply.getId()).isEmpty());
    }

    private ProjectCostApplyDO insertProcessingApply() {
        return insertApply(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                "process-" + UUID.randomUUID());
    }

    private ProjectCostApplyDO insertConfirmedApply() {
        return insertApply(ProjectApprovalStatusEnum.CONFIRMED.getStatus(),
                "process-" + UUID.randomUUID());
    }

    private ProjectCostApplyDO insertApply(String status, String processInstanceId) {
        ProjectCostApplyDO apply = ProjectCostApplyDO.builder()
                .applyNo("MAT011-" + UUID.randomUUID())
                .projectId(PROJECT_ID)
                .planApprovalId(null)
                .applicantUserId(931014L)
                .applicantDeptId(931015L)
                .costType("travel")
                .amount(new BigDecimal("1234567890123456.78"))
                .occurDate(LocalDate.of(2026, 8, 25))
                .description("MAT-011 transaction fixture")
                .processInstanceId(processInstanceId)
                .approvalStatus(status)
                .versionNo(1)
                .latestFlag(true)
                .build();
        assertEquals(1, costApplyMapper.insert(apply));
        createdApplyIds.add(apply.getId());
        return apply;
    }

    private List<Outcome> runConcurrent(ThrowingSupplier first, ThrowingSupplier second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Outcome> one = executor.submit(() -> runAfterBarrier(first, ready, start));
            Future<Outcome> two = executor.submit(() -> runAfterBarrier(second, ready, start));
            await(ready, "both transactions must be ready");
            start.countDown();
            return Arrays.asList(one.get(30, TimeUnit.SECONDS), two.get(30, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Outcome runAfterBarrier(ThrowingSupplier supplier,
            CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setTenantId(TENANT_ID);
        ready.countDown();
        try {
            await(start, "concurrent transactions must start");
            return new Outcome(supplier.get(), null);
        } catch (Throwable failure) {
            return new Outcome(null, failure);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void await(CountDownLatch latch, String message) {
        try {
            assertTrue(latch.await(15, TimeUnit.SECONDS), message);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(message, exception);
        }
    }

    @FunctionalInterface
    private interface ThrowingSupplier {
        Long get() throws Exception;
    }

    private static final class Outcome {
        private final Long ledgerId;
        private final Throwable failure;

        private Outcome(Long ledgerId, Throwable failure) {
            this.ledgerId = ledgerId;
            this.failure = failure;
        }

        @Override
        public String toString() {
            return failure == null ? "success:" + ledgerId
                    : failure.getClass().getSimpleName() + ":" + failure.getMessage();
        }
    }
}
