package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.lifecycle.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.quality.*;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 真实 MySQL、租户拦截器、事务、工序完成、项目生命周期、进度和初验写入；仅非完成分支依赖及故障注入使用 mock。 */
@Import({ProjectProcessTaskServiceImpl.class, ProjectProcessProgressService.class,
        ProjectLifecycleServiceImpl.class, ProjectLifecycleTransitionPolicy.class,
        ProjectAcceptanceApplicationServiceImpl.class, ProjectProcessingInitialApplicationService.class,
        ProjectAcceptanceApplicationCapacityService.class, ProjectOperationLogServiceImpl.class,
        cn.iocoder.yudao.module.project.service.labor.ProjectRepairLaborLockService.class,
        ProjectRepairInitialSubmissionService.class,
        ProjectProcessFinishAcceptanceMySqlIT.TenantConfiguration.class})
class ProjectProcessFinishAcceptanceMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 921024L;
    @Resource private ProjectProcessTaskService service;
    @Resource private ProjectBaseMapper projects;
    @Resource private ProjectProcessTaskMapper tasks;
    @Resource private javax.sql.DataSource dataSource;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private TenantLineInnerInterceptor tenantInterceptor;
    @Resource private MybatisPlusInterceptor mybatisInterceptor;
    @SpyBean private ProjectAcceptanceApplicationMapper applications;
    @SpyBean private ProjectOperationLogMapper logs;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean private ProjectTechnicalPrepareService technical;
    @MockBean private ProjectDispatchHistoryService dispatch;
    @MockBean private ProjectTemplateDispatchService templateDispatch;
    @MockBean private ProjectProcessHandoverService handover;
    @MockBean private ProjectAcceptanceService acceptance;
    @MockBean private ProjectReworkService rework;
    private JdbcTemplate jdbc;
    private Long projectId;
    private ProjectProcessTaskDO task;

    @BeforeAll static void requireIsolatedDatabase() {
        assertEquals("true", System.getenv("PH2_ACCEPTANCE_ISOLATED_DB"));
        assertEquals("zxjx-ph2-021-mysql-20260924", System.getenv("PH2_ACCEPTANCE_CONTAINER"));
    }

    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(TENANT);
        jdbc = new JdbcTemplate(dataSource);
        assertSame(tenantInterceptor, mybatisInterceptor.getInterceptors().get(0));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("project_process_task"));
        jdbc.execute("DELETE FROM project_acceptance_application");
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("PH2-021-" + UUID.randomUUID())
                .projectName("末道初验事务").projectType("PROCESS").productQty(new BigDecimal("100"))
                .status("producing").acceptanceStatus("pending").progressPercent(new BigDecimal("75"))
                .ownerUserId(99L).ownerDeptId(40L).build();
        projects.insert(project);
        projectId = project.getId();
        task = ProjectProcessTaskDO.builder().projectId(projectId).processCode("FINAL").processName("末道")
                .sortNo(1).weightPercent(new BigDecimal("100")).targetQty(new BigDecimal("100"))
                .status("in_progress").progressPercent(new BigDecimal("100"))
                .ownerUserId(30L).ownerDeptId(40L).startTime(LocalDateTime.now().minusHours(1)).build();
        tasks.insert(task);
        assertEquals(TENANT, jdbc.queryForObject("SELECT tenant_id FROM project_process_task WHERE id=?", Long.class, task.getId()).longValue());
    }

    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void fullQuantityAloneDoesNotFinishButClickAtomicallySubmitsWholeInitial() {
        assertEquals("in_progress", tasks.selectById(task.getId()).getStatus());
        assertEquals(0, count("project_acceptance_application"));
        finish();
        ProjectAcceptanceApplicationDO application = onlyApplication();
        assertEquals("initial", application.getAcceptanceType());
        assertEquals("submitted", application.getStatus());
        assertEquals(new BigDecimal("100.0000"), application.getBatchQty());
        assertEquals(task.getId(), application.getProcessTaskId());
        assertEquals(30L, application.getApplicantUserId());
        assertEquals("finished", tasks.selectById(task.getId()).getStatus());
        assertNotNull(tasks.selectById(task.getId()).getFinishTime());
        assertEquals("pending_acceptance", projects.selectById(projectId).getStatus());
        assertEquals(new BigDecimal("100.0000"), projects.selectById(projectId).getProgressPercent());
        assertEquals(3, count("project_operation_log"));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE project_id=? AND operator_user_id=30", Integer.class, projectId));
        verifyNoInteractions(acceptance, rework, handover);
    }

    @Test void completedRetryLocatesOriginalEvenAfterProjectAdvancesWithoutAnotherAudit() {
        finish();
        ProjectAcceptanceApplicationDO original = onlyApplication();
        LocalDateTime finishTime = tasks.selectById(task.getId()).getFinishTime();
        projects.updateById(ProjectBaseDO.builder().id(projectId).status("pending_inbound").build());
        finish();
        assertEquals(original.getId(), onlyApplication().getId());
        assertEquals(finishTime, tasks.selectById(task.getId()).getFinishTime());
        assertEquals("pending_inbound", projects.selectById(projectId).getStatus());
        assertEquals(3, count("project_operation_log"));
    }

    @Test void completedTaskWithoutInitialIsRejectedWithoutRepairingHistoricalData() {
        tasks.updateById(ProjectProcessTaskDO.builder().id(task.getId()).status("finished").build());
        projects.updateById(ProjectBaseDO.builder().id(projectId).status("pending_acceptance").build());
        assertThrows(ServiceException.class, this::finish);
        assertEquals(0, count("project_acceptance_application"));
        assertEquals(0, count("project_operation_log"));
        assertEquals("finished", tasks.selectById(task.getId()).getStatus());
        assertEquals("pending_acceptance", projects.selectById(projectId).getStatus());
    }

    @Test void concurrentFinishWithEarlierRepeatableReadSnapshotCreatesOneApplicationAndAuditSet() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch snapshots = new CountDownLatch(2);
        Callable<Void> finish = () -> {
            TenantContextHolder.setTenantId(TENANT);
            try {
                new TransactionTemplate(transactionManager).execute(status -> {
                    projects.selectById(projectId);
                    snapshots.countDown();
                    try { assertTrue(snapshots.await(10, TimeUnit.SECONDS)); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                    finish(); return null;
                });
                return null;
            } finally { TenantContextHolder.clear(); }
        };
        try {
            Future<Void> first = pool.submit(finish), second = pool.submit(finish);
            first.get(25, TimeUnit.SECONDS); second.get(25, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS)); }
        assertEquals("submitted", onlyApplication().getStatus());
        assertEquals(3, count("project_operation_log"));
    }

    @Test void applicationInsertFailureRollsBackTaskProjectAndLifecycleAudit() {
        doThrow(new IllegalStateException("模拟申请保存失败")).when(applications).insert(any(ProjectAcceptanceApplicationDO.class));
        assertTrue(assertThrows(ServiceException.class, this::finish).getMessage().contains("加工初验发起"));
        verify(applications).insert(any(ProjectAcceptanceApplicationDO.class));
        assertUnchanged();
    }

    @Test void applicationAuditFailureRollsBackApplicationAndAllEarlierWrites() {
        doThrow(new IllegalStateException("模拟初验审计失败")).when(logs).insert(argThat((ProjectOperationLogDO row) ->
                row != null && "acceptance_application_create".equals(row.getActionType())));
        assertTrue(assertThrows(ServiceException.class, this::finish).getMessage().contains("加工初验发起"));
        verify(applications).insert(any(ProjectAcceptanceApplicationDO.class));
        assertUnchanged();
    }

    @Test void finalTaskAuditFailureRollsBackAlreadyCreatedInitial() {
        doThrow(new IllegalStateException("模拟工序审计失败")).when(logs).insert(argThat((ProjectOperationLogDO row) ->
                row != null && "process_task_finish".equals(row.getActionType())));
        assertTrue(assertThrows(ServiceException.class, this::finish).getMessage().contains("工序完成"));
        verify(applications).insert(any(ProjectAcceptanceApplicationDO.class));
        assertUnchanged();
    }

    @Test void mismatchedFrozenQuantityRejectsAndRollsBackCompletion() {
        tasks.updateById(ProjectProcessTaskDO.builder().id(task.getId()).targetQty(new BigDecimal("99")).build());
        assertTrue(assertThrows(ServiceException.class, this::finish).getMessage().contains("冻结末道数量"));
        assertUnchanged();
    }

    @Test void incompleteQuantityCannotCreateInitial() {
        tasks.updateById(ProjectProcessTaskDO.builder().id(task.getId()).progressPercent(new BigDecimal("99")).build());
        assertThrows(ServiceException.class, this::finish);
        assertUnchanged();
    }

    @Test void otherOperatorCannotFinishOrRetryCompletedTask() {
        assertThrows(ServiceException.class, () -> service.finishProcessTask(task.getId(), 31L, Collections.emptyList(), null));
        assertUnchanged();
        finish();
        assertThrows(ServiceException.class, () -> service.finishProcessTask(task.getId(), 31L, Collections.emptyList(), null));
        assertEquals(1, count("project_acceptance_application"));
        assertEquals(3, count("project_operation_log"));
    }

    @Test void nonfinalTaskUsesOriginalHandoverWithoutCreatingInitial() {
        ProjectProcessTaskDO next = ProjectProcessTaskDO.builder().projectId(projectId).processCode("NEXT")
                .processName("下一道").sortNo(2).status("pending").build();
        tasks.insert(next);
        List<String> attachments = Collections.singletonList("https://example.test/handover.jpg");
        service.finishProcessTask(task.getId(), 30L, attachments, "交接");
        verify(handover).submit(task.getId(), 30L, attachments, "交接");
        verifyNoInteractions(applications);
        assertEquals("producing", projects.selectById(projectId).getStatus());
        assertEquals(0, count("project_acceptance_application"));
        assertEquals(1, count("project_operation_log"));
    }

    @Test void finalTaskStillRejectsHandoverAttachments() {
        assertThrows(ServiceException.class, () -> service.finishProcessTask(task.getId(), 30L,
                Collections.singletonList("https://example.test/handover.jpg"), null));
        assertUnchanged();
    }

    private void finish() { service.finishProcessTask(task.getId(), 30L, Collections.emptyList(), "生产完成"); }
    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE project_id=?", Integer.class, projectId);
    }
    private ProjectAcceptanceApplicationDO onlyApplication() {
        assertEquals(1, count("project_acceptance_application"));
        Long id = jdbc.queryForObject("SELECT id FROM project_acceptance_application WHERE project_id=?", Long.class, projectId);
        return applications.selectById(id);
    }
    private void assertUnchanged() {
        ProjectProcessTaskDO current = tasks.selectById(task.getId());
        assertEquals("in_progress", current.getStatus());
        assertNull(current.getFinishTime());
        assertEquals("producing", projects.selectById(projectId).getStatus());
        assertEquals(new BigDecimal("75.0000"), projects.selectById(projectId).getProgressPercent());
        assertEquals(0, count("project_acceptance_application"));
        assertEquals(0, count("project_operation_log"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0);
            return tenant;
        }
    }
}
