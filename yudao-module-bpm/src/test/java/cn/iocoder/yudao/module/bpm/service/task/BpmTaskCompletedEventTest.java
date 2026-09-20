package cn.iocoder.yudao.module.bpm.service.task;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.event.BpmTaskCompletedEvent;
import cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.listener.BpmTaskEventListener;
import cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEntityEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BpmTaskCompletedEventTest extends BaseMockitoUnitTest {

    private static final String PROCESS_INSTANCE_ID = "process-1";
    private static final String PROCESS_DEFINITION_ID = "definition-1";
    private static final String PROCESS_DEFINITION_KEY = "project_plan_approval";
    private static final String TASK_ID = "task-1";
    private static final String TASK_DEFINITION_KEY = "ApproveNode_1";
    private static final String TENANT_ID = "tenant-1";

    @InjectMocks
    private BpmTaskServiceImpl taskService;

    @Mock
    private BpmProcessInstanceService processInstanceService;
    @Mock
    private BpmProcessDefinitionService processDefinitionService;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @Test
    void processTaskCompleted_publishesTaskFieldsAndKeepsTaskAfterLookup() throws Exception {
        Task task = task(PROCESS_INSTANCE_ID, TASK_DEFINITION_KEY);
        ProcessDefinition processDefinition = processDefinition();
        ProcessInstance processInstance = processInstance();
        when(processInstanceService.getProcessInstance(PROCESS_INSTANCE_ID)).thenReturn(processInstance);
        when(processDefinitionService.getProcessDefinition(PROCESS_DEFINITION_ID)).thenReturn(processDefinition);
        when(processDefinitionService.getProcessDefinitionInfo(PROCESS_DEFINITION_ID))
                .thenReturn(new BpmProcessDefinitionInfoDO());

        taskService.processTaskCompleted(task);

        ArgumentCaptor<BpmTaskCompletedEvent> eventCaptor = ArgumentCaptor.forClass(BpmTaskCompletedEvent.class);
        verify(applicationEventPublisher).publishEvent((ApplicationEvent) eventCaptor.capture());
        BpmTaskCompletedEvent event = eventCaptor.getValue();
        assertEquals(PROCESS_INSTANCE_ID, event.getProcessInstanceId());
        assertEquals(PROCESS_DEFINITION_ID, event.getProcessDefinitionId());
        assertEquals(PROCESS_DEFINITION_KEY, event.getProcessDefinitionKey());
        assertEquals(TASK_ID, event.getTaskId());
        assertEquals(TASK_DEFINITION_KEY, event.getTaskDefinitionKey());
        assertEquals(TENANT_ID, event.getTenantId());
        verify(processDefinitionService).getProcessDefinitionInfo(PROCESS_DEFINITION_ID);
    }

    @Test
    void processTaskCompleted_publishesStartUserNodeEvent() {
        Task task = task(PROCESS_INSTANCE_ID, "StartUserNode");
        ProcessInstance processInstance = processInstance();
        ProcessDefinition processDefinition = processDefinition();
        when(processInstanceService.getProcessInstance(PROCESS_INSTANCE_ID)).thenReturn(processInstance);
        when(processDefinitionService.getProcessDefinition(PROCESS_DEFINITION_ID)).thenReturn(processDefinition);
        when(processDefinitionService.getProcessDefinitionInfo(PROCESS_DEFINITION_ID))
                .thenReturn(new BpmProcessDefinitionInfoDO());

        taskService.processTaskCompleted(task);

        verify(applicationEventPublisher).publishEvent((ApplicationEvent) any(BpmTaskCompletedEvent.class));
    }

    @Test
    void processTaskCompleted_publishesWhenRuntimeProcessHasAlreadyEnded() {
        Task task = task(PROCESS_INSTANCE_ID, TASK_DEFINITION_KEY);
        ProcessDefinition processDefinition = processDefinition();
        when(processInstanceService.getProcessInstance(PROCESS_INSTANCE_ID)).thenReturn(null);
        when(processDefinitionService.getProcessDefinition(PROCESS_DEFINITION_ID)).thenReturn(processDefinition);

        taskService.processTaskCompleted(task);

        verify(applicationEventPublisher).publishEvent((ApplicationEvent) any(BpmTaskCompletedEvent.class));
    }

    @Test
    void processTaskCompleted_propagatesEventFailureBeforeRuntimeNotification() {
        Task task = task(PROCESS_INSTANCE_ID, TASK_DEFINITION_KEY);
        ProcessDefinition processDefinition = processDefinition();
        RuntimeException failure = new RuntimeException("listener failed");
        when(processDefinitionService.getProcessDefinition(PROCESS_DEFINITION_ID)).thenReturn(processDefinition);
        org.mockito.Mockito.doThrow(failure).when(applicationEventPublisher)
                .publishEvent((ApplicationEvent) any(BpmTaskCompletedEvent.class));

        RuntimeException thrown = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> taskService.processTaskCompleted(task));

        org.junit.jupiter.api.Assertions.assertSame(failure, thrown);
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void taskEventListener_failsLoudWhenCompletedHandlerThrows() throws Exception {
        BpmTaskEventListener listener = new BpmTaskEventListener();
        BpmTaskService listenerTaskService = org.mockito.Mockito.mock(BpmTaskService.class);
        java.lang.reflect.Field taskServiceField = BpmTaskEventListener.class.getDeclaredField("taskService");
        taskServiceField.setAccessible(true);
        taskServiceField.set(listener, listenerTaskService);

        Task task = org.mockito.Mockito.mock(Task.class);
        when(task.getTenantId()).thenReturn("1");
        RuntimeException failure = new RuntimeException("listener failed");
        org.mockito.Mockito.doThrow(failure).when(listenerTaskService).processTaskCompleted(task);
        FlowableEngineEntityEvent event = org.mockito.Mockito.mock(FlowableEngineEntityEvent.class);
        when(event.getType()).thenReturn(FlowableEngineEventType.TASK_COMPLETED);
        when(event.getEntity()).thenReturn(task);

        RuntimeException thrown = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> listener.onEvent(event));

        assertSame(failure, thrown);
        assertTrue(listener.isFailOnException());
    }

    private Task task(String processInstanceId, String taskDefinitionKey) {
        Task task = org.mockito.Mockito.mock(Task.class);
        when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        when(task.getProcessDefinitionId()).thenReturn(PROCESS_DEFINITION_ID);
        when(task.getId()).thenReturn(TASK_ID);
        when(task.getTaskDefinitionKey()).thenReturn(taskDefinitionKey);
        when(task.getTenantId()).thenReturn(TENANT_ID);
        return task;
    }

    private ProcessDefinition processDefinition() {
        ProcessDefinition processDefinition = org.mockito.Mockito.mock(ProcessDefinition.class);
        when(processDefinition.getKey()).thenReturn(PROCESS_DEFINITION_KEY);
        return processDefinition;
    }

    private ProcessInstance processInstance() {
        ProcessInstance processInstance = org.mockito.Mockito.mock(ProcessInstance.class);
        when(processInstance.getProcessDefinitionId()).thenReturn(PROCESS_DEFINITION_ID);
        return processInstance;
    }

}
