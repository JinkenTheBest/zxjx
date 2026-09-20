package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.listener.BpmTaskEventListener;
import cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionServiceImpl;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceCopyService;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceServiceImpl;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApiImpl;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskServiceImpl;
import cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService;
import cn.iocoder.yudao.module.bpm.service.definition.BpmModelService;
import cn.iocoder.yudao.module.bpm.service.definition.BpmFormService;
import cn.iocoder.yudao.module.bpm.service.message.BpmMessageService;
import cn.iocoder.yudao.module.bpm.dal.mysql.definition.BpmProcessDefinitionInfoMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigServiceImpl;
import cn.iocoder.yudao.module.project.service.approval.ProjectPlanApprovalTaskCompletedEventListener;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalServiceImpl;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.bpm.api.event.BpmTaskCompletedEvent;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.repository.Deployment;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.HistoryService;
import org.flowable.engine.ManagementService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Lazy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

import javax.sql.DataSource;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NODE_ALREADY_PROCESSED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_STATUS_INVALID;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {
        "DELETE FROM project_operation_log WHERE object_code = 'project_plan_approval'",
        "DELETE FROM project_plan_approval"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@MapperScan(basePackageClasses = {ProjectPlanApprovalMapper.class,
        BpmProcessDefinitionInfoMapper.class,
        cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper.class})
@TestPropertySource(properties = {
        "flowable.database-schema-update=true",
        "flowable.check-process-definitions=false",
        "flowable.async-executor-activate=false"
})
@Import({BpmProcessDefinitionServiceImpl.class, BpmTaskServiceImpl.class, BpmTaskEventListener.class,
        BpmProcessInstanceServiceImpl.class, BpmProcessInstanceApiImpl.class,
        ProjectApplicationProcessConfigServiceImpl.class, ProjectPlanApprovalServiceImpl.class,
        ProjectPlanApprovalTaskCompletedEventListener.class, ProjectOperationLogServiceImpl.class,
        ProjectPlanApprovalFlowableMySqlIT.FlowableTestConfiguration.class})
class ProjectPlanApprovalFlowableMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 970001L;
    private static final String PROCESS_KEY = ProjectPlanApprovalServiceImpl.PROCESS_KEY;
    private static final String RESOURCE = "cn/iocoder/yudao/module/project/integration/plan-marker-it.bpmn20.xml";

    @Resource
    private RepositoryService repositoryService;
    @Resource
    private RuntimeService runtimeService;
    @Resource
    private HistoryService historyService;
    @Resource(name = "flowableTaskService")
    private TaskService flowableTaskService;
    @Resource
    private DataSource dataSource;
    @SpyBean
    private ProjectPlanApprovalMapper planMapper;
    @Resource
    private ProjectPlanApprovalService planApprovalService;
    @SpyBean
    private BpmProcessInstanceApi processInstanceApi;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private SpringProcessEngineConfiguration processEngineConfiguration;
    @SpyBean
    private ProjectOperationLogMapper operationLogMapper;

    @SpyBean
    private ProjectPlanApprovalTaskCompletedEventListener projectListener;

    @Resource
    private BpmTaskServiceImpl bpmTaskService;

    private final List<String> deploymentIds = new ArrayList<>();

    @Test
    void realFlowableTaskCompletionWritesMarkerButStartUserNodeDoesNot() {
        Fixture fixture = startPlan();

        assertNull(planMapper.selectByProcessInstanceId(fixture.processInstanceId).getFirstNodeCompletedAt());
        flowableTaskService.complete(fixture.startTaskId);
        assertNull(planMapper.selectByProcessInstanceId(fixture.processInstanceId).getFirstNodeCompletedAt());

        Task approvalTask = flowableTaskService.createTaskQuery()
                .processInstanceId(fixture.processInstanceId).taskDefinitionKey("ApproveNode").singleResult();
        assertNotNull(approvalTask);
        flowableTaskService.complete(approvalTask.getId());

        ProjectPlanApprovalDO plan = planMapper.selectByProcessInstanceId(fixture.processInstanceId);
        assertNotNull(plan.getFirstNodeCompletedAt());
        assertEquals(approvalTask.getId(), plan.getFirstNodeTaskId());
        assertEquals("ApproveNode", plan.getFirstNodeDefinitionKey());
    }

    @Test
    void listenerFailureRollsBackFlowableTaskAndBusinessMarkerTogether() {
        Fixture fixture = startPlan();
        flowableTaskService.complete(fixture.startTaskId);
        Task approvalTask = flowableTaskService.createTaskQuery()
                .processInstanceId(fixture.processInstanceId).taskDefinitionKey("ApproveNode").singleResult();
        RuntimeException failure = new RuntimeException("marker listener failure");
        doThrow(failure).when(projectListener).onApplicationEvent(any(BpmTaskCompletedEvent.class));

        Throwable thrown = assertThrows(Throwable.class, () -> flowableTaskService.complete(approvalTask.getId()));

        assertTrue(thrown == failure || thrown.getCause() == failure || hasCause(thrown, failure));
        assertNotNull(flowableTaskService.createTaskQuery().taskId(approvalTask.getId()).singleResult());
        ProjectPlanApprovalDO plan = planMapper.selectByProcessInstanceId(fixture.processInstanceId);
        assertNull(plan.getFirstNodeCompletedAt());
        assertNull(plan.getFirstNodeTaskId());
        assertNull(plan.getFirstNodeDefinitionKey());
    }

    @Test
    void markerIsSetOnceUnderTwoIndependentSpringTransactions() throws Exception {
        Fixture fixture = startPlan();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> markAfterBarrier(fixture.processInstanceId, "task-a", ready, start));
            Future<?> second = executor.submit(() -> markAfterBarrier(fixture.processInstanceId, "task-b", ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        ProjectPlanApprovalDO plan = planMapper.selectByProcessInstanceId(fixture.processInstanceId);
        assertNotNull(plan.getFirstNodeCompletedAt());
        assertTrue("task-a".equals(plan.getFirstNodeTaskId()) || "task-b".equals(plan.getFirstNodeTaskId()));
        assertEquals("ApproveNode", plan.getFirstNodeDefinitionKey());
    }

    @Test
    void crossTenantAndUnknownProcessEventsHaveNoBusinessSideEffect() {
        Fixture fixture = startPlan();
        BpmTaskCompletedEvent crossTenant = event(fixture.processInstanceId, "unknown-task", "ApproveNode", PROCESS_KEY, "970002");
        applicationEventPublisher.publishEvent(crossTenant);
        applicationEventPublisher.publishEvent(event(fixture.processInstanceId, "unknown-task-2", "ApproveNode",
                "unknown-process", String.valueOf(TENANT_ID)));

        ProjectPlanApprovalDO plan = planMapper.selectByProcessInstanceId(fixture.processInstanceId);
        assertNull(plan.getFirstNodeCompletedAt());
        assertNull(plan.getFirstNodeTaskId());
        assertNull(plan.getFirstNodeDefinitionKey());
    }

    @BeforeEach
    void stubAdminUserForRealProcessCancellation() {
        AdminUserRespDTO admin = new AdminUserRespDTO();
        admin.setNickname("integration-admin");
        when(adminUserApi.getUser(anyLong())).thenReturn(admin);
        when(modelService.getBpmnModelByDefinitionId(anyString())).thenAnswer(invocation ->
                repositoryService.getBpmnModel((String) invocation.getArgument(0)));
    }

    @Test
    void processCancellationAndBusinessUpdateFailureRollBackTogether() {
        assertSame(dataSource, ((TransactionAwareDataSourceProxy) processEngineConfiguration.getDataSource())
                .getTargetDataSource());
        assertSame(transactionManager, processEngineConfiguration.getTransactionManager());
        Fixture fixture = startPlan();
        HistoryState historyBefore = captureHistory(fixture);
        Long planId = fixture.planId;
        doReturn(0).when(planMapper).updateById(any(ProjectPlanApprovalDO.class));

        Throwable thrown = assertThrows(Throwable.class,
                () -> planApprovalService.withdrawPlanApproval(300L, 400L, planId, "rollback update"));

        assertTrue(hasMessage(thrown, "withdrawPlanApproval.updateStatus"));
        assertNotNull(runtimeService.createProcessInstanceQuery()
                .processInstanceId(fixture.processInstanceId).singleResult());
        assertNotNull(flowableTaskService.createTaskQuery().taskId(fixture.startTaskId).singleResult());
        ProjectPlanApprovalDO plan = planMapper.selectById(planId);
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), plan.getStatus());
        assertNull(plan.getFirstNodeCompletedAt());
        assertEquals(0, operationLogMapper.selectListByObjectCodeAndBizId("project_plan_approval", planId).size());
        assertHistoryUnchanged(historyBefore, fixture);
    }

    @Test
    void processCancellationAndOperationLogFailureRollBackTogether() {
        Fixture fixture = startPlan();
        HistoryState historyBefore = captureHistory(fixture);
        RuntimeException failure = new RuntimeException("operation log failure");
        doThrow(failure).when(operationLogMapper).insert(any(ProjectOperationLogDO.class));

        Throwable thrown = assertThrows(Throwable.class,
                () -> planApprovalService.withdrawPlanApproval(300L, 400L, fixture.planId, "rollback log"));

        assertTrue(thrown == failure || hasCause(thrown, failure), throwableSummary(thrown));
        assertNotNull(runtimeService.createProcessInstanceQuery()
                .processInstanceId(fixture.processInstanceId).singleResult());
        assertNotNull(flowableTaskService.createTaskQuery().taskId(fixture.startTaskId).singleResult());
        ProjectPlanApprovalDO plan = planMapper.selectById(fixture.planId);
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), plan.getStatus());
        assertNull(plan.getFirstNodeCompletedAt());
        assertEquals(0, operationLogMapper.selectListByObjectCodeAndBizId("project_plan_approval", fixture.planId).size());
        assertHistoryUnchanged(historyBefore, fixture);
    }

    @Test
    void withdrawFirstRaceWithTaskCompletionLeavesWithdrawnAndRejectsCompletion() throws Exception {
        Fixture fixture = startPlan();
        Task approvalTask = advanceToApprovalTask(fixture);
        CountDownLatch withdrawLocked = new CountDownLatch(1);
        CountDownLatch completionLockAttempted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            withdrawLocked.countDown();
            await(release);
            return result;
        }).when(planMapper).selectByIdForUpdate(fixture.planId);
        doAnswer(invocation -> {
            completionLockAttempted.countDown();
            return invocation.callRealMethod();
        }).when(planMapper).selectByProcessInstanceIdForUpdate(fixture.processInstanceId);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Throwable> withdraw = executor.submit(() -> {
                TenantContextHolder.setTenantId(TENANT_ID);
                try {
                    planApprovalService.withdrawPlanApproval(300L, 400L, fixture.planId, "withdraw race");
                    return null;
                } catch (Throwable ex) {
                    return ex;
                } finally {
                    TenantContextHolder.clear();
                }
            });
            assertTrue(withdrawLocked.await(10, TimeUnit.SECONDS));
            Future<Throwable> completion = executor.submit(() -> {
                TenantContextHolder.setTenantId(TENANT_ID);
                try {
                    flowableTaskService.complete(approvalTask.getId());
                    return null;
                } catch (Throwable ex) {
                    return ex;
                } finally {
                    TenantContextHolder.clear();
                }
            });
            assertTrue(completionLockAttempted.await(10, TimeUnit.SECONDS));
            release.countDown();
            Throwable withdrawFailure = withdraw.get(20, TimeUnit.SECONDS);
            Throwable completionFailure = completion.get(20, TimeUnit.SECONDS);
            assertNull(withdrawFailure);
            assertServiceCode(completionFailure, PLAN_APPROVAL_STATUS_INVALID.getCode());
        } finally {
            release.countDown();
            executor.shutdownNow();
        }

        ProjectPlanApprovalDO plan = planMapper.selectById(fixture.planId);
        assertEquals(ProjectApprovalStatusEnum.WITHDRAWN.getStatus(), plan.getStatus());
        assertNull(plan.getFirstNodeCompletedAt());
        assertNull(plan.getFirstNodeTaskId());
        assertNull(plan.getFirstNodeDefinitionKey());
        ArgumentCaptor<ProjectPlanApprovalDO> updateCaptor = ArgumentCaptor.forClass(ProjectPlanApprovalDO.class);
        verify(planMapper, times(1)).updateById(updateCaptor.capture());
        ProjectPlanApprovalDO update = updateCaptor.getValue();
        assertNull(update.getFirstNodeCompletedAt());
        assertNull(update.getFirstNodeTaskId());
        assertNull(update.getFirstNodeDefinitionKey());
        assertNull(runtimeService.createProcessInstanceQuery()
                .processInstanceId(fixture.processInstanceId).singleResult());
        assertNull(flowableTaskService.createTaskQuery().taskId(approvalTask.getId()).singleResult());
        HistoricProcessInstance processAfter = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(fixture.processInstanceId).singleResult();
        HistoricTaskInstance taskAfter = historyService.createHistoricTaskInstanceQuery()
                .taskId(approvalTask.getId()).singleResult();
        assertNotNull(processAfter);
        assertNotNull(processAfter.getEndTime());
        assertNotNull(taskAfter);
        assertNotNull(taskAfter.getEndTime());
        assertEquals(1, operationLogMapper
                .selectListByObjectCodeAndBizId("project_plan_approval", fixture.planId).size());
    }

    @Test
    void taskCompletionFirstRaceWithWithdrawLeavesMarkerAndRejectsWithdraw() throws Exception {
        Fixture fixture = startPlan();
        Task approvalTask = advanceToApprovalTask(fixture);
        CountDownLatch markerLocked = new CountDownLatch(1);
        CountDownLatch withdrawStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            markerLocked.countDown();
            await(release);
            return result;
        }).when(planMapper).selectByProcessInstanceIdForUpdate(fixture.processInstanceId);
        clearInvocations(processInstanceApi);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Throwable> completion = executor.submit(() -> {
                TenantContextHolder.setTenantId(TENANT_ID);
                try {
                    flowableTaskService.complete(approvalTask.getId());
                    return null;
                } catch (Throwable ex) {
                    return ex;
                } finally {
                    TenantContextHolder.clear();
                }
            });
            assertTrue(markerLocked.await(10, TimeUnit.SECONDS));
            Future<Throwable> withdraw = executor.submit(() -> {
                TenantContextHolder.setTenantId(TENANT_ID);
                withdrawStarted.countDown();
                try {
                    planApprovalService.withdrawPlanApproval(300L, 400L, fixture.planId, "late withdraw");
                    return null;
                } catch (Throwable ex) {
                    return ex;
                } finally {
                    TenantContextHolder.clear();
                }
            });
            assertTrue(withdrawStarted.await(10, TimeUnit.SECONDS));
            release.countDown();
            Throwable completionFailure = completion.get(20, TimeUnit.SECONDS);
            Throwable withdrawFailure = withdraw.get(20, TimeUnit.SECONDS);
            assertNull(completionFailure);
            assertNotNull(withdrawFailure);
            assertServiceCode(withdrawFailure, PLAN_APPROVAL_NODE_ALREADY_PROCESSED.getCode());
        } finally {
            release.countDown();
            executor.shutdownNow();
        }

        ProjectPlanApprovalDO plan = planMapper.selectById(fixture.planId);
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), plan.getStatus());
        assertNotNull(plan.getFirstNodeCompletedAt());
        assertNotNull(plan.getFirstNodeTaskId());
        assertNotNull(plan.getFirstNodeDefinitionKey());
        verify(processInstanceApi, never()).cancelProcessInstanceByAdmin(anyLong(), anyString(), anyString());
        assertEquals(0, operationLogMapper
                .selectListByObjectCodeAndBizId("project_plan_approval", fixture.planId).size());
    }

    private void markAfterBarrier(String processInstanceId, String taskId, CountDownLatch ready,
                                  CountDownLatch start) {
        ready.countDown();
        await(start);
        planApprovalService.markFirstApprovalNodeCompleted(processInstanceId, taskId, "ApproveNode", TENANT_ID,
                LocalDateTime.of(2026, 8, 14, 10, 0));
    }

    private Fixture startPlan() {
        TenantContextHolder.setTenantId(TENANT_ID);
        Deployment deployment = repositoryService.createDeployment().name("plan-marker-it")
                .tenantId(String.valueOf(TENANT_ID)).addClasspathResource(RESOURCE).deploy();
        deploymentIds.add(deployment.getId());
        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery().deploymentId(deployment.getId())
                .singleResult();
        assertEquals(PROCESS_KEY, definition.getKey());
        ProcessInstance instance = runtimeService.createProcessInstanceBuilder().processDefinitionId(definition.getId())
                .tenantId(String.valueOf(TENANT_ID)).start();
        new org.springframework.jdbc.core.JdbcTemplate(dataSource).update("INSERT INTO project_plan_approval "
                        + "(plan_no, project_id, plan_type, status, process_instance_id, deleted, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                "IT-" + UUID.randomUUID(), 910000L, "material", ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                instance.getId(), false, TENANT_ID);
        Task task = flowableTaskService.createTaskQuery().processInstanceId(instance.getId())
                .taskDefinitionKey("StartUserNode").singleResult();
        assertNotNull(task);
        ProjectPlanApprovalDO plan = planMapper.selectByProcessInstanceId(instance.getId());
        assertNotNull(plan);
        return new Fixture(plan.getId(), instance.getId(), task.getId());
    }

    private Task advanceToApprovalTask(Fixture fixture) {
        flowableTaskService.complete(fixture.startTaskId);
        Task approvalTask = flowableTaskService.createTaskQuery().processInstanceId(fixture.processInstanceId)
                .taskDefinitionKey("ApproveNode").singleResult();
        assertNotNull(approvalTask);
        return approvalTask;
    }

    private BpmTaskCompletedEvent event(String processInstanceId, String taskId, String taskDefinitionKey,
                                        String processDefinitionKey, String tenantId) {
        return new BpmTaskCompletedEvent(this).setProcessInstanceId(processInstanceId).setTaskId(taskId)
                .setTaskDefinitionKey(taskDefinitionKey).setProcessDefinitionKey(processDefinitionKey)
                .setTenantId(tenantId).setCompletedAt(LocalDateTime.of(2026, 8, 14, 10, 0));
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("concurrency barrier timed out");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("concurrency barrier interrupted", ex);
        }
    }

    private static boolean hasCause(Throwable thrown, Throwable expected) {
        Throwable cause = thrown.getCause();
        while (cause != null) {
            if (cause == expected) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private static boolean hasMessage(Throwable thrown, String expected) {
        Throwable current = thrown;
        while (current != null) {
            if (current.getMessage() != null && current.getMessage().contains(expected)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String throwableSummary(Throwable thrown) {
        StringBuilder summary = new StringBuilder();
        Throwable current = thrown;
        while (current != null) {
            if (summary.length() > 0) {
                summary.append(" <- ");
            }
            summary.append(current.getClass().getName()).append(":").append(current.getMessage());
            current = current.getCause();
        }
        return summary.toString();
    }

    private static void assertServiceCode(Throwable thrown, int expectedCode) {
        Throwable current = thrown;
        while (current != null) {
            if (current instanceof ServiceException) {
                assertEquals(expectedCode, ((ServiceException) current).getCode());
                return;
            }
            current = current.getCause();
        }
        assertTrue(false, "expected service error code " + expectedCode + ": " + throwableSummary(thrown));
    }

    private HistoryState captureHistory(Fixture fixture) {
        HistoricProcessInstance process = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(fixture.processInstanceId).singleResult();
        HistoricTaskInstance task = historyService.createHistoricTaskInstanceQuery()
                .taskId(fixture.startTaskId).singleResult();
        assertNotNull(process);
        assertNotNull(task);
        return new HistoryState(process.getId(), process.getProcessDefinitionId(), process.getStartTime(),
                process.getEndTime(), process.getDeleteReason(), task.getId(), task.getTaskDefinitionKey(),
                task.getStartTime(), task.getEndTime(), task.getDeleteReason());
    }

    private void assertHistoryUnchanged(HistoryState expected, Fixture fixture) {
        HistoricProcessInstance process = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(fixture.processInstanceId).singleResult();
        HistoricTaskInstance task = historyService.createHistoricTaskInstanceQuery()
                .taskId(fixture.startTaskId).singleResult();
        assertNotNull(process);
        assertNotNull(task);
        assertEquals(expected.processId, process.getId());
        assertEquals(expected.processDefinitionId, process.getProcessDefinitionId());
        assertEquals(expected.processStartTime, process.getStartTime());
        assertEquals(expected.processEndTime, process.getEndTime());
        assertEquals(expected.processDeleteReason, process.getDeleteReason());
        assertEquals(expected.taskId, task.getId());
        assertEquals(expected.taskDefinitionKey, task.getTaskDefinitionKey());
        assertEquals(expected.taskStartTime, task.getStartTime());
        assertEquals(expected.taskEndTime, task.getEndTime());
        assertEquals(expected.taskDeleteReason, task.getDeleteReason());
    }

    @AfterEach
    void cleanupFlowableDeployments() {
        TenantContextHolder.clear();
        for (String deploymentId : deploymentIds) {
            repositoryService.deleteDeployment(deploymentId, true);
        }
        deploymentIds.clear();
    }

    private static final class Fixture {
        private final Long planId;
        private final String processInstanceId;
        private final String startTaskId;

        private Fixture(Long planId, String processInstanceId, String startTaskId) {
            this.planId = planId;
            this.processInstanceId = processInstanceId;
            this.startTaskId = startTaskId;
        }
    }

    private static final class HistoryState {
        private final String processId;
        private final String processDefinitionId;
        private final Date processStartTime;
        private final Date processEndTime;
        private final String processDeleteReason;
        private final String taskId;
        private final String taskDefinitionKey;
        private final Date taskStartTime;
        private final Date taskEndTime;
        private final String taskDeleteReason;

        private HistoryState(String processId, String processDefinitionId, Date processStartTime,
                             Date processEndTime, String processDeleteReason, String taskId,
                             String taskDefinitionKey, Date taskStartTime, Date taskEndTime,
                             String taskDeleteReason) {
            this.processId = processId;
            this.processDefinitionId = processDefinitionId;
            this.processStartTime = processStartTime;
            this.processEndTime = processEndTime;
            this.processDeleteReason = processDeleteReason;
            this.taskId = taskId;
            this.taskDefinitionKey = taskDefinitionKey;
            this.taskStartTime = taskStartTime;
            this.taskEndTime = taskEndTime;
            this.taskDeleteReason = taskDeleteReason;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FlowableTestConfiguration {

        @Bean
        SpringProcessEngineConfiguration processEngineConfiguration(DataSource dataSource,
                                                                     PlatformTransactionManager transactionManager,
                                                                     ApplicationContext applicationContext,
                                                                     BpmTaskEventListener listener) {
            SpringProcessEngineConfiguration configuration = new SpringProcessEngineConfiguration();
            configuration.setDataSource(dataSource);
            configuration.setTransactionManager(transactionManager);
            configuration.setApplicationContext(applicationContext);
            configuration.setDatabaseSchemaUpdate("true");
            configuration.setAsyncExecutorActivate(false);
            configuration.setEventListeners(Collections.singletonList(listener));
            return configuration;
        }

        @Bean
        ProcessEngine processEngine(SpringProcessEngineConfiguration configuration) {
            return configuration.buildProcessEngine();
        }

        @Bean(name = "taskService")
        Object taskServiceBridge(ObjectProvider<BpmTaskServiceImpl> bpmTaskServiceProvider,
                                  @org.springframework.beans.factory.annotation.Qualifier("flowableTaskService") TaskService flowableTaskService) {
            return Proxy.newProxyInstance(ProjectPlanApprovalFlowableMySqlIT.class.getClassLoader(),
                    new Class<?>[]{BpmTaskService.class, TaskService.class}, (proxy, method, args) -> {
                        Object target = method.getDeclaringClass() == TaskService.class
                                ? flowableTaskService : bpmTaskServiceProvider.getObject();
                        if (method.getDeclaringClass() == BpmTaskService.class
                                && ("processTaskCreated".equals(method.getName())
                                || "processTaskAssigned".equals(method.getName()))) {
                            return null;
                        }
                        return method.invoke(target, args);
                    });
        }

        @Bean
        RepositoryService repositoryService(ProcessEngine processEngine) {
            return processEngine.getRepositoryService();
        }

        @Bean
        RuntimeService runtimeService(ProcessEngine processEngine) {
            return processEngine.getRuntimeService();
        }

        @Bean(name = "flowableTaskService")
        TaskService flowableTaskService(ProcessEngine processEngine) {
            return processEngine.getTaskService();
        }

        @Bean
        HistoryService historyService(ProcessEngine processEngine) {
            return processEngine.getHistoryService();
        }

        @Bean
        ManagementService managementService(ProcessEngine processEngine) {
            return processEngine.getManagementService();
        }
    }

    @Resource
    private BpmProcessInstanceService processInstanceService;
    @MockBean
    private BpmProcessInstanceCopyService processInstanceCopyService;
    @MockBean
    private BpmModelService modelService;
    @MockBean
    private BpmMessageService messageService;
    @MockBean
    private BpmFormService formService;
    @MockBean
    private cn.iocoder.yudao.module.system.api.user.AdminUserApi adminUserApi;
    @MockBean
    private cn.iocoder.yudao.module.system.api.dept.DeptApi deptApi;
    @MockBean
    private ProjectCustomIndexService customIndexService;
    @MockBean
    private cn.iocoder.yudao.module.bpm.framework.flowable.core.event.BpmProcessInstanceEventPublisher processInstanceEventPublisher;
    @MockBean
    private cn.iocoder.yudao.module.bpm.dal.redis.BpmProcessIdRedisDAO processIdRedisDAO;
    @MockBean
    private cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker taskCandidateInvoker;

}
