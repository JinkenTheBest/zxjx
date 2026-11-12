package cn.iocoder.yudao.module.bpm.service.task;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRejectReqVO;
import cn.iocoder.yudao.module.bpm.convert.task.BpmProcessInstanceConvert;
import cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO;
import cn.iocoder.yudao.module.bpm.enums.definition.BpmAutoApproveTypeEnum;
import cn.iocoder.yudao.module.bpm.enums.definition.BpmUserTaskTimeoutHandlerTypeEnum;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.bpm.enums.task.BpmReasonEnum;
import cn.iocoder.yudao.module.bpm.enums.task.BpmTaskStatusEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.event.BpmProcessInstanceEventPublisher;
import cn.iocoder.yudao.module.bpm.service.definition.BpmModelService;
import cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService;
import cn.iocoder.yudao.module.bpm.service.message.BpmMessageService;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ActivityInstance;
import org.flowable.engine.runtime.ActivityInstanceQuery;
import org.flowable.engine.runtime.Execution;
import org.flowable.engine.runtime.ExecutionQuery;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.runtime.ProcessInstanceQuery;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstanceQuery;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.bpm.enums.ErrorCodeConstants.TASK_OPERATE_FAIL_ASSIGN_NOT_SELF;
import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants.START_USER_NODE_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BpmProcessInstanceOperatorPropagationTest extends BaseMockitoUnitTest {

    private static final String TASK_ID = "task-1";
    private static final String PROCESS_INSTANCE_ID = "process-1";
    private static final String PARENT_PROCESS_INSTANCE_ID = "parent-process-1";
    private static final String PROCESS_DEFINITION_ID = "definition-1";
    private static final Long OPERATOR_USER_ID = 30L;
    private static final Long EXISTING_OPERATOR_USER_ID = 20L;
    private static final String APPROVE_REASON = "human approved";
    private static final String REJECT_REASON = "human rejected";

    @InjectMocks
    private BpmProcessInstanceServiceImpl processInstanceService;

    @Mock
    private RuntimeService runtimeService;

    @Mock
    private HistoryService historyService;

    @Spy
    @InjectMocks
    private BpmTaskServiceImpl bpmTaskService;

    @Mock
    private TaskService flowableTaskService;

    @Mock
    private BpmProcessInstanceService taskProcessInstanceService;

    @Mock
    private BpmModelService modelService;

    @Mock
    private BpmProcessDefinitionService bpmProcessDefinitionService;

    @Mock
    private BpmTaskService taskService;

    @Mock
    private BpmMessageService messageService;

    @Mock
    private BpmProcessInstanceEventPublisher processInstanceEventPublisher;

    @Mock
    private org.springframework.context.ApplicationEventPublisher applicationEventPublisher;

    @Test
    void testRecordProcessInstanceOperator_writesDeterministicProcessVariable() {
        processInstanceService.recordProcessInstanceOperator(PROCESS_INSTANCE_ID, OPERATOR_USER_ID);

        verify(runtimeService).setVariable(eq(PROCESS_INSTANCE_ID),
                eq(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID), eq(OPERATOR_USER_ID));
    }

    @Test
    void testRecordProcessInstanceOperator_nullUserIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> processInstanceService.recordProcessInstanceOperator(PROCESS_INSTANCE_ID, null));

        verifyNoInteractions(runtimeService);
    }

    @Test
    void testClearProcessInstanceOperator_removesDeterministicProcessVariable() {
        processInstanceService.clearProcessInstanceOperator(PROCESS_INSTANCE_ID);

        verify(runtimeService).removeVariable(eq(PROCESS_INSTANCE_ID),
                eq(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID));
    }

    @Test
    void testValidateTask_wrongHumanUserIsRejected() {
        Task task = mock(Task.class);
        when(task.getAssignee()).thenReturn(String.valueOf(OPERATOR_USER_ID));
        doReturn(task).when(bpmTaskService).getTask(TASK_ID);

        assertServiceException(() -> bpmTaskService.validateTask(EXISTING_OPERATOR_USER_ID, TASK_ID),
                TASK_OPERATE_FAIL_ASSIGN_NOT_SELF);
    }

    @Test
    void testBuildProcessInstanceStatusEvent_readsOperatorFromProcessVariables() {
        ProcessInstance instance = mock(ProcessInstance.class);
        when(instance.getId()).thenReturn(PROCESS_INSTANCE_ID);
        when(instance.getProcessDefinitionKey()).thenReturn("project_plan_approval");
        when(instance.getBusinessKey()).thenReturn("100");
        when(instance.getProcessVariables()).thenReturn(Collections.singletonMap(
                BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID, OPERATOR_USER_ID));

        BpmProcessInstanceStatusEvent event = BpmProcessInstanceConvert.INSTANCE
                .buildProcessInstanceStatusEvent(this, instance, 2, "approved");

        assertEquals(OPERATOR_USER_ID, event.getOperatorUserId());
    }

    @Test
    void testBuildProcessInstanceStatusEvent_withoutOperatorKeepsNullActor() {
        ProcessInstance instance = mock(ProcessInstance.class);
        when(instance.getId()).thenReturn(PROCESS_INSTANCE_ID);
        when(instance.getProcessDefinitionKey()).thenReturn("project_plan_approval");
        when(instance.getBusinessKey()).thenReturn("100");
        when(instance.getProcessVariables()).thenReturn(Collections.emptyMap());

        BpmProcessInstanceStatusEvent event = BpmProcessInstanceConvert.INSTANCE
                .buildProcessInstanceStatusEvent(this, instance, 2, "approved");

        assertNull(event.getOperatorUserId());
    }

    @Test
    void testApproveTask_recordsOperatorBeforeCompletingTask() {
        prepareApproveTask(OPERATOR_USER_ID);

        bpmTaskService.approveTask(OPERATOR_USER_ID,
                new BpmTaskApproveReqVO().setId(TASK_ID).setReason(APPROVE_REASON));

        InOrder inOrder = inOrder(taskProcessInstanceService, runtimeService, flowableTaskService);
        inOrder.verify(taskProcessInstanceService)
                .recordProcessInstanceOperator(PROCESS_INSTANCE_ID, OPERATOR_USER_ID);
        inOrder.verify(runtimeService).setVariables(eq(PROCESS_INSTANCE_ID),
                org.mockito.ArgumentMatchers.argThat(BpmProcessInstanceOperatorPropagationTest::hasHumanApproveContext));
        inOrder.verify(flowableTaskService).complete(eq(TASK_ID),
                org.mockito.ArgumentMatchers.argThat(BpmProcessInstanceOperatorPropagationTest::hasHumanApproveContext), eq(true));
    }

    @Test
    void testApproveTask_businessAuthorityOverridesClientBeforeWritingAndCompleting() {
        prepareApproveTask(OPERATOR_USER_ID);
        org.mockito.Mockito.doAnswer(call -> {
            cn.iocoder.yudao.module.bpm.api.event.BpmTaskApproveBeforeEvent event = call.getArgument(0);
            event.getAuthoritativeVariables().put("amount", new java.math.BigDecimal("3.71"));
            return null;
        }).when(applicationEventPublisher).publishEvent(any(cn.iocoder.yudao.module.bpm.api.event.BpmTaskApproveBeforeEvent.class));
        bpmTaskService.approveTask(OPERATOR_USER_ID, new BpmTaskApproveReqVO().setId(TASK_ID)
                .setReason(APPROVE_REASON).setVariables(Collections.singletonMap("amount", new java.math.BigDecimal("999"))));
        verify(runtimeService).setVariables(eq(PROCESS_INSTANCE_ID),argThat(variables ->
                new java.math.BigDecimal("3.71").equals(variables.get("amount")) && hasHumanApproveContext(new HashMap<>(variables))));
        verify(flowableTaskService).complete(eq(TASK_ID),argThat(variables ->
                new java.math.BigDecimal("3.71").equals(variables.get("amount")) && hasHumanApproveContext(variables)),eq(true));
    }

    @Test
    void testApproveTask_nullUserClearsOperatorBeforeCompletingTask() {
        prepareApproveTask(null);

        bpmTaskService.approveTask(null,
                new BpmTaskApproveReqVO().setId(TASK_ID).setReason("automatic approved"));

        verify(taskProcessInstanceService, never()).recordProcessInstanceOperator(anyString(), any());
        InOrder inOrder = inOrder(taskProcessInstanceService, runtimeService, flowableTaskService);
        inOrder.verify(taskProcessInstanceService).clearProcessInstanceOperator(PROCESS_INSTANCE_ID);
        inOrder.verify(runtimeService).setVariables(eq(PROCESS_INSTANCE_ID),
                org.mockito.ArgumentMatchers.argThat(BpmProcessInstanceOperatorPropagationTest::hasNoOperator));
        inOrder.verify(flowableTaskService).complete(eq(TASK_ID),
                org.mockito.ArgumentMatchers.argThat(BpmProcessInstanceOperatorPropagationTest::hasNoOperator), eq(true));
    }

    @Test
    void testRejectTask_recordsOperatorBeforeMovingProcessToEnd() {
        ProcessInstance instance = prepareRejectTask(OPERATOR_USER_ID);

        bpmTaskService.rejectTask(OPERATOR_USER_ID,
                new BpmTaskRejectReqVO().setId(TASK_ID).setReason(REJECT_REASON));

        InOrder inOrder = inOrder(taskProcessInstanceService, bpmTaskService);
        inOrder.verify(taskProcessInstanceService)
                .recordProcessInstanceOperator(PROCESS_INSTANCE_ID, OPERATOR_USER_ID);
        inOrder.verify(taskProcessInstanceService).updateProcessInstanceReject(instance, REJECT_REASON);
        inOrder.verify(bpmTaskService).moveTaskToEnd(eq(PROCESS_INSTANCE_ID), anyString());
    }

    @Test
    void testRejectTask_nullUserClearsOperatorBeforeMovingProcessToEnd() {
        ProcessInstance instance = prepareRejectTask(null);

        bpmTaskService.rejectTask(null, new BpmTaskRejectReqVO().setId(TASK_ID).setReason("auto rejected"));

        verify(taskProcessInstanceService, never()).recordProcessInstanceOperator(anyString(), any());
        InOrder inOrder = inOrder(taskProcessInstanceService, bpmTaskService);
        inOrder.verify(taskProcessInstanceService).clearProcessInstanceOperator(PROCESS_INSTANCE_ID);
        inOrder.verify(taskProcessInstanceService).updateProcessInstanceReject(instance, "auto rejected");
        inOrder.verify(bpmTaskService).moveTaskToEnd(eq(PROCESS_INSTANCE_ID), anyString());
    }

    @Test
    void testProcessTaskAssigned_autoDedupUsesNullActorAndClearsBeforeComplete() {
        Task task = prepareApproveTask(null);
        when(task.getAssignee()).thenReturn(String.valueOf(OPERATOR_USER_ID));
        BpmProcessDefinitionInfoDO processDefinitionInfo = new BpmProcessDefinitionInfoDO();
        processDefinitionInfo.setAutoApprovalType(BpmAutoApproveTypeEnum.APPROVE_ALL.getType());
        when(bpmProcessDefinitionService.getProcessDefinitionInfo(PROCESS_DEFINITION_ID))
                .thenReturn(processDefinitionInfo);
        HistoricTaskInstanceQuery approvedTaskQuery = mock(HistoricTaskInstanceQuery.class);
        when(historyService.createHistoricTaskInstanceQuery()).thenReturn(approvedTaskQuery);
        when(approvedTaskQuery.processInstanceId(PROCESS_INSTANCE_ID)).thenReturn(approvedTaskQuery);
        when(approvedTaskQuery.taskVariableValueEquals(BpmnVariableConstants.TASK_VARIABLE_STATUS,
                BpmTaskStatusEnum.APPROVE.getStatus())).thenReturn(approvedTaskQuery);
        when(approvedTaskQuery.finished()).thenReturn(approvedTaskQuery);
        when(approvedTaskQuery.taskAssignee(String.valueOf(OPERATOR_USER_ID))).thenReturn(approvedTaskQuery);
        when(approvedTaskQuery.count()).thenReturn(1L);

        TransactionSynchronizationManager.initSynchronization();
        try (MockedStatic<SpringUtil> springUtil = mockStatic(SpringUtil.class)) {
            springUtil.when(() -> SpringUtil.getBean(BpmTaskServiceImpl.class)).thenReturn(bpmTaskService);
            bpmTaskService.processTaskAssigned(task);
            List<TransactionSynchronization> synchronizations =
                    TransactionSynchronizationManager.getSynchronizations();
            assertEquals(1, synchronizations.size());
            synchronizations.get(0).afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(bpmTaskService).approveTask(isNull(), argThat(request -> Objects.equals(TASK_ID, request.getId())
                && Objects.equals(BpmAutoApproveTypeEnum.APPROVE_ALL.getName(), request.getReason())));
        InOrder inOrder = inOrder(taskProcessInstanceService, runtimeService, flowableTaskService);
        inOrder.verify(taskProcessInstanceService).clearProcessInstanceOperator(PROCESS_INSTANCE_ID);
        inOrder.verify(runtimeService).setVariables(eq(PROCESS_INSTANCE_ID),
                argThat(BpmProcessInstanceOperatorPropagationTest::hasNoOperator));
        inOrder.verify(flowableTaskService).complete(eq(TASK_ID),
                argThat(BpmProcessInstanceOperatorPropagationTest::hasNoOperator), eq(true));
    }

    @Test
    void testProcessTaskTimeout_autoApproveUsesNullActorAndClearsBeforeComplete() {
        Task task = prepareApproveTask(null);
        doReturn(Collections.singletonList(task)).when(bpmTaskService)
                .getRunningTaskListByProcessInstanceId(PROCESS_INSTANCE_ID, true, START_USER_NODE_ID);

        bpmTaskService.processTaskTimeout(PROCESS_INSTANCE_ID, START_USER_NODE_ID,
                BpmUserTaskTimeoutHandlerTypeEnum.APPROVE.getType());

        verify(bpmTaskService).approveTask(isNull(), argThat(request -> Objects.equals(TASK_ID, request.getId())
                && Objects.equals(BpmReasonEnum.TIMEOUT_APPROVE.getReason(), request.getReason())));
        InOrder inOrder = inOrder(taskProcessInstanceService, runtimeService, flowableTaskService);
        inOrder.verify(taskProcessInstanceService).clearProcessInstanceOperator(PROCESS_INSTANCE_ID);
        inOrder.verify(runtimeService).setVariables(eq(PROCESS_INSTANCE_ID),
                argThat(BpmProcessInstanceOperatorPropagationTest::hasNoOperator));
        inOrder.verify(flowableTaskService).complete(eq(TASK_ID),
                argThat(BpmProcessInstanceOperatorPropagationTest::hasNoOperator), eq(true));
    }

    @Test
    void testProcessTaskTimeout_autoRejectUsesNullActorAndClearsBeforeMoveToEnd() {
        Task task = mockTask("review-task");
        ProcessInstance instance = prepareRejectTask(null, task);
        doReturn(Collections.singletonList(task)).when(bpmTaskService)
                .getRunningTaskListByProcessInstanceId(PROCESS_INSTANCE_ID, true, "review-task");

        bpmTaskService.processTaskTimeout(PROCESS_INSTANCE_ID, "review-task",
                BpmUserTaskTimeoutHandlerTypeEnum.REJECT.getType());

        verify(bpmTaskService).rejectTask(isNull(), argThat(request -> Objects.equals(TASK_ID, request.getId())
                && Objects.equals(BpmReasonEnum.REJECT_TASK.getReason(), request.getReason())));
        InOrder inOrder = inOrder(taskProcessInstanceService, bpmTaskService);
        inOrder.verify(taskProcessInstanceService).clearProcessInstanceOperator(PROCESS_INSTANCE_ID);
        inOrder.verify(taskProcessInstanceService)
                .updateProcessInstanceReject(instance, BpmReasonEnum.REJECT_TASK.getReason());
        inOrder.verify(bpmTaskService).moveTaskToEnd(eq(PROCESS_INSTANCE_ID), anyString());
    }

    @Test
    void testProcessChildProcessTimeout_clearsChildOperatorBeforeMoveToEnd() {
        String childProcessInstanceId = "child-process-1";
        ActivityInstance activityInstance = mock(ActivityInstance.class);
        when(activityInstance.getCalledProcessInstanceId()).thenReturn(childProcessInstanceId);
        ActivityInstanceQuery activityInstanceQuery = mock(ActivityInstanceQuery.class);
        when(runtimeService.createActivityInstanceQuery()).thenReturn(activityInstanceQuery);
        when(activityInstanceQuery.processInstanceId(PROCESS_INSTANCE_ID)).thenReturn(activityInstanceQuery);
        when(activityInstanceQuery.activityId("child-task")).thenReturn(activityInstanceQuery);
        when(activityInstanceQuery.list()).thenReturn(Collections.singletonList(activityInstance));
        doNothing().when(bpmTaskService).moveTaskToEnd(childProcessInstanceId,
                BpmReasonEnum.TIMEOUT_APPROVE.getReason());

        bpmTaskService.processChildProcessTimeout(PROCESS_INSTANCE_ID, "child-task");

        InOrder inOrder = inOrder(taskProcessInstanceService, bpmTaskService);
        inOrder.verify(taskProcessInstanceService).clearProcessInstanceOperator(childProcessInstanceId);
        inOrder.verify(bpmTaskService).moveTaskToEnd(childProcessInstanceId,
                BpmReasonEnum.TIMEOUT_APPROVE.getReason());
    }

    @Test
    void testChildProcessReject_clearsParentOperatorBeforeRejectAndEnd() {
        ProcessInstance childProcessInstance = mock(ProcessInstance.class);
        Map<String, Object> childVariables = new HashMap<>();
        childVariables.put(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_STATUS,
                BpmProcessInstanceStatusEnum.REJECT.getStatus());
        childVariables.put(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_REASON, "child rejected");
        when(childProcessInstance.getProcessVariables()).thenReturn(childVariables);
        when(childProcessInstance.getSuperExecutionId()).thenReturn("super-execution-1");
        when(childProcessInstance.getId()).thenReturn("child-process-1");
        when(childProcessInstance.getStartUserId()).thenReturn("1");

        Execution parentExecution = mock(Execution.class);
        when(parentExecution.getProcessInstanceId()).thenReturn(PARENT_PROCESS_INSTANCE_ID);
        ExecutionQuery executionQuery = mock(ExecutionQuery.class);
        when(runtimeService.createExecutionQuery()).thenReturn(executionQuery);
        when(executionQuery.executionId("super-execution-1")).thenReturn(executionQuery);
        when(executionQuery.singleResult()).thenReturn(parentExecution);
        ProcessInstance parentProcessInstance = mock(ProcessInstance.class);
        when(parentProcessInstance.getId()).thenReturn(PARENT_PROCESS_INSTANCE_ID);
        when(parentProcessInstance.getProcessInstanceId()).thenReturn(PARENT_PROCESS_INSTANCE_ID);
        ProcessInstanceQuery processInstanceQuery = mock(ProcessInstanceQuery.class);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(processInstanceQuery);
        when(processInstanceQuery.includeProcessVariables()).thenReturn(processInstanceQuery);
        when(processInstanceQuery.processInstanceId(PARENT_PROCESS_INSTANCE_ID)).thenReturn(processInstanceQuery);
        when(processInstanceQuery.singleResult()).thenReturn(parentProcessInstance);

        TransactionSynchronizationManager.initSynchronization();
        try {
            processInstanceService.processProcessInstanceCompleted(childProcessInstance);
            List<TransactionSynchronization> synchronizations =
                    TransactionSynchronizationManager.getSynchronizations();
            assertEquals(1, synchronizations.size());
            synchronizations.get(0).afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        InOrder inOrder = inOrder(runtimeService, taskService);
        inOrder.verify(runtimeService).removeVariable(PARENT_PROCESS_INSTANCE_ID,
                BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID);
        inOrder.verify(runtimeService).setVariable(PARENT_PROCESS_INSTANCE_ID,
                BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_STATUS,
                BpmProcessInstanceStatusEnum.REJECT.getStatus());
        inOrder.verify(taskService).moveTaskToEnd(PARENT_PROCESS_INSTANCE_ID,
                BpmReasonEnum.REJECT_CHILD_PROCESS.getReason());
    }

    private Task prepareApproveTask(Long userId) {
        Task task = mockTask(START_USER_NODE_ID);
        ProcessInstance instance = mock(ProcessInstance.class);
        Map<String, Object> processVariables = userId == null
                ? Collections.singletonMap(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID,
                        EXISTING_OPERATOR_USER_ID)
                : Collections.emptyMap();
        when(instance.getProcessVariables()).thenReturn(processVariables);
        doReturn(task).when(bpmTaskService).getTask(TASK_ID);
        when(taskProcessInstanceService.getProcessInstance(PROCESS_INSTANCE_ID)).thenReturn(instance);
        when(modelService.getBpmnModelByDefinitionId(PROCESS_DEFINITION_ID))
                .thenReturn(createBpmnModel(START_USER_NODE_ID));
        return task;
    }

    private ProcessInstance prepareRejectTask(Long userId) {
        return prepareRejectTask(userId, mockTask("review-task"));
    }

    private ProcessInstance prepareRejectTask(Long userId, Task task) {
        ProcessInstance instance = mock(ProcessInstance.class);
        doReturn(task).when(bpmTaskService).getTask(TASK_ID);
        when(taskProcessInstanceService.getProcessInstance(PROCESS_INSTANCE_ID)).thenReturn(instance);
        BpmnModel model = createBpmnModel(task.getTaskDefinitionKey());
        when(modelService.getBpmnModelByDefinitionId(PROCESS_DEFINITION_ID)).thenReturn(model);
        doNothing().when(bpmTaskService).moveTaskToEnd(eq(PROCESS_INSTANCE_ID), anyString());
        return instance;
    }

    private static Task mockTask(String taskDefinitionKey) {
        Task task = mock(Task.class);
        when(task.getId()).thenReturn(TASK_ID);
        when(task.getProcessInstanceId()).thenReturn(PROCESS_INSTANCE_ID);
        when(task.getProcessDefinitionId()).thenReturn(PROCESS_DEFINITION_ID);
        when(task.getTaskDefinitionKey()).thenReturn(taskDefinitionKey);
        // 同一任务fixture供人工及自动动作使用；自动动作沿原策略不读取assignee。
        org.mockito.Mockito.lenient().when(task.getAssignee()).thenReturn(String.valueOf(OPERATOR_USER_ID));
        return task;
    }

    private static BpmnModel createBpmnModel(String taskDefinitionKey) {
        UserTask userTask = new UserTask();
        userTask.setId(taskDefinitionKey);
        org.flowable.bpmn.model.Process process = new org.flowable.bpmn.model.Process();
        process.setId("process");
        process.addFlowElement(userTask);
        BpmnModel bpmnModel = new BpmnModel();
        bpmnModel.addProcess(process);
        return bpmnModel;
    }

    private static boolean hasHumanApproveContext(Map<String, Object> variables) {
        return Objects.equals(OPERATOR_USER_ID,
                variables.get(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID))
                && Objects.equals(APPROVE_REASON,
                variables.get(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_ORIGINAL_REASON));
    }

    private static boolean hasNoOperator(Map<String, Object> variables) {
        return !variables.containsKey(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID);
    }

}
