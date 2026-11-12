package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.*;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** PH2-009：宿主独立MySQL验证，只连接明确命名的专用测试库。 */
@Import({ProjectRepairLaborServiceImpl.class, ProjectRepairLaborLockService.class, ProjectCostLedgerPostingServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
        YudaoDataPermissionAutoConfiguration.class, ProjectRepairLaborMySqlIT.Configuration.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13318/ph2_009_repair?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {"DELETE FROM project_operation_log WHERE tenant_id IN (990901,990902)",
        "DELETE FROM project_cost_ledger WHERE tenant_id IN (990901,990902)",
        "DELETE FROM project_repair_labor WHERE tenant_id IN (990901,990902)",
        "DELETE FROM project_acceptance_application WHERE tenant_id IN (990901,990902)",
        "DELETE FROM project_base WHERE tenant_id IN (990901,990902)"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectRepairLaborMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 990901L, PROJECT = 99090101L, USER = 909L;
    @Resource private ProjectRepairLaborService service;
    @Resource private SqlSessionFactory sessions;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean private PermissionCommonApi permissionApi;
    @MockBean private AdminUserApi adminUserApi;
    @MockBean private cn.iocoder.yudao.module.system.api.dept.DeptApi ownerDepts;
    @SpyBean private ProjectStatsServiceImpl stats;
    @SpyBean private ProjectOperationLogServiceImpl audit;
    private JdbcTemplate jdbc;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_009_repair", jdbc.queryForObject("SELECT DATABASE()", String.class));
        context(TENANT, USER);
        when(ownerDepts.getDept(80L)).thenReturn(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(80L).setStatus(0));
        when(adminUserApi.getUser(USER)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(USER).setDeptId(80L).setStatus(0));
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        seed(PROJECT, TENANT, USER, "REPAIR");
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void todayAndFutureAreImmediatelyPostedAndSummedExactly() {
        Long first = service.createLabor(request("first", "100.00", LocalDate.now()), USER, null);
        Long second = service.createLabor(request("second", "200.00", LocalDate.now().plusDays(1)), USER, null);
        assertNotEquals(first, second);
        money("300.00", jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?", BigDecimal.class, PROJECT));
        money("300.00", new BigDecimal(service.getSummary(PROJECT).getTotalAmount().toString()));
        assertFalse(service.getSummary(PROJECT).getLocked());
        assertEquals(2, count("project_repair_labor")); assertEquals(2, count("project_cost_ledger"));
        assertEquals(2, count("project_operation_log"));
        assertEquals("repair_labor:" + second, jdbc.queryForObject("SELECT idempotency_key FROM project_cost_ledger WHERE source_id=?", String.class, second));
        assertEquals(LocalDate.now().plusDays(1), jdbc.queryForObject("SELECT occur_date FROM project_cost_ledger WHERE source_id=?", java.sql.Date.class, second).toLocalDate());
        ProjectRepairLaborPageReqVO page = new ProjectRepairLaborPageReqVO(); page.setProjectId(PROJECT);
        assertEquals(2L, service.getPage(page).getTotal());
    }

    @Test void persistedRetrySurvivesLockButChangedPayloadAndNewChargeAreRejected() {
        ProjectRepairLaborCreateReqVO request = request("retry", "100", LocalDate.now());
        Long first = service.createLabor(request, USER, null);
        jdbc.update("INSERT INTO project_acceptance_application(acceptance_no,project_id,process_task_id,acceptance_type,applicant_user_id,apply_time,status,batch_qty,tenant_id) VALUES(?,?,123, 'initial',?,NOW(),'submitted',1,?)", "PH2-009-LOCK", PROJECT, USER, TENANT);
        assertTrue(service.getSummary(PROJECT).getLocked());
        assertEquals(first, service.createLabor(request, USER, null));
        assertThrows(ServiceException.class, () -> service.createLabor(request("retry", "101", LocalDate.now()), USER, null));
        assertThrows(ServiceException.class, () -> service.createLabor(request("new", "1", LocalDate.now()), USER, null));
        assertEquals(1, count("project_repair_labor")); assertEquals(1, count("project_cost_ledger"));
    }

    @Test void concurrentRetryCreatesOneRecordLedgerAndAudit() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Long> submit = () -> {
            context(TENANT, USER);
            try { assertTrue(start.await(10, TimeUnit.SECONDS)); return service.createLabor(request("concurrent", "123.45", LocalDate.now()), USER, null); }
            finally { clear(); }
        };
        try {
            Future<Long> first = executor.submit(submit), second = executor.submit(submit); start.countDown();
            assertEquals(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        } finally { executor.shutdownNow(); }
        assertEquals(1, count("project_repair_labor")); assertEquals(1, count("project_cost_ledger")); assertEquals(1, count("project_operation_log"));
        money("123.45", jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?", BigDecimal.class, PROJECT));
    }

    @Test void historicalDraftDoesNotLockUntilItIsSubmitted() {
        jdbc.update("INSERT INTO project_acceptance_application(acceptance_no,project_id,acceptance_type,applicant_user_id,apply_time,status,batch_qty,tenant_id) VALUES(?,?,'initial',?,NOW(),'draft',1,?)", "PH2-009-DRAFT", PROJECT, USER, TENANT);
        assertFalse(service.getSummary(PROJECT).getLocked());
        service.createLabor(request("draft-charge", "10", LocalDate.now()), USER, null);
        jdbc.update("UPDATE project_acceptance_application SET status='submitted' WHERE tenant_id=?", TENANT);
        assertTrue(service.getSummary(PROJECT).getLocked());
        assertThrows(ServiceException.class, () -> service.createLabor(request("after-submit", "1", LocalDate.now()), USER, null));
        assertEquals(1, count("project_repair_labor"));
    }

    @Test void pastDatePrecisionAndProcessingProjectAreRejectedWithoutWrites() {
        assertThrows(ServiceException.class, () -> service.createLabor(request("past", "1", LocalDate.now().minusDays(1)), USER, null));
        assertThrows(ServiceException.class, () -> service.createLabor(request("precision", "1.001", LocalDate.now()), USER, null));
        assertThrows(ServiceException.class, () -> service.createLabor(request("negative", "-1", LocalDate.now()), USER, null));
        jdbc.update("UPDATE project_base SET project_type='PROCESS' WHERE id=?", PROJECT);
        assertThrows(ServiceException.class, () -> service.createLabor(request("processing", "1", LocalDate.now()), USER, null));
        assertEquals(0, count("project_repair_labor")); assertEquals(0, count("project_cost_ledger"));
    }

    @Test void projectDataPermissionAndTenantAreEnforcedForReadAndWrite() {
        context(TENANT, USER + 1);
        assertThrows(ServiceException.class, () -> service.createLabor(request("hidden", "1", LocalDate.now()), USER + 1, null));
        assertThrows(ServiceException.class, () -> service.getSummary(PROJECT));
        context(TENANT + 1, USER);
        assertThrows(ServiceException.class, () -> service.createLabor(request("foreign", "1", LocalDate.now()), USER, null));
        ProjectRepairLaborPageReqVO page = new ProjectRepairLaborPageReqVO(); page.setProjectId(PROJECT);
        assertThrows(ServiceException.class, () -> service.getPage(page));
        assertEquals(0, count("project_repair_labor"));
    }

    @Test void costRefreshFailureRollsBackNewRecordAndLedger() {
        doThrow(new IllegalStateException("测试注入：汇总写入失败")).when(stats).recalculateProjectCost(PROJECT);
        assertThrows(ServiceException.class, () -> service.createLabor(request("rollback-cost", "100", LocalDate.now()), USER, null));
        assertEquals(0, count("project_repair_labor")); assertEquals(0, count("project_cost_ledger")); assertEquals(0, count("project_operation_log"));
        money("0", jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?", BigDecimal.class, PROJECT));
    }

    @Test void auditFailureRollsBackFactLedgerAndProjectTotal() {
        doThrow(new IllegalStateException("测试注入：审计写入失败")).when(audit).createOperationLog(any());
        assertThrows(ServiceException.class, () -> service.createLabor(request("rollback-audit", "100", LocalDate.now()), USER, null));
        assertEquals(0, count("project_repair_labor")); assertEquals(0, count("project_cost_ledger"));
        money("0", jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?", BigDecimal.class, PROJECT));
    }

    private ProjectRepairLaborCreateReqVO request(String key, String amount, LocalDate date) {
        ProjectRepairLaborCreateReqVO req = new ProjectRepairLaborCreateReqVO(); req.setProjectId(PROJECT); req.setRequestId(key);
        req.setOwnerDeptId(80L); req.setOwnerUserId(USER);
        req.setAmount(new BigDecimal(amount)); req.setFeeDate(date); return req;
    }
    private void seed(long id, long tenant, long user, String type) {
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,product_qty,tenant_id) VALUES(?,?,'维修普通工费测试',?,'producing',?,10,?)", id, "PH2-009-" + id, type, user, tenant);
    }
    private int count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id=" + TENANT, Integer.class); }
    private void money(String expected, BigDecimal actual) { assertEquals(0, new BigDecimal(expected).compareTo(actual)); }
    private void context(long tenant, long user) {
        TenantContextHolder.setTenantId(tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()), null, Collections.emptyList()));
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession() { return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("laborInterceptors"); }
        @Bean DeptDataPermissionRule deptRule(PermissionCommonApi api) {
            DeptDataPermissionRule rule = new DeptDataPermissionRule(api); rule.addUserColumn("project_base", "owner_user_id"); rule.addDeptColumn("project_base", "owner_dept_id"); return rule;
        }
        @Bean TenantLineInnerInterceptor laborInterceptors(MybatisPlusInterceptor interceptors, DataPermissionRuleHandler handler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors, tenant, 0); MyBatisUtils.addInterceptor(interceptors, new DataPermissionInterceptor(handler), 1); return tenant;
        }
    }
}
