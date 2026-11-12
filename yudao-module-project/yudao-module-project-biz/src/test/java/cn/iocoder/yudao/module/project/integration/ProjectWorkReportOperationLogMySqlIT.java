package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessProgressService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskServiceImpl;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportService;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportServiceImpl;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@Import({ProjectProcessTaskServiceImpl.class, ProjectProcessProgressService.class,
        ProjectOperationLogServiceImpl.class, ProjectCostLedgerPostingServiceImpl.class,
        ProjectWorkReportServiceImpl.class})
class ProjectWorkReportOperationLogMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 931001L;

    @Resource
    private ProjectWorkReportService projectWorkReportService;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private ProjectOperationLogMapper projectOperationLogMapper;
    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Resource
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Resource
    private SqlSessionFactory sqlSessionFactory;
    @SpyBean
    private ProjectOperationLogMapper operationLogMapperSpy;
    @SpyBean
    private ProjectWorkReportMapper workReportMapperSpy;
    @SpyBean
    private ProjectProcessTaskMapper processTaskMapperSpy;
    @SpyBean
    private ProjectBaseMapper projectBaseMapperSpy;

    @MockBean
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean
    private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @MockBean
    private ProjectDispatchHistoryService projectDispatchHistoryService;
    @MockBean
    private ProjectLifecycleService projectLifecycleService;
    @MockBean
    private ProjectProcessHandoverService projectProcessHandoverService;
    @MockBean
    private ProjectAcceptanceApplicationService projectAcceptanceApplicationService;

    @BeforeAll
    static void requireIsolatedMySql() {
        assertEquals("true", requiredEnvironment("WORK_REPORT_OPERATION_LOG_ISOLATED_DB"));
    }

    @BeforeEach
    void setTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void createMyWorkReportWritesOneOperationLogAfterBusinessWrites() {
        Fixture fixture = fixture("success");

        Long reportId = projectWorkReportService.createMyWorkReport(931011L, 931012L,
                request(fixture.task.getId(), "success-request"));

        assertEquals(1, projectWorkReportMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectWorkReportDO>()
                        .eq(ProjectWorkReportDO::getId, reportId)).size());
        List<ProjectOperationLogDO> logs = projectOperationLogMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectOperationLogDO>()
                        .eq(ProjectOperationLogDO::getObjectCode, "project_work_report")
                        .eq(ProjectOperationLogDO::getBizId, reportId));
        assertEquals(1, logs.size());
        ProjectOperationLogDO log = logs.get(0);
        assertEquals("work_report_create", log.getActionType());
        assertEquals("创建工作汇报", log.getActionName());
        assertEquals(fixture.project.getId(), log.getProjectId());
        assertEquals(931011L, log.getOperatorUserId());
        assertEquals(931012L, log.getOperatorDeptId());
        assertFalse(log.getAfterSnapshot().containsKey("reportContent"));
        assertEquals(reportId, log.getAfterSnapshot().get("reportId"));
        assertEquals(fixture.task.getId(), log.getAfterSnapshot().get("processTaskId"));
        assertEquals(new BigDecimal("12.0000"), projectProcessTaskMapper.selectById(fixture.task.getId())
                .getProgressPercent());
        List<ProjectCostLedgerDO> laborRows = projectCostLedgerMapper.selectListBySource("work_report", reportId);
        assertEquals(1, laborRows.size());
        assertEquals(0, laborRows.get(0).getAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, laborRows.get(0).getWorkHours().compareTo(new BigDecimal("1.0000")));
        assertEquals(0, projectStockLedgerMapper.selectListByBiz("work_report", reportId).size());
    }

    @Test
    void operationLogFailureRollsBackReportTaskAndProject() {
        Fixture fixture = fixture("rollback");
        BigDecimal originalProjectProgress = projectBaseMapper.selectById(fixture.project.getId()).getProgressPercent();
        doThrow(new IllegalStateException("forced operation log insert failure"))
                .when(operationLogMapperSpy).insert(any(ProjectOperationLogDO.class));

        assertThrows(IllegalStateException.class, () -> projectWorkReportService.createMyWorkReport(
                931011L, 931012L, request(fixture.task.getId(), "rollback-request")));

        assertEquals(0, projectWorkReportMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectWorkReportDO>()
                        .eq(ProjectWorkReportDO::getProcessTaskId, fixture.task.getId())).size());
        assertEquals(BigDecimal.ZERO.setScale(4), projectProcessTaskMapper.selectById(fixture.task.getId())
                .getProgressPercent());
        assertEquals(originalProjectProgress, projectBaseMapper.selectById(fixture.project.getId())
                .getProgressPercent());
        assertEquals(0, projectOperationLogMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectOperationLogDO>()
                        .eq(ProjectOperationLogDO::getProjectId, fixture.project.getId())).size());
        assertEquals(0, projectCostLedgerMapper.selectListBySource("work_report", fixture.task.getId()).size());
    }

    @Test
    void repeatedRequestIdReturnsSameResultWithoutRepeatingBusinessWrites() {
        Fixture fixture = fixture("replay");
        ProjectWorkReportSaveReqVO request = request(fixture.task.getId(), "replay-request");
        clearInvocations(processTaskMapperSpy, projectBaseMapperSpy);

        Long firstId = projectWorkReportService.createMyWorkReport(931011L, 931012L, request);
        Long replayId = projectWorkReportService.createMyWorkReport(931011L, 931012L, request);

        assertEquals(firstId, replayId);
        assertEquals(1, reportsForTask(fixture.task.getId()).size());
        assertEquals(1, operationLogsForProject(fixture.project.getId()).size());
        verify(processTaskMapperSpy, times(1)).updateById(any(ProjectProcessTaskDO.class));
        verify(projectBaseMapperSpy, times(1)).updateProgressForProcess(eq(fixture.project.getId()),
                any(BigDecimal.class));
        assertEquals(new BigDecimal("12.0000"), projectProcessTaskMapper.selectById(fixture.task.getId())
                .getProgressPercent());
        assertEquals(1, projectCostLedgerMapper.selectListBySource("work_report", firstId).size());
        assertEquals(0, projectStockLedgerMapper.selectListByBiz("work_report", firstId).size());
    }

    @Test
    void editingWorkReportSynchronizesLaborHoursWithoutChangingAmountOrStock() {
        Fixture fixture = fixture("update-labor");
        Long reportId = projectWorkReportService.createMyWorkReport(931011L, 931012L,
                request(fixture.task.getId(), "update-labor-request"));
        ProjectWorkReportSaveReqVO update = request(fixture.task.getId(), "ignored-on-update");
        update.setId(reportId);
        update.setReportDate(LocalDate.of(2026, 8, 15));
        update.setWorkHours(new BigDecimal("2.3456"));
        update.setProgressPercent(new BigDecimal("13.0000"));

        projectWorkReportService.updateMyWorkReport(931011L, 931012L, update);

        List<ProjectCostLedgerDO> laborRows = projectCostLedgerMapper.selectListBySource("work_report", reportId);
        assertEquals(1, laborRows.size());
        assertEquals(0, laborRows.get(0).getAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, laborRows.get(0).getWorkHours().compareTo(new BigDecimal("2.3456")));
        assertEquals(LocalDate.of(2026, 8, 15), laborRows.get(0).getOccurDate());
        assertEquals(0, projectStockLedgerMapper.selectListByBiz("work_report", reportId).size());
    }

    @Test
    void concurrentSameRequestIdConvergesAfterDuplicateKeyWithoutDuplicateWrites() throws Exception {
        Fixture fixture = fixture("concurrent");
        String requestId = "concurrent-request";
        ProjectWorkReportMapper realMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectWorkReportMapper.class);
        CountDownLatch competingReads = new CountDownLatch(2);
        AtomicInteger arrivals = new AtomicInteger();
        doAnswer(invocation -> {
            ProjectWorkReportDO existing = realMapper.selectByRequestId(requestId);
            arrivals.incrementAndGet();
            competingReads.countDown();
            if (!competingReads.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("both requests must reach the initial request-id read");
            }
            return existing;
        }).when(workReportMapperSpy).selectByRequestId(eq(requestId));
        clearInvocations(processTaskMapperSpy, projectBaseMapperSpy, workReportMapperSpy);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Long> first = null;
        Future<Long> second = null;
        try {
            first = executor.submit(() -> runAfterBarrier(ready, start, fixture.task.getId(), requestId));
            second = executor.submit(() -> runAfterBarrier(ready, start, fixture.task.getId(), requestId));
            assertTrue(ready.await(10, TimeUnit.SECONDS), "both requests must be ready");
            start.countDown();

            Long firstId = first.get(30, TimeUnit.SECONDS);
            Long secondId = second.get(30, TimeUnit.SECONDS);
            assertEquals(firstId, secondId);
            assertEquals(2, arrivals.get());
            verify(workReportMapperSpy, times(2)).insert(any(ProjectWorkReportDO.class));
            assertEquals(1, reportsForTask(fixture.task.getId()).size());
            assertEquals(1, operationLogsForProject(fixture.project.getId()).size());
            verify(processTaskMapperSpy, times(1)).updateById(any(ProjectProcessTaskDO.class));
            verify(projectBaseMapperSpy, times(1)).updateProgressForProcess(eq(fixture.project.getId()),
                    any(BigDecimal.class));
        } finally {
            start.countDown();
            competingReads.countDown();
            competingReads.countDown();
            if (first != null) {
                first.cancel(true);
            }
            if (second != null) {
                second.cancel(true);
            }
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void taskUpdateReturningZeroRollsBackReportAndAllLaterWrites() {
        Fixture fixture = fixture("task-zero");
        BigDecimal originalProjectProgress = projectBaseMapper.selectById(fixture.project.getId()).getProgressPercent();
        doReturn(0).when(processTaskMapperSpy).updateById(any(ProjectProcessTaskDO.class));

        assertThrows(IllegalStateException.class, () -> projectWorkReportService.createMyWorkReport(
                931011L, 931012L, request(fixture.task.getId(), "task-zero-request")));

        assertNoBusinessWrites(fixture, originalProjectProgress);
    }

    @Test
    void taskUpdateExceptionRollsBackReportAndAllLaterWrites() {
        Fixture fixture = fixture("task-exception");
        BigDecimal originalProjectProgress = projectBaseMapper.selectById(fixture.project.getId()).getProgressPercent();
        IllegalStateException expected = new IllegalStateException("forced task update failure");
        doThrow(expected).when(processTaskMapperSpy).updateById(any(ProjectProcessTaskDO.class));

        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> projectWorkReportService.createMyWorkReport(
                        931011L, 931012L, request(fixture.task.getId(), "task-exception-request")));

        assertSame(expected, actual);
        assertNoBusinessWrites(fixture, originalProjectProgress);
    }

    @Test
    void projectProgressUpdateReturningZeroRollsBackReportAndTask() {
        Fixture fixture = fixture("project-zero");
        BigDecimal originalProjectProgress = projectBaseMapper.selectById(fixture.project.getId()).getProgressPercent();
        doReturn(0).when(projectBaseMapperSpy).updateProgressForProcess(eq(fixture.project.getId()),
                any(BigDecimal.class));

        assertThrows(IllegalStateException.class, () -> projectWorkReportService.createMyWorkReport(
                931011L, 931012L, request(fixture.task.getId(), "project-zero-request")));

        assertNoBusinessWrites(fixture, originalProjectProgress);
    }

    @Test
    void projectProgressUpdateExceptionRollsBackReportAndTask() {
        Fixture fixture = fixture("project-exception");
        BigDecimal originalProjectProgress = projectBaseMapper.selectById(fixture.project.getId()).getProgressPercent();
        IllegalStateException expected = new IllegalStateException("forced project progress failure");
        doThrow(expected).when(projectBaseMapperSpy).updateProgressForProcess(eq(fixture.project.getId()),
                any(BigDecimal.class));

        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> projectWorkReportService.createMyWorkReport(
                        931011L, 931012L, request(fixture.task.getId(), "project-exception-request")));

        assertSame(expected, actual);
        assertNoBusinessWrites(fixture, originalProjectProgress);
    }

    private Long runAfterBarrier(CountDownLatch ready, CountDownLatch start, Long taskId, String requestId)
            throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new AssertionError("concurrent requests did not start");
        }
        TenantContextHolder.setTenantId(TENANT_ID);
        try {
            return projectWorkReportService.createMyWorkReport(931011L, 931012L, request(taskId, requestId));
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void assertNoBusinessWrites(Fixture fixture, BigDecimal originalProjectProgress) {
        assertEquals(0, reportsForTask(fixture.task.getId()).size());
        assertEquals(BigDecimal.ZERO.setScale(4), projectProcessTaskMapper.selectById(fixture.task.getId())
                .getProgressPercent());
        assertEquals(originalProjectProgress, projectBaseMapper.selectById(fixture.project.getId())
                .getProgressPercent());
        assertEquals(0, operationLogsForProject(fixture.project.getId()).size());
    }

    private List<ProjectWorkReportDO> reportsForTask(Long taskId) {
        return projectWorkReportMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectWorkReportDO>()
                        .eq(ProjectWorkReportDO::getProcessTaskId, taskId));
    }

    private List<ProjectOperationLogDO> operationLogsForProject(Long projectId) {
        return projectOperationLogMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectOperationLogDO>()
                        .eq(ProjectOperationLogDO::getProjectId, projectId));
    }

    private Fixture fixture(String suffix) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("WORK-REPORT-LOG-" + suffix)
                .projectName("Work report log " + suffix)
                .productQty(BigDecimal.ONE)
                .ownerUserId(931011L)
                .ownerDeptId(931012L)
                .status(ProjectMainStatusEnum.PRODUCING.getStatus())
                .progressPercent(BigDecimal.ZERO.setScale(4))
                .build();
        projectBaseMapper.insert(project);
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .projectId(project.getId())
                .processCode("WORK-REPORT-LOG-1")
                .processName("Work report log task")
                .sortNo(1)
                .weightPercent(new BigDecimal("100.0000"))
                .ownerUserId(931011L)
                .ownerDeptId(931012L)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .progressPercent(BigDecimal.ZERO.setScale(4))
                .build();
        projectProcessTaskMapper.insert(task);
        return new Fixture(project, task);
    }

    private ProjectWorkReportSaveReqVO request(Long taskId, String requestId) {
        ProjectWorkReportSaveReqVO request = new ProjectWorkReportSaveReqVO();
        request.setProcessTaskId(taskId);
        request.setReportUserId(999999L);
        request.setReportDeptId(999998L);
        request.setReportDate(LocalDate.of(2026, 8, 14));
        request.setWorkHours(new BigDecimal("1.0000"));
        request.setProgressPercent(new BigDecimal("12.0000"));
        request.setReportContent("敏感正文不应写入快照");
        request.setRequestId(requestId);
        return request;
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value;
    }

    private static final class Fixture {
        private final ProjectBaseDO project;
        private final ProjectProcessTaskDO task;

        private Fixture(ProjectBaseDO project, ProjectProcessTaskDO task) {
            this.project = project;
            this.task = task;
        }
    }
}
