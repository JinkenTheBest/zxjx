package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessProgressService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import cn.iocoder.yudao.module.project.service.report.*;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({ProjectWorkReportServiceImpl.class, ProjectWorkReportQuantityService.class,
        ProjectProcessProgressService.class, ProjectOperationLogServiceImpl.class,
        ProjectWorkReportQuantityMySqlIT.TenantConfiguration.class})
@org.springframework.test.context.TestPropertySource(properties = "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.stdout.StdOutImpl")
class ProjectWorkReportQuantityMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 916024L;
    @Resource private ProjectWorkReportService service;
    @Resource private ProjectWorkReportQuantityService quantities;
    @Resource private ProjectProcessProgressService progress;
    @Resource private ProjectBaseMapper projects;
    @Resource private ProjectProcessTaskMapper tasks;
    @Resource private ProjectWorkReportMapper reports;
    @Resource private SqlSessionFactory sessionFactory;
    @Resource private TenantLineInnerInterceptor tenantInterceptor;
    @Resource private MybatisPlusInterceptor mybatisInterceptor;
    @Resource private javax.sql.DataSource dataSource;
    private JdbcTemplate jdbc;
    @SpyBean private ProjectWorkReportMapper reportSpy;
    @SpyBean private ProjectOperationLogMapper logSpy;
    @MockBean private ProjectProcessTaskService taskService;

    @BeforeAll static void isolated() {
        assertEquals("true", System.getenv("PH2_QUANTITY_ISOLATED_DB"));
        assertTrue(System.getenv("HANDOVER_JDBC_URL").contains("127.0.0.1:"));
    }
    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(TENANT);
        jdbc = new JdbcTemplate(dataSource);
        assertSame(tenantInterceptor, mybatisInterceptor.getInterceptors().get(0));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("project_work_report"));
        doAnswer(call -> { progress.recalculateProjectProgress(call.getArgument(0)); return null; })
                .when(taskService).recalculateProjectProgress(anyLong());
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void quantityOnlyAccumulatesAndEditingReplacesOldQuantityWithoutCosts() {
        ProjectProcessTaskDO task = fixture("quantity", null);
        Long first = service.createMyWorkReport(30L, 40L, request(task.getId(), "first", "3"));
        assertDecimal("30", tasks.selectById(task.getId()).getProgressPercent());
        service.createMyWorkReport(30L, 40L, request(task.getId(), "second", "7"));
        assertDecimal("100", tasks.selectById(task.getId()).getProgressPercent());
        assertEquals("in_progress", tasks.selectById(task.getId()).getStatus());
        assertDecimal("100", projects.selectById(task.getProjectId()).getProgressPercent());
        assertNull(reports.selectById(first).getWorkHours());
        assertNull(reports.selectById(first).getReportContent());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_ledger", Integer.class));
        ProjectWorkReportSaveReqVO update = request(task.getId(), "unused", "2"); update.setId(first);
        service.updateMyWorkReport(30L, 40L, update);
        assertDecimal("90", tasks.selectById(task.getId()).getProgressPercent());
        assertThrows(ServiceException.class, () -> service.createMyWorkReport(30L, 40L, request(task.getId(), "excess", "2")));
        tasks.updateById(ProjectProcessTaskDO.builder().id(task.getId()).status("finished").build());
        assertThrows(ServiceException.class, () -> service.updateMyWorkReport(30L, 40L, update));
        assertThrows(ServiceException.class, () -> service.createMyWorkReport(30L, 40L, request(task.getId(), "finished", "1")));
        assertEquals(2, reports.selectEffectiveForQuantity(Collections.singletonList(task.getId()), false).size());
    }

    @Test void concurrentOverQuantityUsesCurrentReadDespiteEarlierRepeatableReadSnapshot() throws Exception {
        ProjectProcessTaskDO task = fixture("overlap", null);
        forceInitialSnapshots("over-");
        List<Object> results = concurrently(() -> service.createMyWorkReport(30L, 40L, request(task.getId(), "over-a", "7")),
                () -> service.createMyWorkReport(30L, 40L, request(task.getId(), "over-b", "7")));
        assertEquals(1, results.stream().filter(Long.class::isInstance).count());
        assertEquals(1, results.stream().filter(ServiceException.class::isInstance).count());
        assertEquals(1, reports.selectEffectiveForQuantity(Collections.singletonList(task.getId()), false).size());
        assertDecimal("70", tasks.selectById(task.getId()).getProgressPercent());
        assertDecimal("70", projects.selectById(task.getProjectId()).getProgressPercent());
    }

    @Test void concurrentIdenticalRequestReplaysEvenWhenFirstReportFillsTarget() throws Exception {
        ProjectProcessTaskDO task = fixture("replay", null); forceInitialSnapshots("same");
        List<Object> result = concurrently(() -> service.createMyWorkReport(30L, 40L, request(task.getId(), "same", "10")),
                () -> service.createMyWorkReport(30L, 40L, request(task.getId(), "same", "10")));
        assertTrue(result.get(0) instanceof Long, result.toString()); assertEquals(result.get(0), result.get(1));
        assertEquals(1, reports.selectEffectiveForQuantity(Collections.singletonList(task.getId()), false).size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log", Integer.class));
    }

    @Test void concurrentDifferentTasksDoNotLoseProjectProgress() throws Exception {
        ProjectProcessTaskDO first = fixture("parallel-a", null);
        ProjectProcessTaskDO second = fixture("parallel-b", first.getProjectId()); forceInitialSnapshots("two-");
        List<Object> result = concurrently(() -> service.createMyWorkReport(30L, 40L, request(first.getId(), "two-a", "3")),
                () -> service.createMyWorkReport(30L, 40L, request(second.getId(), "two-b", "3")));
        assertTrue(result.stream().allMatch(Long.class::isInstance), result.toString());
        assertDecimal("30", projects.selectById(first.getProjectId()).getProgressPercent());
    }

    @Test void failureInOperationLogRollsBackReportTaskAndProject() {
        ProjectProcessTaskDO task = fixture("rollback", null);
        doThrow(new IllegalStateException("模拟日志写入失败")).when(logSpy).insert(any(ProjectOperationLogDO.class));
        assertThrows(IllegalStateException.class, () -> service.createMyWorkReport(30L, 40L, request(task.getId(), "rollback", "3")));
        assertEquals(0, reports.selectEffectiveForQuantity(Collections.singletonList(task.getId()), false).size());
        assertDecimal("0", tasks.selectById(task.getId()).getProgressPercent());
        assertDecimal("0", projects.selectById(task.getProjectId()).getProgressPercent());
    }

    @Test void quantitySummaryIncludesPreviousOwnerAndExcludesRevokedDeletedAndOtherTenant() {
        ProjectProcessTaskDO task = fixture("scope", null);
        insertHistorical(task, 31L, "3", "normal", false);
        insertHistorical(task, 30L, "20", "revoked", false);
        insertHistorical(task, 30L, "20", "normal", true);
        TenantContextHolder.setTenantId(TENANT + 1);
        ProjectProcessTaskDO foreignTask = fixture("foreign", null);
        insertHistorical(task, 30L, "20", "normal", false);
        TenantContextHolder.setTenantId(TENANT);
        ProjectWorkReportQuantityService.Summary summary = quantities.summarizeAuthorizedTasks(Collections.singletonList(task)).get(task.getId());
        assertDecimal("3", summary.getReportedQty()); assertDecimal("7", summary.getRemainingQty());
        List<ProjectProcessTaskDO> facts = tasks.selectFactsByAuthorizedReportTaskIds(Arrays.asList(task.getId(), foreignTask.getId()));
        assertEquals(1, facts.size()); assertEquals(task.getId(), facts.get(0).getId());
        assertNull(facts.get(0).getOwnerUserId()); assertNull(facts.get(0).getTargetQty());
        service.createMyWorkReport(30L, 40L, request(task.getId(), "after-reassign", "7"));
        assertDecimal("100", tasks.selectById(task.getId()).getProgressPercent());
    }

    @Test void missingHistoricalQuantityIsReadableButCannotBeGuessedDuringWrite() {
        ProjectProcessTaskDO task = fixture("missing", null);
        insertHistorical(task, 31L, null, "normal", false);
        ProjectWorkReportQuantityService.Summary summary = quantities.summarizeAuthorizedTasks(Collections.singletonList(task)).get(task.getId());
        assertNull(summary.getReportedQty()); assertTrue(summary.getError().contains("历史报工数量缺失"));
        assertThrows(ServiceException.class, () -> service.createMyWorkReport(30L, 40L, request(task.getId(), "missing", "1")));
        assertEquals(1, reports.selectEffectiveForQuantity(Collections.singletonList(task.getId()), false).size());
    }

    private void forceInitialSnapshots(String prefix) {
        ProjectWorkReportMapper real = new SqlSessionTemplate(sessionFactory).getMapper(ProjectWorkReportMapper.class);
        CountDownLatch reads = new CountDownLatch(2);
        doAnswer(call -> {
            ProjectWorkReportDO row = real.selectByRequestId(call.getArgument(0)); reads.countDown();
            if (!reads.await(10, TimeUnit.SECONDS)) throw new AssertionError("并发请求未同时建立RR快照");
            return row;
        }).when(reportSpy).selectByRequestId(startsWith(prefix));
    }

    private List<Object> concurrently(Callable<Long> first, Callable<Long> second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> a = pool.submit(() -> invoke(first)); Future<Object> b = pool.submit(() -> invoke(second));
            return Arrays.asList(a.get(25, TimeUnit.SECONDS), b.get(25, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS)); }
    }
    private Object invoke(Callable<Long> command) throws Exception {
        TenantContextHolder.setTenantId(TENANT);
        try { return command.call(); } catch (ServiceException ex) { return ex; } finally { TenantContextHolder.clear(); }
    }

    private ProjectProcessTaskDO fixture(String code, Long projectId) {
        if (projectId == null) {
            ProjectBaseDO project = ProjectBaseDO.builder().projectCode(code).projectName(code).productQty(new BigDecimal("10"))
                    .ownerUserId(30L).ownerDeptId(40L).status("producing").progressPercent(BigDecimal.ZERO).build();
            projects.insert(project); projectId = project.getId();
        }
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder().projectId(projectId).processCode(code).processName(code)
                .sortNo(1).weightPercent(new BigDecimal("100")).targetQty(new BigDecimal("10"))
                .ownerUserId(30L).ownerDeptId(40L).status("in_progress").progressPercent(BigDecimal.ZERO).build();
        tasks.insert(task); return task;
    }
    private ProjectWorkReportSaveReqVO request(Long taskId, String key, String quantity) {
        ProjectWorkReportSaveReqVO request = new ProjectWorkReportSaveReqVO();
        request.setProcessTaskId(taskId); request.setReportDate(LocalDate.of(2026, 9, 24));
        request.setRequestId(key); request.setCompletedQty(new BigDecimal(quantity));
        request.setWorkHours(new BigDecimal("8")); request.setProgressPercent(new BigDecimal("99"));
        return request;
    }
    private void insertHistorical(ProjectProcessTaskDO task, Long user, String quantity, String status, boolean deleted) {
        ProjectWorkReportDO row = ProjectWorkReportDO.builder().projectId(task.getProjectId()).processTaskId(task.getId())
                .reportUserId(user).reportDeptId(40L).reportDate(LocalDate.of(2026,9,23))
                .completedQty(quantity == null ? null : new BigDecimal(quantity)).status(status).progressPercent(BigDecimal.ZERO).build();
        reports.insert(row); if (deleted) reports.deleteById(row.getId());
    }
    private void assertDecimal(String expected, BigDecimal actual) { assertEquals(0, new BigDecimal(expected).compareTo(actual)); }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0); return tenant;
        }
    }
}
