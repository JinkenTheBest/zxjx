package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleServiceImpl;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionPolicy;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_TOPOLOGY_FROZEN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({ProjectProcessTaskServiceImpl.class, ProjectProcessHandoverServiceImpl.class,
        ProjectProcessProgressService.class, ProjectLifecycleServiceImpl.class,
        ProjectLifecycleTransitionPolicy.class, ProjectOperationLogServiceImpl.class})
class ProjectProcessTopologyMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 930081L;

    @Resource
    private ProjectProcessTaskService projectProcessTaskService;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectProcessTemplateMapper projectProcessTemplateMapper;
    @Resource
    private ProjectProcessTemplateItemMapper projectProcessTemplateItemMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockBean
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean
    private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @MockBean
    private ProjectDispatchHistoryService projectDispatchHistoryService;
    @MockBean
    private ProjectAcceptanceApplicationService projectAcceptanceApplicationService;

    @BeforeEach
    void setUpTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void testStartedTopologyRejectsAdditionalTemplate() {
        ProjectBaseDO project = createProject("frozen");
        ProjectProcessTaskDO original = createTask(project.getId(), 2, 30L);
        ProjectProcessTemplateDO template = createTemplate("frozen", 1);
        projectProcessTaskService.startProcessTask(original.getId(), 30L);

        assertServiceCode(PROCESS_TASK_TOPOLOGY_FROZEN,
                () -> projectProcessTaskService.generateFromTemplate(project.getId(), template.getId()));

        List<ProjectProcessTaskDO> tasks = projectProcessTaskMapper.selectListByProjectId(project.getId());
        assertEquals(1, tasks.size());
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), tasks.get(0).getStatus());
    }

    @Test
    void testFirstStartVsEarlierTemplateGenerationSerializesTopology() throws Exception {
        ProjectBaseDO project = createProject("concurrent");
        ProjectProcessTaskDO original = createTask(project.getId(), 2, 30L);
        ProjectProcessTemplateDO template = createTemplate("concurrent", 1);

        List<Throwable> outcomes = runWithOppositeInitialLocks(
                original.getId(), () -> projectProcessTaskService.startProcessTask(original.getId(), 30L),
                project.getId(), () -> projectProcessTaskService.generateFromTemplate(project.getId(), template.getId()));

        assertServiceCode(PROCESS_HANDOVER_STATUS_INVALID, outcomes.get(0));
        assertNull(outcomes.get(1));
        List<ProjectProcessTaskDO> tasks = projectProcessTaskMapper.selectListByProjectId(project.getId());
        assertEquals(2, tasks.size());
        assertEquals(1, tasks.get(0).getSortNo());
        assertEquals(ProjectProcessStatusEnum.PENDING.getStatus(), tasks.get(0).getStatus());
        assertEquals(original.getId(), tasks.get(1).getId());
        assertEquals(ProjectProcessStatusEnum.PENDING.getStatus(), tasks.get(1).getStatus());
    }

    private ProjectBaseDO createProject(String suffix) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("TOPOLOGY-IT-" + suffix)
                .projectName("Topology IT " + suffix)
                .productQty(new BigDecimal("1.0000"))
                .ownerUserId(40L)
                .ownerDeptId(20L)
                .status(ProjectMainStatusEnum.DISPATCHED.getStatus())
                .build();
        projectBaseMapper.insert(project);
        return project;
    }

    private ProjectProcessTaskDO createTask(Long projectId, int sortNo, Long ownerUserId) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .projectId(projectId)
                .processCode("ORIGINAL-" + sortNo)
                .processName("Original Process " + sortNo)
                .sortNo(sortNo)
                .weightPercent(new BigDecimal("100.0000"))
                .ownerDeptId(20L)
                .ownerUserId(ownerUserId)
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .progressPercent(BigDecimal.ZERO.setScale(4))
                .build();
        projectProcessTaskMapper.insert(task);
        return task;
    }

    private ProjectProcessTemplateDO createTemplate(String suffix, int sortNo) {
        ProjectProcessTemplateDO template = ProjectProcessTemplateDO.builder()
                .templateCode("TOPOLOGY-TEMPLATE-" + suffix)
                .templateName("Topology Template " + suffix)
                .enabled(true)
                .build();
        projectProcessTemplateMapper.insert(template);
        projectProcessTemplateItemMapper.insert(ProjectProcessTemplateItemDO.builder()
                .templateId(template.getId())
                .processCode("INSERTED-" + sortNo)
                .processName("Inserted Process " + sortNo)
                .sortNo(sortNo)
                .weightPercent(BigDecimal.ZERO.setScale(4))
                .defaultOwnerDeptId(20L)
                .defaultOwnerUserId(31L)
                .build());
        return template;
    }

    private List<Throwable> runWithOppositeInitialLocks(Long taskId, Runnable taskAction,
            Long projectId, Runnable projectAction) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Throwable> taskFuture = executor.submit(
                    () -> runAfterTaskLock(taskId, taskAction, ready, start));
            Future<Throwable> projectFuture = executor.submit(
                    () -> runAfterProjectLock(projectId, projectAction, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return java.util.Arrays.asList(taskFuture.get(20, TimeUnit.SECONDS),
                    projectFuture.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Throwable runAfterTaskLock(Long taskId, Runnable action,
            CountDownLatch ready, CountDownLatch start) {
        return runInTransaction(() -> assertNotNull(projectProcessTaskMapper.selectByIdForUpdate(taskId)),
                action, ready, start);
    }

    private Throwable runAfterProjectLock(Long projectId, Runnable action,
            CountDownLatch ready, CountDownLatch start) {
        return runInTransaction(() -> assertNotNull(projectBaseMapper.selectByIdForUpdate(projectId)),
                action, ready, start);
    }

    private Throwable runInTransaction(Runnable initialLock, Runnable action,
            CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setTenantId(TENANT_ID);
        try {
            new TransactionTemplate(transactionManager).execute(status -> {
                initialLock.run();
                ready.countDown();
                await(start);
                action.run();
                return null;
            });
            return null;
        } catch (Throwable throwable) {
            return throwable;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void await(CountDownLatch start) {
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Topology race barrier timed out");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Topology race barrier interrupted", ex);
        }
    }

    private void assertServiceCode(ErrorCode errorCode, Runnable action) {
        ServiceException exception = assertThrows(ServiceException.class, action::run);
        assertEquals(errorCode.getCode(), exception.getCode());
    }

    private void assertServiceCode(ErrorCode errorCode, Throwable throwable) {
        assertTrue(throwable instanceof ServiceException, String.valueOf(throwable));
        assertEquals(errorCode.getCode(), ((ServiceException) throwable).getCode());
    }

}
