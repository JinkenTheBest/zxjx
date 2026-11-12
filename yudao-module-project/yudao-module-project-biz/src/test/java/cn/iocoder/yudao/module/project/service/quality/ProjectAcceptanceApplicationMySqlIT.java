package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.*;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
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
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({ProjectAcceptanceApplicationServiceImpl.class, ProjectProcessingInitialApplicationService.class,
        ProjectAcceptanceApplicationCapacityService.class, ProjectOperationLogServiceImpl.class,
        cn.iocoder.yudao.module.project.service.labor.ProjectRepairLaborLockService.class,
        ProjectRepairInitialSubmissionService.class,
        cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleServiceImpl.class,
        cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionPolicy.class,
        ProjectAcceptanceApplicationMySqlIT.TenantConfiguration.class})
@org.springframework.test.context.TestPropertySource(properties = "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.stdout.StdOutImpl")
class ProjectAcceptanceApplicationMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 920024L;
    @Resource private ProjectAcceptanceApplicationService service;
    @Resource private ProjectAcceptanceApplicationCapacityService capacity;
    @Resource private ProjectBaseMapper projects;
    @Resource private ProjectProcessTaskMapper tasks;
    @Resource private ProjectAcceptanceApplicationMapper applications;
    @Resource private ProjectAcceptanceRecordMapper records;
    @Resource private javax.sql.DataSource dataSource;
    @Resource private TenantLineInnerInterceptor tenantInterceptor;
    @Resource private MybatisPlusInterceptor mybatisInterceptor;
    @Resource private PlatformTransactionManager transactionManager;
    @SpyBean private ProjectOperationLogMapper logs;
    @MockBean private ProjectAcceptanceService acceptanceService;
    @MockBean private ProjectReworkService reworkService;
    private JdbcTemplate jdbc;

    @BeforeAll static void isolated() {
        assertEquals("true", System.getenv("PH2_ACCEPTANCE_ISOLATED_DB"));
        assertEquals("zxjx-ph2-020-mysql-20260924", System.getenv("PH2_ACCEPTANCE_CONTAINER"));
    }
    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(TENANT); jdbc = new JdbcTemplate(dataSource);
        assertSame(tenantInterceptor, mybatisInterceptor.getInterceptors().get(0));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("project_acceptance_application"));
        jdbc.execute("DELETE FROM project_acceptance_application");
        when(acceptanceService.isAcceptanceEntryEligible(anyLong())).thenReturn(true);
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void repairBatchesReserveCapacityBeforeInspectionAndRetryAtZeroRemaining() {
        Long p = project("repair", "REPAIR");
        Long first = service.createApplication(30L, request(p, "first", "40"));
        Long second = service.createApplication(30L, request(p, "second", "60"));
        assertNotEquals(first, second);
        assertNotEquals(applications.selectById(first).getAcceptanceNo(), applications.selectById(second).getAcceptanceNo());
        assertEquals("100.0000", capacity.getCapacity(p).getAppliedQty());
        assertEquals("0.0000", capacity.getCapacity(p).getRemainingQty());
        assertEquals(second, service.createApplication(30L, request(p, "second", "60")));
        assertThrows(ServiceException.class, () -> service.createApplication(30L, request(p, "excess", "0.0001")));
        Long other = project("other", "REPAIR");
        assertThrows(ServiceException.class, () -> service.createApplication(30L, request(other, "first", "40")));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM project_acceptance_application", Integer.class));
    }

    @Test void concurrentDifferentRepairRequestsCannotOverbookEarlierRrSnapshot() throws Exception {
        Long p = project("parallel", "REPAIR");
        List<Object> results = concurrent(p, () -> service.createApplication(30L, request(p, "a", "60")),
                () -> service.createApplication(31L, request(p, "b", "60")));
        assertEquals(1, results.stream().filter(Long.class::isInstance).count(), results.toString());
        assertEquals(1, results.stream().filter(ServiceException.class::isInstance).count(), results.toString());
        assertEquals("60.0000", capacity.getCapacity(p).getAppliedQty());
    }

    @Test void concurrentRepairRequestReturnsSameIdAndSingleAudit() throws Exception {
        Long p = project("retry", "REPAIR");
        List<Object> results = concurrent(p, () -> service.createApplication(30L, request(p, "same", "100")),
                () -> service.createApplication(30L, request(p, "same", "100")));
        assertTrue(results.get(0) instanceof Long, results.toString()); assertEquals(results.get(0), results.get(1));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log", Integer.class));
    }

    @Test void processingInitialUsesFrozenWholeQuantityAndRemainsUniqueAcrossOperators() throws Exception {
        Long p = project("process", "PROCESS"); ProjectProcessTaskDO task = task(p, "100");
        assertThrows(ServiceException.class, () -> service.createApplication(30L, request(p, "manual", "1")));
        List<Object> results = concurrent(p, () -> service.createProcessingInitial(30L, task.getId()),
                () -> service.createProcessingInitial(31L, task.getId()));
        assertTrue(results.get(0) instanceof Long, results.toString()); assertEquals(results.get(0), results.get(1));
        ProjectAcceptanceApplicationDO created = applications.selectById((Long) results.get(0));
        assertEquals(0, new BigDecimal("100").compareTo(created.getBatchQty()));
        assertEquals(task.getId(), created.getProcessTaskId()); assertEquals("submitted", created.getStatus());
        assertTrue(Arrays.asList(30L,31L).contains(created.getApplicantUserId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log", Integer.class));
    }

    @Test void processingInternalEntryRejectsNonfinalMismatchedQuantityAndRepair() {
        Long p = project("bad-process", "PROCESS"); ProjectProcessTaskDO first = task(p, "99");
        assertThrows(ServiceException.class, () -> service.createProcessingInitial(30L, first.getId()));
        ProjectProcessTaskDO last = task(p, "100");
        assertThrows(ServiceException.class, () -> service.createProcessingInitial(30L, first.getId()));
        Long repair = project("bad-repair", "REPAIR"); ProjectProcessTaskDO repairTask = task(repair, "100");
        assertThrows(ServiceException.class, () -> service.createProcessingInitial(30L, repairTask.getId()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM project_acceptance_application", Integer.class));
        assertNotNull(service.createProcessingInitial(30L, last.getId()));
    }

    @Test void inspectedApplicationCountsOnlyOnceAndReinspectionDoesNotReserveInitialCapacity() {
        Long p = project("inspection", "REPAIR"); Long id = service.createApplication(30L, request(p, "initial", "100"));
        when(acceptanceService.createAcceptance(eq(40L), any())).thenAnswer(call -> {
            ProjectAcceptanceSaveReqVO req = call.getArgument(1);
            ProjectAcceptanceRecordDO record = ProjectAcceptanceRecordDO.builder().projectId(p).acceptanceNo(req.getAcceptanceNo())
                    .acceptanceType("initial").status("qualified").result("qualified").acceptanceDate(LocalDate.now())
                    .batchQty(req.getBatchQty()).qualifiedQty(req.getBatchQty()).unqualifiedQty(BigDecimal.ZERO).inspectorUserId(40L).build();
            records.insert(record); return record.getId();
        });
        ProjectAcceptanceApplicationProcessReqVO process = new ProjectAcceptanceApplicationProcessReqVO();
        process.setId(id); process.setBatchQty(new BigDecimal("100")); process.setQualifiedQty(new BigDecimal("100"));
        process.setUnqualifiedQty(BigDecimal.ZERO); service.processApplication(40L, process);
        assertEquals("100.0000", capacity.getCapacity(p).getAppliedQty());
        when(acceptanceService.isReinspectionEntryEligible(p, 600L, 500L)).thenReturn(true);
        when(reworkService.validateReinspectionSource(600L, p, 500L)).thenReturn(ProjectReworkRecordDO.builder().id(600L).acceptanceId(500L).roundNo(1).build());
        when(acceptanceService.validateAcceptanceRecord(500L)).thenReturn(ProjectAcceptanceRecordDO.builder().unqualifiedQty(new BigDecimal("20")).build());
        ProjectAcceptanceApplicationCreateReqVO req = request(p, "reinspect", "20"); req.setSourceAcceptanceId(500L); req.setReworkId(600L);
        Long reinspection = service.createApplication(30L, req);
        assertEquals("reinspection", applications.selectById(reinspection).getAcceptanceType());
        applications.updateById(ProjectAcceptanceApplicationDO.builder().id(reinspection).reworkId(700L).build());
        assertEquals(reinspection, service.createApplication(30L, req));
        assertEquals("100.0000", capacity.getCapacity(p).getAppliedQty());
    }

    @Test void draftSubmitReservesOnceAndCannotExceedRemaining() {
        Long p = project("draft", "REPAIR");
        Long a = insertApplication(p,"draft","initial","70", null); Long b = insertApplication(p,"draft","initial","40", null);
        assertEquals("0.0000", capacity.getCapacity(p).getAppliedQty());
        service.submitApplication(30L, a); service.submitApplication(30L, a);
        assertThrows(ServiceException.class, () -> service.submitApplication(30L, b));
        assertEquals("70.0000", capacity.getCapacity(p).getAppliedQty());
    }

    @Test void capacityExcludesCanceledDeletedReinspectionAndOtherTenantButIncludesOtherApplicant() {
        Long p = project("scope", "REPAIR");
        Long otherApplicant = insertApplication(p,"submitted","initial","40", null);
        applications.updateById(ProjectAcceptanceApplicationDO.builder().id(otherApplicant).applicantUserId(31L).build());
        insertApplication(p,"canceled","initial","80", null);
        insertApplication(p,"submitted","reinspection","80", null);
        Long deleted=insertApplication(p,"submitted","initial","80", null); applications.deleteById(deleted);
        TenantContextHolder.setTenantId(TENANT+1); insertApplication(p,"submitted","initial","80", null);
        TenantContextHolder.setTenantId(TENANT);
        assertEquals("40.0000", capacity.getCapacity(p).getAppliedQty());
    }

    @Test void auditFailureRollsBackCreation() {
        Long p = project("rollback", "REPAIR");
        doThrow(new IllegalStateException("模拟日志失败")).when(logs).insert(any(ProjectOperationLogDO.class));
        assertThrows(ServiceException.class, () -> service.createApplication(30L, request(p, "rollback", "100")));
        verify(logs).insert(any(ProjectOperationLogDO.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM project_acceptance_application", Integer.class));
    }

    private Long project(String code, String type) {
        ProjectBaseDO row = ProjectBaseDO.builder().projectCode(code).projectName(code).projectType(type).productQty(new BigDecimal("100"))
                .status("pending_acceptance").acceptanceStatus("pending").ownerUserId(30L).ownerDeptId(40L).build();
        projects.insert(row);
        assertEquals(TENANT, jdbc.queryForObject("SELECT tenant_id FROM project_base WHERE id=?", Long.class, row.getId()).longValue());
        return row.getId();
    }
    private ProjectProcessTaskDO task(Long p, String quantity) {
        ProjectProcessTaskDO row = ProjectProcessTaskDO.builder().projectId(p).processCode(UUID.randomUUID().toString()).processName("末道")
                .sortNo(1).weightPercent(new BigDecimal("100")).targetQty(new BigDecimal(quantity)).status("finished")
                .ownerUserId(30L).ownerDeptId(40L).progressPercent(new BigDecimal("100")).build(); tasks.insert(row); return row;
    }
    private Long insertApplication(Long p, String state, String type, String qty, Long record) {
        ProjectAcceptanceApplicationDO row = ProjectAcceptanceApplicationDO.builder().acceptanceNo(UUID.randomUUID().toString()).roundNo(1)
                .projectId(p).acceptanceType(type).applicantUserId(30L).applyTime(LocalDateTime.now()).status(state)
                .batchQty(new BigDecimal(qty)).acceptanceRecordId(record).build(); applications.insert(row); return row.getId();
    }
    private ProjectAcceptanceApplicationCreateReqVO request(Long p, String key, String qty) {
        ProjectAcceptanceApplicationCreateReqVO req=new ProjectAcceptanceApplicationCreateReqVO();
        req.setProjectId(p); req.setRequestId(key); req.setBatchQty(new BigDecimal(qty)); return req;
    }
    private List<Object> concurrent(Long p, Callable<Long> a, Callable<Long> b) throws Exception {
        CountDownLatch snapshots = new CountDownLatch(2); ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            Future<Object> first=pool.submit(() -> invoke(p,a,snapshots)); Future<Object> second=pool.submit(() -> invoke(p,b,snapshots));
            return Arrays.asList(first.get(25,TimeUnit.SECONDS),second.get(25,TimeUnit.SECONDS));
        } finally {pool.shutdownNow(); assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS));}
    }
    private Object invoke(Long p, Callable<Long> action, CountDownLatch snapshots) {
        TenantContextHolder.setTenantId(TENANT);
        try {return new TransactionTemplate(transactionManager).execute(status -> {
            projects.selectById(p); snapshots.countDown();
            try {assertTrue(snapshots.await(10,TimeUnit.SECONDS)); return action.call();}
            catch(RuntimeException e){throw e;} catch(Exception e){throw new IllegalStateException(e);}
        });} catch(ServiceException e){return e;} finally {TenantContextHolder.clear();}
    }
    @TestConfiguration(proxyBeanMethods=false) static class TenantConfiguration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor,tenant,0); return tenant;
        }
    }
}
