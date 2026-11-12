package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.config.*;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostRevisionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 真返工完成、更正、台账、修订审计、汇总及事务；仅索引/履约边界和权限远端数据使用mock。 */
@Import({org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
        cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration.class,
        ProjectReworkServiceImpl.class, ProjectReworkCostRevisionService.class,
        ProjectCostLedgerServiceImpl.class, ProjectCostRevisionServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
        ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class, ProjectReworkCostMySqlIT.TenantConfiguration.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13330/ph2_024_rework_labor?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {
        "DELETE FROM project_cost_revision WHERE tenant_id=923023 AND ledger_id IN (SELECT id FROM project_cost_ledger WHERE tenant_id=923023)",
        "DELETE FROM project_operation_log WHERE tenant_id=923023",
        "DELETE FROM project_cost_ledger WHERE tenant_id=923023",
        "DELETE FROM project_rework_record WHERE tenant_id=923023",
        "DELETE FROM project_base WHERE tenant_id=923023"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectReworkCostMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 923023L;
    @Resource private ProjectReworkService reworks;
    @Resource private ProjectReworkCostRevisionService service;
    @Resource private ProjectBaseMapper projects;
    @SpyBean private ProjectReworkRecordMapper records;
    @SpyBean private ProjectCostRevisionMapper audits;
    @SpyBean private ProjectOperationLogMapper operationLogs;
    @SpyBean private ProjectStatsServiceImpl stats;
    @Resource private javax.sql.DataSource dataSource;
    @Resource private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private TenantLineInnerInterceptor tenantInterceptor;
    @Resource private MybatisPlusInterceptor mybatisInterceptor;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean private ProjectCustomIndexService customIndex;
    @MockBean private ProjectFulfillmentProgressService fulfillment;
    @MockBean private PermissionCommonApi permissionApi;
    private JdbcTemplate jdbc;
    private Long projectId;
    private Long reworkId;
    private final LocalDate initialDate = LocalDate.now().plusDays(2);

    @BeforeAll static void isolated() {
        assertEquals("true", System.getenv("PH2_REWORK_ISOLATED_DB"));
        assertEquals("ph2-024-rework-labor-mysql", System.getenv("PH2_REWORK_CONTAINER"));
    }
    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(TENANT); jdbc = new JdbcTemplate(dataSource);
        com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(objectMapper);
        assertSame(tenantInterceptor, mybatisInterceptor.getInterceptors().get(0));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("project_rework_record"));
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("PH2-023-" + UUID.randomUUID())
                .projectName("返工工费事务").projectType("REPAIR").status("producing")
                .ownerUserId(99L).ownerDeptId(40L).totalCostAmount(BigDecimal.ZERO)
                .receivedAmount(new BigDecimal("1000")).build();
        projects.insert(project); projectId = project.getId();
        ProjectReworkRecordDO record = ProjectReworkRecordDO.builder().projectId(projectId)
                .reworkNo("RW-" + UUID.randomUUID()).roundNo(1).status("rectifying")
                .startTime(LocalDateTime.now()).costAmount(BigDecimal.ZERO).build();
        records.insert(record); reworkId = record.getId();
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void finishOnlyTransitionsAndKeepsPayloadWithoutPostingCosts() {
        ProjectReworkFinishReqVO req = new ProjectReworkFinishReqVO();
        req.setFeeDate(initialDate);
        req.setAttachmentUrls(Arrays.asList("https://example.com/rework.jpg"));
        req.setRemark("  返工整改完成  ");
        req.setCustomData(Collections.singletonMap("confirmed", true));
        reworks.finishRework(reworkId, 99L, req);
        ProjectReworkRecordDO finished = records.selectById(reworkId);
        assertEquals("pending_recheck", finished.getStatus());
        assertNull(finished.getFeeDate());
        assertNotNull(finished.getFinishTime());
        assertEquals(LocalDate.now(), finished.getFinishTime().toLocalDate());
        assertEquals(req.getAttachmentUrls(), finished.getAttachmentUrls());
        assertEquals("返工整改完成", finished.getRemark());
        assertEquals(req.getCustomData(), finished.getCustomData());
        assertEquals(new BigDecimal("0.00"), finished.getCostAmount());
        assertEquals(new BigDecimal("0.00"), projects.selectById(projectId).getTotalCostAmount());
        assertEquals(0, count("project_cost_ledger"));
        assertEquals(1, scalar("SELECT COUNT(*) FROM project_operation_log WHERE project_id=? AND action_type='rework_finish'", Integer.class));
        verify(fulfillment).reconcileAfterRework(projectId, 99L);
    }
    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "200"})
    void finishRejectsEverySuppliedAmountWithoutChangingFacts(String amount) {
        ProjectReworkFinishReqVO req = new ProjectReworkFinishReqVO();
        req.setCostAmount(new BigDecimal(amount)); req.setFeeDate(initialDate);
        ServiceException failure = assertThrows(ServiceException.class, () -> reworks.finishRework(reworkId, 99L, req));
        assertTrue(failure.getMessage().startsWith("返工完成失败："));
        assertTrue(failure.getMessage().contains("逐月上报工费"));
        ProjectReworkRecordDO unchanged = records.selectById(reworkId);
        assertEquals("rectifying", unchanged.getStatus());
        assertNull(unchanged.getFinishTime()); assertNull(unchanged.getFeeDate());
        assertEquals(new BigDecimal("0.00"), unchanged.getCostAmount());
        assertEquals(new BigDecimal("0.00"), projects.selectById(projectId).getTotalCostAmount());
        assertEquals(0, count("project_cost_ledger"));
        assertEquals(0, count("project_operation_log"));
        verifyNoInteractions(fulfillment);
    }
    @Test void nullLoadedAmountDoesNotOverwriteStoredAmountOrCreateZeroCost() {
        jdbc.update("UPDATE project_rework_record SET cost_amount=200 WHERE id=? AND tenant_id=?", reworkId, TENANT);
        // 模拟读取对象金额为空，完成流程仍不得回写数据库中的原金额。
        doAnswer(invocation -> {
            ProjectReworkRecordDO row = (ProjectReworkRecordDO) invocation.callRealMethod();
            row.setCostAmount(null); return row;
        }).when(records).selectByIdForUpdate(reworkId);
        finish(null);
        reset(records);
        ProjectReworkRecordDO finished = records.selectById(reworkId);
        assertEquals("pending_recheck", finished.getStatus());
        assertNotNull(finished.getFinishTime()); assertNull(finished.getFeeDate());
        assertEquals(new BigDecimal("200.00"), finished.getCostAmount());
        assertEquals(0, count("project_cost_ledger"));
        assertEquals(new BigDecimal("0.00"), projects.selectById(projectId).getTotalCostAmount());
        assertEquals(1, scalar("SELECT COUNT(*) FROM project_operation_log WHERE project_id=? AND action_type='rework_finish'", Integer.class));
    }
    @Test void twoHundredToTwoFiftyAddsOnlyFiftyAndDateOnlyCorrectionKeepsAuditAndOldRetryDoesNotOverwrite() {
        seedLegacyFinished(new BigDecimal("200"));
        Long ledgerId = scalar("SELECT id FROM project_cost_ledger WHERE project_id=?", Long.class);
        ProjectReworkCostRevisionReqVO first = req("first", "200", "250", initialDate, initialDate.plusDays(1));
        service.reviseCost(reworkId, 99L, first);
        assertMoney("250.00");
        assertEquals(ledgerId, scalar("SELECT id FROM project_cost_ledger WHERE project_id=?", Long.class));
        service.reviseCost(reworkId, 99L, req("date", "250", "250", initialDate.plusDays(1), initialDate.plusDays(3)));
        service.reviseCost(reworkId, 99L, first);
        assertMoney("250.00"); assertEquals(1, count("project_cost_ledger"));
        assertEquals(initialDate.plusDays(3), records.selectById(reworkId).getFeeDate());
        List<Map<String,Object>> history = jdbc.queryForList("SELECT before_amount,after_amount,before_occur_date,after_occur_date FROM project_cost_revision WHERE ledger_id=? ORDER BY id", ledgerId);
        assertEquals(2, history.size());
        assertEquals(2, correctionLogCount());
        assertEquals(new BigDecimal("200.00"), history.get(0).get("before_amount"));
        assertEquals(new BigDecimal("250.00"), history.get(0).get("after_amount"));
        assertEquals(java.sql.Date.valueOf(initialDate), history.get(0).get("before_occur_date"));
        assertEquals(java.sql.Date.valueOf(initialDate.plusDays(3)), history.get(1).get("after_occur_date"));
        verify(fulfillment, never()).reconcileAfterRework(anyLong(), anyLong());
    }
    @Test void staleAmountDateAndSameKeyDifferentPayloadCannotOverwrite() {
        seedLegacyFinished(new BigDecimal("200"));
        service.reviseCost(reworkId, 99L, req("first", "200", "250", initialDate, initialDate));
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("second", "200", "300", initialDate, initialDate)));
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("third", "250", "300", initialDate.plusDays(1), initialDate)));
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("first", "200", "260", initialDate, initialDate)));
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("first", "200", "250", initialDate, initialDate.plusDays(1))));
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("past", "250", "260", initialDate, LocalDate.now().minusDays(1))));
        assertMoney("250.00"); assertEquals(1, auditCount());
    }
    @Test void correctionDoesNotRepeatOriginalProcessMaterialOrOutsourcingCosts() {
        for (String[] other : new String[][]{{"process_initial_labor","labor","100"},
                {"material_requisition","material","40"},{"outsourcing_reconciliation","outsourcing","60"}}) {
            jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(?,?,?,?,?,?,?)",
                    projectId, other[0], reworkId, other[1], other[2], java.sql.Date.valueOf(initialDate), TENANT);
        }
        seedLegacyFinished(new BigDecimal("200"));
        assertEquals(new BigDecimal("400.00"), projects.selectById(projectId).getTotalCostAmount());
        service.reviseCost(reworkId, 99L, req("only-rework", "200", "250", initialDate, initialDate));
        assertEquals(new BigDecimal("450.00"), projects.selectById(projectId).getTotalCostAmount());
        assertEquals(4, count("project_cost_ledger"));
        assertEquals(new BigDecimal("200.00"), scalar("SELECT SUM(amount) FROM project_cost_ledger WHERE project_id=? AND source_type<>'rework_record'", BigDecimal.class));
    }
    @Test void allThreeCompletedStatesAllowCorrectionAndUnfinishedOrHistoricalRecordsFailExplicitly() {
        seedLegacyFinished(new BigDecimal("200"));
        for (String state : Arrays.asList("pending_recheck", "recheck_qualified", "recheck_unqualified")) {
            jdbc.update("UPDATE project_rework_record SET status=? WHERE id=?", state, reworkId);
            service.reviseCost(reworkId, 99L, req(state, "200", "200", initialDate, initialDate));
            assertEquals(state, records.selectById(reworkId).getStatus());
        }
        jdbc.update("UPDATE project_rework_record SET status='rectifying' WHERE id=?", reworkId);
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("unfinished", "200", "250", initialDate, initialDate)));
        jdbc.update("UPDATE project_rework_record SET status='pending_recheck',fee_date=NULL WHERE id=?", reworkId);
        assertTrue(assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("old", "200", "250", initialDate, initialDate))).getMessage().contains("历史"));
    }
    @Test void auditFailureRollsBackEveryFact() {
        seedLegacyFinished(new BigDecimal("200"));
        doThrow(new IllegalStateException("测试注入审计失败")).when(audits).insert(any(ProjectCostRevisionDO.class));
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("fail", "200", "250", initialDate, initialDate.plusDays(1))));
        assertMoney("200.00"); assertEquals(0, auditCount()); assertEquals(initialDate, records.selectById(reworkId).getFeeDate());
    }
    @Test void sourceWriteFailureAfterRevisionRollsBackLedgerAuditAndSummary() {
        seedLegacyFinished(new BigDecimal("200"));
        doReturn(0).when(records).updateById(any(ProjectReworkRecordDO.class));
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("fail-source", "200", "250", initialDate, initialDate.plusDays(1))));
        assertMoney("200.00"); assertEquals(0, auditCount()); assertEquals(initialDate, records.selectById(reworkId).getFeeDate());
    }
    @Test void originalOperationAuditFailureRollsBackSourceLedgerRevisionAndSummary() {
        seedLegacyFinished(new BigDecimal("200"));
        doThrow(new IllegalStateException("测试注入操作记录失败")).when(operationLogs)
                .insert(argThat((ProjectOperationLogDO row) -> row != null && "rework_cost_revision".equals(row.getActionType())));
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 99L, req("fail-log", "200", "250", initialDate, initialDate.plusDays(1))));
        assertMoney("200.00"); assertEquals(0, auditCount()); assertEquals(0, correctionLogCount());
        assertEquals(initialDate, records.selectById(reworkId).getFeeDate());
    }
    @Test void realTenantAndProjectDataScopeRejectForeignCaller() {
        seedLegacyFinished(new BigDecimal("200"));
        TenantContextHolder.setTenantId(TENANT + 1);
        assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 30L, req("tenant", "200", "250", initialDate, initialDate)));
        TenantContextHolder.setTenantId(TENANT);
        when(permissionApi.getDeptDataPermission(30L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setSelf(true).setDeptIds(Collections.emptySet()));
        LoginUser user = new LoginUser().setId(30L).setUserType(UserTypeEnum.ADMIN.getValue());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);
            assertNull(records.selectById(reworkId));
            assertThrows(ServiceException.class, () -> service.reviseCost(reworkId, 30L, req("scope", "200", "250", initialDate, initialDate)));
            jdbc.update("UPDATE project_base SET owner_user_id=30 WHERE id=?", projectId);
            service.reviseCost(reworkId, 30L, req("owner", "200", "250", initialDate, initialDate));
        }
        assertMoney("250.00"); assertEquals(1, auditCount());
    }
    @Test void concurrentSameRequestConvergesDespiteEarlierRepeatableReadSnapshot() throws Exception {
        seedLegacyFinished(new BigDecimal("200"));
        ProjectReworkCostRevisionReqVO request = req("race", "200", "250", initialDate, initialDate.plusDays(1));
        race(request, request, 2); assertMoney("250.00"); assertEquals(1, auditCount());
    }
    @Test void concurrentDifferentRequestsFromSameOriginalValueHaveOneWinner() throws Exception {
        seedLegacyFinished(new BigDecimal("200"));
        race(req("race-a", "200", "250", initialDate, initialDate), req("race-b", "200", "300", initialDate, initialDate), 1);
        assertEquals(1, auditCount()); assertEquals(1, count("project_cost_ledger"));
        BigDecimal total = projects.selectById(projectId).getTotalCostAmount();
        assertTrue(total.compareTo(new BigDecimal("250")) == 0 || total.compareTo(new BigDecimal("300")) == 0);
        assertEquals(total, records.selectById(reworkId).getCostAmount());
    }
    @Test void concurrentDifferentReworksWithEarlierSnapshotsKeepWholeProjectTotalCurrent() throws Exception {
        seedLegacyFinished(new BigDecimal("200"));
        ProjectReworkRecordDO other = ProjectReworkRecordDO.builder().projectId(projectId)
                .reworkNo("RW-" + UUID.randomUUID()).roundNo(1).status("rectifying")
                .costAmount(BigDecimal.ZERO).build(); records.insert(other);
        seedLegacyFinished(other.getId(), new BigDecimal("200"));
        ExecutorService pool = Executors.newFixedThreadPool(2); CountDownLatch snapshots = new CountDownLatch(2);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Long id : Arrays.asList(reworkId, other.getId())) futures.add(pool.submit(() -> {
                TenantContextHolder.setTenantId(TENANT);
                try { new TransactionTemplate(transactionManager).execute(status -> {
                    records.selectById(id); snapshots.countDown();
                    try { assertTrue(snapshots.await(10, TimeUnit.SECONDS)); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                    service.reviseCost(id, 99L, req("different-reworks", "200", "250", initialDate, initialDate));
                    return null;
                }); } finally { TenantContextHolder.clear(); }
            }));
            for (Future<?> result : futures) result.get(30, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS)); }
        assertEquals(new BigDecimal("500.00"), scalar("SELECT SUM(amount) FROM project_cost_ledger WHERE project_id=?", BigDecimal.class));
        assertEquals(new BigDecimal("500.00"), projects.selectById(projectId).getTotalCostAmount());
    }

    private void race(ProjectReworkCostRevisionReqVO a, ProjectReworkCostRevisionReqVO b, int successes) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2); CountDownLatch snapshots = new CountDownLatch(2);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (ProjectReworkCostRevisionReqVO req : Arrays.asList(a,b)) futures.add(pool.submit(() -> {
                TenantContextHolder.setTenantId(TENANT);
                try { return new TransactionTemplate(transactionManager).execute(status -> {
                    records.selectById(reworkId); snapshots.countDown();
                    try { assertTrue(snapshots.await(10, TimeUnit.SECONDS)); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                    service.reviseCost(reworkId, 99L, req); return true;
                }); } catch (ServiceException expected) { return false; }
                finally { TenantContextHolder.clear(); }
            }));
            int succeeded = 0; for (Future<Boolean> f : futures) if (f.get(30, TimeUnit.SECONDS)) succeeded++;
            assertEquals(successes, succeeded);
        } finally { pool.shutdownNow(); assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS)); }
    }
    private void seedLegacyFinished(BigDecimal amount) {
        seedLegacyFinished(reworkId, amount);
    }
    private void seedLegacyFinished(Long id, BigDecimal amount) {
        assertEquals(1, jdbc.update("UPDATE project_rework_record SET status='pending_recheck',cost_amount=?,fee_date=?,finish_time=? WHERE id=? AND tenant_id=?",
                amount, java.sql.Date.valueOf(initialDate), java.sql.Timestamp.valueOf(LocalDateTime.now()), id, TENANT));
        assertEquals(1, jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(?,'rework_record',?,'labor',?,?,?)",
                projectId, id, amount, java.sql.Date.valueOf(initialDate), TENANT));
        stats.recalculateProjectCost(projectId);
    }
    private void finish(BigDecimal amount) {
        ProjectReworkFinishReqVO req = new ProjectReworkFinishReqVO(); req.setCostAmount(amount); req.setFeeDate(initialDate);
        reworks.finishRework(reworkId, 99L, req);
    }
    private ProjectReworkCostRevisionReqVO req(String key, String old, String amount, LocalDate before, LocalDate after) {
        ProjectReworkCostRevisionReqVO req = new ProjectReworkCostRevisionReqVO(); req.setRequestId(key);
        req.setExpectedAmount(new BigDecimal(old)); req.setCostAmount(new BigDecimal(amount));
        req.setExpectedFeeDate(before); req.setFeeDate(after); req.setReason("核实工费"); return req;
    }
    private <T> T scalar(String sql, Class<T> type) { return jdbc.queryForObject(sql, type, projectId); }
    private int count(String table) { return scalar("SELECT COUNT(*) FROM " + table + " WHERE project_id=?", Integer.class); }
    private int auditCount() { return scalar("SELECT COUNT(*) FROM project_cost_revision WHERE ledger_id IN (SELECT id FROM project_cost_ledger WHERE project_id=?)", Integer.class); }
    private int correctionLogCount() { return scalar("SELECT COUNT(*) FROM project_operation_log WHERE project_id=? AND action_type='rework_cost_revision'", Integer.class); }
    private void assertMoney(String expected) {
        assertEquals(new BigDecimal(expected), projects.selectById(projectId).getTotalCostAmount());
        assertEquals(new BigDecimal(expected), scalar("SELECT amount FROM project_cost_ledger WHERE project_id=?", BigDecimal.class));
        assertEquals(new BigDecimal(expected), records.selectById(reworkId).getCostAmount());
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor, DataPermissionRuleHandler handler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0); return tenant;
        }
    }
}
