package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.mybatis.spring.annotation.MapperScan;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doThrow;

/** 仅允许在PH2-001本机专用MySQL库运行；测试进程在Windows宿主执行。 */
@Import({ProjectCostLedgerPostingServiceImpl.class, ProjectCostRevisionServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectCostFoundationMySqlIT.TenantConfiguration.class})
@MapperScan(basePackageClasses = {ProjectCostLedgerMapper.class, ProjectBaseMapper.class,
        ProjectReceiptRecordMapper.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13316/ph2_001_service?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {
        "DELETE FROM project_cost_revision WHERE tenant_id IN (990201,990202)",
        "DELETE FROM project_cost_ledger WHERE tenant_id IN (990201,990202)",
        "DELETE FROM project_base WHERE tenant_id IN (990201,990202)"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectCostFoundationMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 990201L;
    private static final long PROJECT = 99020101L;
    @Resource private ProjectCostLedgerPostingService posting;
    @Resource private ProjectCostRevisionService revisions;
    @Resource private SqlSessionFactory sqlSessionFactory;
    private JdbcTemplate jdbc;
    @SpyBean private ProjectStatsServiceImpl stats;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_001_service", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TenantContextHolder.setTenantId(TENANT);
        seedProject(PROJECT, TENANT);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void completedProjectStoresActualCostOnceAndKeepsRevisionHistory() {
        ProjectCostLedgerPostReqDTO request = fact("monthly_manufacturing_allocation", "manufacturing", "600.00");
        request.setSourceDocumentId(900L);
        request.setPersonId(901L);
        Long id = posting.post(request);
        assertEquals(id, posting.post(request));
        assertMoney("600.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
        assertMoney("400.00", "SELECT profit_amount FROM project_base WHERE id=" + PROJECT);
        assertEquals(900L, jdbc.queryForObject("SELECT source_document_id FROM project_cost_ledger WHERE id=?", Long.class, id));
        assertEquals(901L, jdbc.queryForObject("SELECT person_id FROM project_cost_ledger WHERE id=?", Long.class, id));

        ProjectCostRevisionReqDTO first = revision(id, "r1", "600.00", "720.00");
        revisions.revise(first);
        assertMoney("720.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
        assertMoney("280.00", "SELECT profit_amount FROM project_base WHERE id=" + PROJECT);
        revisions.revise(revision(id, "r2", "720.00", "800.00"));
        revisions.revise(first);

        assertMoney("800.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
        assertMoney("200.00", "SELECT profit_amount FROM project_base WHERE id=" + PROJECT);
        assertEquals(1, count("project_cost_ledger"));
        assertEquals(2, count("project_cost_revision"));
        assertMoney("600.00", "SELECT before_amount FROM project_cost_revision WHERE tenant_id=" + TENANT + " AND revision_key='r1'");
        assertMoney("720.00", "SELECT after_amount FROM project_cost_revision WHERE tenant_id=" + TENANT + " AND revision_key='r1'");
    }

    @Test void refreshFailureRollsBackAuditAndEffectiveAmount() {
        Long id = posting.post(fact("monthly_manufacturing_allocation", "manufacturing", "600.00"));
        doThrow(new IllegalStateException("测试注入：项目汇总写入失败"))
                .when(stats).recalculateProjectCost(PROJECT);

        assertThrows(RuntimeException.class, () -> revisions.revise(revision(id, "rollback", "600.00", "720.00")));

        assertEquals(0, count("project_cost_revision"));
        assertMoney("600.00", "SELECT amount FROM project_cost_ledger WHERE id=" + id);
        assertMoney("600.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
    }

    @Test void concurrentSameSourceOnlyCreatesOneEffectiveCharge() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Long> submit = () -> {
            TenantContextHolder.setTenantId(TENANT);
            try {
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return posting.post(fact("repair_labor", "labor", "400.00"));
            } finally { TenantContextHolder.clear(); }
        };
        try {
            Future<Long> first = executor.submit(submit);
            Future<Long> second = executor.submit(submit);
            start.countDown();
            assertEquals(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        } finally { executor.shutdownNow(); }
        assertEquals(1, count("project_cost_ledger"));
        assertMoney("400.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
    }

    @Test void tenantIsolationAndCompanyBoundaryAreEnforced() {
        ProjectCostLedgerPostReqDTO first = fact("repair_labor", "labor", "400.00");
        Long firstId = posting.post(first);
        TenantContextHolder.setTenantId(TENANT + 1);
        assertThrows(ServiceException.class, () -> posting.post(first));
        seedProject(PROJECT + 1, TENANT + 1);
        ProjectCostLedgerPostReqDTO other = fact("repair_labor", "labor", "300.00");
        other.setProjectId(PROJECT + 1);
        Long otherId = posting.post(other);
        assertNotEquals(firstId, otherId);
        assertThrows(ServiceException.class, () -> revisions.revise(revision(firstId, "foreign", "400.00", "500.00")));
        other.setProjectId(null);
        assertThrows(ServiceException.class, () -> posting.post(other));
        assertMoney("400.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
        assertMoney("300.00", "SELECT total_cost_amount FROM project_base WHERE id=" + (PROJECT + 1));
    }

    private void seedProject(long id, long tenant) {
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,received_amount,"
                + "total_cost_amount,profit_amount,tenant_id) VALUES(?,?,?,?,?,1000,0,1000,?)",
                id, "PH2-001-" + id, "成本基础专用测试", "repair", "completed", tenant);
    }

    @Test void batchRefreshUpdatesEachCompletedProjectOnce() {
        seedProject(PROJECT + 1, TENANT);
        insertMaterialCost(PROJECT, "720.00");
        insertMaterialCost(PROJECT + 1, "300.00");

        stats.recalculateProjectCosts(java.util.Arrays.asList(PROJECT + 1, PROJECT, PROJECT + 1));

        assertMoney("720.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
        assertMoney("300.00", "SELECT total_cost_amount FROM project_base WHERE id=" + (PROJECT + 1));
        assertMoney("980.00", "SELECT SUM(profit_amount) FROM project_base WHERE tenant_id=" + TENANT);
    }

    @Test void laterProjectFailureRollsBackEarlierProjectRefresh() {
        insertMaterialCost(PROJECT, "600.00");

        ServiceException error = assertThrows(ServiceException.class,
                () -> stats.recalculateProjectCosts(java.util.Arrays.asList(PROJECT, PROJECT + 9)));

        assertTrue(error.getMessage().contains("项目成本刷新失败"));
        assertMoney("0.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
        assertMoney("1000.00", "SELECT profit_amount FROM project_base WHERE id=" + PROJECT);
    }

    @Test void historicalMaterialRevisionOnlyAddsTheDifference() {
        insertMaterialCost(PROJECT, "600.00");
        stats.recalculateProjectCosts(java.util.Collections.singletonList(PROJECT));
        Long ledgerId = jdbc.queryForObject("SELECT id FROM project_cost_ledger WHERE tenant_id=? AND project_id=?",
                Long.class, TENANT, PROJECT);

        revisions.revise(revision(ledgerId, "material-price:1", "600.00", "720.00"));
        stats.recalculateProjectCosts(java.util.Arrays.asList(PROJECT, PROJECT));

        assertMoney("720.00", "SELECT total_cost_amount FROM project_base WHERE id=" + PROJECT);
        assertMoney("280.00", "SELECT profit_amount FROM project_base WHERE id=" + PROJECT);
        assertMoney("720.00", "SELECT SUM(amount) FROM project_cost_ledger WHERE tenant_id=" + TENANT
                + " AND occur_date >= '2026-07-01' AND occur_date < '2026-08-01'");
        assertEquals(1, count("project_cost_ledger"));
        assertEquals(1, count("project_cost_revision"));
        assertMoney("600.00", "SELECT before_amount FROM project_cost_revision WHERE tenant_id=" + TENANT);
    }

    private void insertMaterialCost(long projectId, String amount) {
        jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id)"
                + " VALUES(?,'material_requisition',?,'material',?,'2026-07-15',?)",
                projectId, projectId, new BigDecimal(amount), TENANT);
    }
    private ProjectCostLedgerPostReqDTO fact(String source, String costType, String amount) {
        return ProjectCostLedgerPostReqDTO.builder().projectId(PROJECT).sourceType(source).sourceId(77L)
                .idempotencyKey(source + ":77").costType(costType).amount(new BigDecimal(amount))
                .occurDate(LocalDate.of(2026, 9, 22)).build();
    }
    private ProjectCostRevisionReqDTO revision(Long ledger, String key, String before, String after) {
        return ProjectCostRevisionReqDTO.builder().projectId(PROJECT).ledgerId(ledger).revisionKey(key)
                .expectedAmount(new BigDecimal(before)).amount(new BigDecimal(after)).reason("来源金额更正").build();
    }
    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id=?", Integer.class, TENANT);
    }
    private void assertMoney(String expected, String sql) {
        assertEquals(0, new BigDecimal(expected).compareTo(jdbc.queryForObject(sql, BigDecimal.class)));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean static BeanFactoryPostProcessor tenantBeforeSession() {
            return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("costTenantInterceptor");
        }
        @Bean TenantLineInnerInterceptor costTenantInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0);
            return tenant;
        }
    }
}
