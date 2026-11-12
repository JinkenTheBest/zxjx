package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseCostService;
import cn.iocoder.yudao.module.project.service.outsourcing.*;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 真实成本来源服务/外协成本协调/Mapper/事务/汇总；上游单据审批状态以已确认领域对象输入。
 * 不模拟SQL或汇总；库存与外协分配边界mock并断言没有调用，不声称完整审批或外协单据验收。 */
@Import({ProjectCostLedgerServiceImpl.class, ProjectCostLedgerPostingServiceImpl.class,
        ProjectCostRevisionServiceImpl.class, ProjectStatsServiceImpl.class, ProjectPurchaseCostService.class,
        ProjectOutsourcingReconciliationLedgerCoordinator.class, ProjectCostCurrentReadMySqlIT.TenantConfiguration.class})
class ProjectCostCurrentReadMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 923033L;
    @SpyBean private ProjectBaseMapper projects;
    @Resource private ProjectCostLedgerMapper ledger;
    @Resource private ProjectCostLedgerService legacy;
    @Resource private ProjectCostLedgerPostingService posting;
    @Resource private ProjectCostRevisionService revisions;
    @Resource private ProjectStatsServiceImpl stats;
    @Resource private ProjectPurchaseCostService purchase;
    @Resource private ProjectOutsourcingReconciliationLedgerCoordinator outsourcing;
    @Resource private PlatformTransactionManager transactions;
    @Resource private javax.sql.DataSource dataSource;
    @Resource private TenantLineInnerInterceptor tenant;
    @Resource private MybatisPlusInterceptor mybatis;
    @MockBean private ProjectStockBatchPostingService stock;
    @MockBean private ProjectOutsourcingAllocationService allocation;
    private Long projectId;
    private Long ledgerId;
    private JdbcTemplate jdbc;

    @BeforeAll static void isolated() {
        assertEquals("true", System.getenv("PH2_REWORK_ISOLATED_DB"));
        assertEquals("zxjx-ph2-023-mysql-20261008", System.getenv("PH2_REWORK_CONTAINER"));
    }
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(TENANT); jdbc = new JdbcTemplate(dataSource);
        assertSame(tenant, mybatis.getInterceptors().get(0));
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("PH2-023-SUM-" + UUID.randomUUID())
                .projectName("成本当前读并发").projectType("REPAIR").status("producing")
                .totalCostAmount(BigDecimal.ZERO).receivedAmount(BigDecimal.ZERO).build();
        projects.insert(project); projectId = project.getId();
        ProjectCostLedgerDO initial = ProjectCostLedgerDO.builder().projectId(projectId).sourceType("rework_record")
                .sourceId(1L).costType("labor").amount(new BigDecimal("200"))
                .occurDate(LocalDate.now()).reverseFlag(false).build();
        ledger.insert(initial); ledgerId = initial.getId(); stats.recalculateProjectCost(projectId);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @ParameterizedTest
    @ValueSource(strings = {"cost_apply", "material_requisition", "outsourcing", "outsourcing_reverse", "purchase"})
    void currentReadAndProjectFirstLocksKeepConcurrentOtherSourceTotal(String source) throws Exception {
        if ("outsourcing_reverse".equals(source)) {
            posting.post(external()); stats.recalculateProjectCost(projectId);
        }
        CountDownLatch snapshotReady = new CountDownLatch(1), projectLocked = new CountDownLatch(1), waitingForProject = new CountDownLatch(1);
        doAnswer(invocation -> {
            if (Thread.currentThread().getName().equals("PH2-023-other-source")) waitingForProject.countDown();
            return invocation.callRealMethod();
        }).when(projects).selectByIdForUpdate(projectId);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> other = pool.submit(() -> {
                Thread.currentThread().setName("PH2-023-other-source"); TenantContextHolder.setTenantId(TENANT);
                try { new TransactionTemplate(transactions).execute(status -> {
                    assertEquals("REPEATABLE-READ", jdbc.queryForObject("SELECT @@transaction_isolation", String.class));
                    ledger.selectById(ledgerId); snapshotReady.countDown(); await(projectLocked);
                    mutateOtherSource(source); return null;
                }); } finally { TenantContextHolder.clear(); }
            });
            Future<?> correction = pool.submit(() -> {
                TenantContextHolder.setTenantId(TENANT);
                try { new TransactionTemplate(transactions).execute(status -> {
                    await(snapshotReady); assertNotNull(projects.selectByIdForUpdate(projectId));
                    projectLocked.countDown(); await(waitingForProject);
                    revisions.revise(ProjectCostRevisionReqDTO.builder().projectId(projectId).ledgerId(ledgerId)
                            .revisionKey("PH2-023:" + projectId).expectedAmount(new BigDecimal("200"))
                            .amount(new BigDecimal("250")).reason("并发更正验证").build()); return null;
                }); } finally { TenantContextHolder.clear(); }
            });
            correction.get(30, TimeUnit.SECONDS); other.get(30, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS)); }
        BigDecimal expected = new BigDecimal("outsourcing_reverse".equals(source) ? "250.00" : "330.00");
        assertEquals(expected, projects.selectById(projectId).getTotalCostAmount());
        assertEquals(expected, jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger WHERE project_id=?", BigDecimal.class, projectId));
        assertEquals(new BigDecimal("250.00"), ledger.selectById(ledgerId).getAmount());
        verifyNoInteractions(stock, allocation);
    }

    private void mutateOtherSource(String source) {
        if ("cost_apply".equals(source)) {
            legacy.createFromCostApply(ProjectCostApplyDO.builder().id(2L).projectId(projectId).costType("expense")
                    .amount(new BigDecimal("80")).occurDate(LocalDate.now()).approvalStatus("confirmed").build());
            stats.recalculateAll(projectId);
        } else if ("material_requisition".equals(source)) {
            ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder().id(2L).projectId(projectId)
                    .approvalStatus("confirmed").build();
            requisition.setCreateTime(java.time.LocalDateTime.now());
            legacy.createForNewlyApprovedMaterialRequisition(requisition, new BigDecimal("80.00"), LocalDate.now(), 30L);
            stats.recalculateAll(projectId);
        } else if ("outsourcing".equals(source)) {
            posting.post(external()); stats.recalculateProjectCost(projectId);
        } else if ("outsourcing_reverse".equals(source)) {
            ProjectOutsourcingReconciliationDO doc = ProjectOutsourcingReconciliationDO.builder().id(2L).projectId(projectId)
                    .serviceNetAmount(new BigDecimal("80")).companyLossCost(BigDecimal.ZERO).adjustmentAmount(BigDecimal.ZERO).build();
            List<ProjectOutsourcingReconciliationLedgerCoordinator.LockedCost> costs = outsourcing.lockOriginalCosts(doc,
                    Collections.emptyList(), Collections.singletonList(ProjectOutsourcingReconciliationChargeDO.builder()
                            .reconciliationId(2L).chargeType("SERVICE_FEE").netAmount(new BigDecimal("80")).build()));
            outsourcing.postReverseCosts(doc, costs, "并发冲销验证"); stats.recalculateProjectCost(projectId);
        } else {
            // 与真实采购确认入口同一锁序：单据已确认范围内，先项目锁再调用成本服务。
            assertNotNull(projects.selectByIdForUpdate(projectId));
            purchase.post(ProjectPurchaseInboundDO.builder().id(2L).projectId(projectId).inboundNo("TEST")
                    .inboundDate(LocalDate.now()).build(), Collections.singletonList(ProjectPurchaseInboundItemDO.builder()
                    .qty(BigDecimal.ONE).unitPrice(new BigDecimal("80")).build()));
        }
    }
    private ProjectCostLedgerPostReqDTO external() {
        return ProjectCostLedgerPostReqDTO.builder().projectId(projectId).sourceType("outsourcing_reconciliation")
                .sourceId(2L).costType("outsourcing_service").amount(new BigDecimal("80"))
                .occurDate(LocalDate.now()).idempotencyKey("OSRC-COST:2:outsourcing_service:P").build();
    }
    private void await(CountDownLatch latch) {
        try { assertTrue(latch.await(10, TimeUnit.SECONDS)); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0); return tenant;
        }
    }
}
