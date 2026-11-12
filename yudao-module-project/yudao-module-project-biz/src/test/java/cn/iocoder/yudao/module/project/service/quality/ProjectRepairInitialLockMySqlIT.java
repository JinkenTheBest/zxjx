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
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.ProjectRepairLaborCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.labor.*;
import cn.iocoder.yudao.module.project.service.lifecycle.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.*;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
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

/** 真实申请资格、容量、工费、成本入账/汇总、生命周期和审计；返工等未调用边界使用 mock。 */
@Import({ProjectAcceptanceApplicationServiceImpl.class, ProjectProcessingInitialApplicationService.class,
        ProjectAcceptanceApplicationCapacityService.class, ProjectAcceptanceServiceImpl.class,
        ProjectAcceptanceCapacityQueryServiceImpl.class, ProjectBaseServiceImpl.class,
        ProjectRepairLaborServiceImpl.class, ProjectCostLedgerPostingServiceImpl.class, ProjectStatsServiceImpl.class,
        ProjectLifecycleServiceImpl.class, ProjectLifecycleTransitionPolicy.class, ProjectOperationLogServiceImpl.class,
        ProjectRepairInitialSubmissionService.class, ProjectRepairLaborLockService.class,
        ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class,
        ProjectRepairInitialLockMySqlIT.TenantConfiguration.class})
class ProjectRepairInitialLockMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 922024L;
    @Resource private ProjectAcceptanceApplicationService applications;
    @Resource private ProjectRepairLaborService labor;
    @Resource private ProjectBaseMapper projects;
    @Resource private ProjectAcceptanceApplicationMapper applicationMapper;
    @Resource private javax.sql.DataSource dataSource;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private TenantLineInnerInterceptor tenantInterceptor;
    @Resource private MybatisPlusInterceptor mybatisInterceptor;
    @SpyBean private ProjectOperationLogMapper logs;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean private ProjectReworkService rework;
    @MockBean private ProjectAcceptanceProgressService acceptanceProgress;
    @MockBean private ProjectFulfillmentProgressService fulfillment;
    @MockBean private ProjectCustomIndexService customIndex;
    @MockBean private ProjectCustomerAssociationService customers;
    @MockBean private ProjectReferenceGuardService references;
    @MockBean private AdminUserApi users;
    @MockBean private cn.iocoder.yudao.module.system.api.dept.DeptApi ownerDepts;
    @MockBean private PermissionCommonApi permissionApi;
    private JdbcTemplate jdbc;
    private Long projectId;

    @BeforeAll static void isolated() {
        assertEquals("true", System.getenv("PH2_ACCEPTANCE_ISOLATED_DB"));
        assertEquals("zxjx-ph2-022-mysql-20260924", System.getenv("PH2_ACCEPTANCE_CONTAINER"));
    }
    @BeforeEach void prepare() {
        when(ownerDepts.getDept(40L)).thenReturn(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(40L).setStatus(0));
        when(users.getUser(30L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(30L).setDeptId(40L).setStatus(0));
        TenantContextHolder.setTenantId(TENANT);
        jdbc = new JdbcTemplate(dataSource);
        assertSame(tenantInterceptor, mybatisInterceptor.getInterceptors().get(0));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("project_repair_labor"));
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("PH2-022-" + UUID.randomUUID())
                .projectName("首批普通工费锁事务").projectType("REPAIR").productQty(new BigDecimal("100"))
                .status("producing").acceptanceStatus("pending").ownerUserId(99L).ownerDeptId(40L)
                .totalCostAmount(BigDecimal.ZERO).receivedAmount(BigDecimal.ZERO).build();
        projects.insert(project); projectId = project.getId();
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void firstTenOfHundredImmediatelyLocksAllOrdinaryLaborBeforeInspection() {
        Long id = initial("first", "10");
        assertEquals("pending_acceptance", projects.selectById(projectId).getStatus());
        assertEquals("submitted", applicationMapper.selectById(id).getStatus());
        assertTrue(labor.getSummary(projectId).getLocked());
        assertTrue(assertThrows(ServiceException.class, () -> fee("late")).getMessage().contains("全部普通工费已锁定"));
        assertEquals(0, count("project_repair_labor"));
        assertEquals(0, count("project_cost_ledger"));
        assertEquals(1, transitionCount());
        verifyNoInteractions(rework, acceptanceProgress, fulfillment);
    }

    @Test void draftDoesNotLockUntilSubmittedAndSubmissionWritesApplyTime() {
        Long id = draft("initial");
        assertFalse(labor.getSummary(projectId).getLocked());
        fee("before");
        applications.submitApplication(30L, id);
        assertTrue(applicationMapper.selectById(id).getApplyTime().isAfter(LocalDateTime.now().minusDays(1)));
        assertEquals("pending_acceptance", projects.selectById(projectId).getStatus());
        assertTrue(labor.getSummary(projectId).getLocked());
        applications.submitApplication(30L, id);
        assertEquals(1, transitionCount());
        assertEquals(1, count("project_repair_labor"));
        assertEquals(1, count("project_cost_ledger"));
    }

    @Test void laterBatchesAndRetriesDoNotRepeatTransitionOrUnlock() {
        Long first = initial("first", "10");
        initial("second", "20");
        assertEquals(first, initial("first", "10"));
        assertEquals(2, count("project_acceptance_application"));
        assertEquals(1, transitionCount());
        assertThrows(ServiceException.class, () -> fee("late"));
    }

    @Test void reinspectionDraftSubmissionDoesNotLockAnUnstartedInitialOrAdvanceProject() {
        applications.submitApplication(30L, draft("reinspection"));
        assertEquals("producing", projects.selectById(projectId).getStatus());
        assertFalse(labor.getSummary(projectId).getLocked());
        fee("allowed");
    }

    @Test void persistedCanceledAndUnqualifiedFactsRemainLockedWithoutClaimingWholeReworkFlow() {
        Long first = initial("first", "10");
        applicationMapper.updateById(ProjectAcceptanceApplicationDO.builder().id(first).status("canceled").build());
        assertThrows(ServiceException.class, () -> fee("canceled"));
        applicationMapper.updateById(ProjectAcceptanceApplicationDO.builder().id(first).status("rework_pending")
                .result("unqualified").unqualifiedQty(new BigDecimal("10")).build());
        applications.submitApplication(30L, draft("reinspection"));
        assertTrue(labor.getSummary(projectId).getLocked());
        assertThrows(ServiceException.class, () -> fee("unqualified"));
        assertEquals(1, transitionCount());
    }

    @Test void applicationAuditFailureRollsBackProjectApplicationAndAllAuditThenLaborStillAllowed() {
        failAudit("acceptance_application_create");
        assertThrows(ServiceException.class, () -> initial("failed", "10"));
        assertEquals("producing", projects.selectById(projectId).getStatus());
        assertEquals(0, count("project_acceptance_application"));
        assertEquals(0, count("project_operation_log"));
        assertFalse(labor.getSummary(projectId).getLocked());
        fee("after-failure");
        assertEquals(new BigDecimal("100.00"), projects.selectById(projectId).getTotalCostAmount());
    }

    @Test void draftAuditFailureRollsBackStatusTimestampAndProject() {
        Long id = draft("initial");
        failAudit("acceptance_application_submit");
        assertThrows(ServiceException.class, () -> applications.submitApplication(30L, id));
        assertEquals("draft", applicationMapper.selectById(id).getStatus());
        assertTrue(applicationMapper.selectById(id).getApplyTime().isBefore(LocalDateTime.now().minusDays(1)));
        assertEquals("producing", projects.selectById(projectId).getStatus());
        assertEquals(0, count("project_operation_log"));
        assertFalse(labor.getSummary(projectId).getLocked());
    }

    @Test void initialCommitsFirstAndEarlierRepeatableReadLaborSnapshotCannotMissLock() throws Exception {
        orderedRace(true, () -> initial("first", "10"), () -> {
            assertTrue(assertThrows(ServiceException.class, () -> fee("late")).getMessage()
                    .contains("全部普通工费已锁定")); return null;
        });
        assertEquals(0, count("project_repair_labor"));
        assertEquals(0, count("project_cost_ledger"));
    }

    @Test void laborCommitsFirstAndInitialPreservesRecordedCostAndSummary() throws Exception {
        orderedRace(false, () -> fee("before"), () -> initial("first", "10"));
        assertEquals(1, count("project_repair_labor"));
        assertEquals(1, count("project_cost_ledger"));
        assertEquals(new BigDecimal("100.00"), projects.selectById(projectId).getTotalCostAmount());
        assertEquals(new BigDecimal("100.00"), labor.getSummary(projectId).getTotalAmount());
        assertTrue(labor.getSummary(projectId).getLocked());
    }

    @Test void earlierSnapshotIdempotentLaborRetryReturnsCommittedFactWithoutDoublePosting() throws Exception {
        List<Long> ids = orderedRace(false, () -> fee("same"), () -> fee("same"));
        assertNotNull(ids.get(0));
        assertNotNull(ids.get(1));
        assertEquals(ids.get(0), ids.get(1));
        assertEquals(1, count("project_repair_labor"));
        assertEquals(1, count("project_cost_ledger"));
        assertEquals(1, count("project_operation_log"));
    }

    @Test void lockDoesNotCrossTenantAndSubmittedDraftOwnerStillRequired() {
        Long id = draft("initial");
        assertThrows(ServiceException.class, () -> applications.submitApplication(31L, id));
        assertFalse(labor.getSummary(projectId).getLocked());
        ProjectAcceptanceApplicationDO foreign = ProjectAcceptanceApplicationDO.builder().projectId(projectId)
                .acceptanceNo("foreign-" + UUID.randomUUID()).batchQty(BigDecimal.TEN).acceptanceType("initial")
                .status("submitted").applyTime(LocalDateTime.now()).applicantUserId(30L).roundNo(1).build();
        TenantContextHolder.setTenantId(TENANT + 1); applicationMapper.insert(foreign);
        TenantContextHolder.setTenantId(TENANT);
        assertFalse(labor.getSummary(projectId).getLocked());
        fee("tenant");
    }

    @Test void realInitialAndDraftEntriesPreserveOwnerScopeAndTenantBoundaries() {
        Long id = draft("initial");
        when(permissionApi.getDeptDataPermission(30L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setSelf(true).setDeptIds(Collections.emptySet()));
        LoginUser user = new LoginUser().setId(30L).setUserType(UserTypeEnum.ADMIN.getValue());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);
            assertNull(projects.selectById(projectId), "真实项目数据权限必须拒绝非负责人");
            assertNull(applicationMapper.selectById(id), "原申请资源仍沿项目负责人范围过滤");
            assertThrows(ServiceException.class, () -> applications.submitApplication(30L, id));
            assertThrows(ServiceException.class, () -> initial("not-owner", "10"));
            assertEquals("producing", projects.selectByIdForApplication(projectId).getStatus());
            assertThrows(ServiceException.class, () -> fee("no-fee-permission"));
            // 调整隔离测试项目归属，随后两个真实服务入口均使用同一真实权限拦截器。
            jdbc.update("UPDATE project_base SET owner_user_id=30 WHERE id=?", projectId);
            Long created = initial("owner", "10");
            applications.submitApplication(30L, id);
            assertEquals("pending_acceptance", projects.selectById(projectId).getStatus());
            assertEquals("submitted", applicationMapper.selectById(created).getStatus());
            assertEquals("submitted", applicationMapper.selectById(id).getStatus());
            assertEquals(1, transitionCount());
            assertTrue(labor.getSummary(projectId).getLocked());
            TenantContextHolder.setTenantId(TENANT + 1);
            assertThrows(ServiceException.class, () -> initial("other-tenant", "10"));
        } finally { TenantContextHolder.setTenantId(TENANT); }
    }

    private List<Long> orderedRace(boolean expectRejectedSecond, Callable<Long> first, Callable<Long> second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch snapshot = new CountDownLatch(1), locked = new CountDownLatch(1), attempting = new CountDownLatch(1);
        try {
            Future<Long> waiting = pool.submit(() -> {
                TenantContextHolder.setTenantId(TENANT);
                try { return new TransactionTemplate(transactionManager).execute(status -> {
                    assertEquals("REPEATABLE-READ", jdbc.queryForObject("SELECT @@transaction_isolation", String.class));
                    projects.selectById(projectId); snapshot.countDown(); await(locked); attempting.countDown();
                    try { return second.call(); } catch (RuntimeException e) { throw e; }
                    catch (Exception e) { throw new IllegalStateException(e); }
                }); } catch (org.springframework.transaction.UnexpectedRollbackException expected) {
                    // A rejected nested service marks the outer transaction rollback-only.
                    if (!expectRejectedSecond) throw expected;
                    return null;
                } finally { TenantContextHolder.clear(); }
            });
            Future<Long> leading = pool.submit(() -> {
                TenantContextHolder.setTenantId(TENANT);
                try { return new TransactionTemplate(transactionManager).execute(status -> {
                    await(snapshot); projects.selectByIdForUpdate(projectId); locked.countDown(); await(attempting);
                    try { return first.call(); } catch (RuntimeException e) { throw e; }
                    catch (Exception e) { throw new IllegalStateException(e); }
                }); } finally { TenantContextHolder.clear(); }
            });
            return Arrays.asList(leading.get(25, TimeUnit.SECONDS), waiting.get(25, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS)); }
    }
    private void await(CountDownLatch latch) {
        try { assertTrue(latch.await(10, TimeUnit.SECONDS)); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
    }
    private void failAudit(String action) {
        doThrow(new IllegalStateException("模拟审计写入失败")).when(logs)
                .insert(argThat((ProjectOperationLogDO row) -> row != null && action.equals(row.getActionType())));
    }
    private Long initial(String key, String qty) {
        ProjectAcceptanceApplicationCreateReqVO request = new ProjectAcceptanceApplicationCreateReqVO();
        request.setProjectId(projectId); request.setRequestId(key + projectId); request.setBatchQty(new BigDecimal(qty));
        return applications.createApplication(30L, request);
    }
    private Long fee(String key) {
        ProjectRepairLaborCreateReqVO request = new ProjectRepairLaborCreateReqVO();
        request.setProjectId(projectId); request.setRequestId(key); request.setAmount(new BigDecimal("100"));
        request.setOwnerDeptId(40L); request.setOwnerUserId(30L);
        request.setFeeDate(LocalDate.now()); return labor.createLabor(request, 30L, 40L);
    }
    private Long draft(String type) {
        ProjectAcceptanceApplicationDO row = ProjectAcceptanceApplicationDO.builder().projectId(projectId)
                .acceptanceNo("draft-" + UUID.randomUUID()).batchQty(BigDecimal.TEN).acceptanceType(type)
                .status("draft").applyTime(LocalDateTime.now().minusDays(2)).applicantUserId(30L).roundNo(1).build();
        applicationMapper.insert(row); return row.getId();
    }
    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE project_id=? AND tenant_id=?",
                Integer.class, projectId, TENANT);
    }
    private int transitionCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE project_id=? AND action_type='repair_initial_submit'",
                Integer.class, projectId);
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor,
                                                                   DataPermissionRuleHandler permissionHandler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0); return tenant;
        }
    }
}
