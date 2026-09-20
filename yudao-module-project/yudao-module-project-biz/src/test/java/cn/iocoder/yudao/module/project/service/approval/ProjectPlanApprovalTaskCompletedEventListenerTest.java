package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.event.BpmTaskCompletedEvent;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.event.SimpleApplicationEventMulticaster;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectPlanApprovalTaskCompletedEventListenerTest extends BaseMockitoUnitTest {

    private static final String PLAN_PROCESS_KEY = "project_plan_approval";
    private static final String CUSTOM_PLAN_PROCESS_KEY = "custom_plan_approval";
    private static final String PROCESS_INSTANCE_ID = "plan-process-1";
    private static final String TASK_ID = "task-1";
    private static final String TASK_DEFINITION_KEY = "ApproveNode_1";
    private static final Long TENANT_ID = 7L;
    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 8, 13, 15, 0);

    @InjectMocks
    private ProjectPlanApprovalTaskCompletedEventListener listener;

    @Mock
    private ProjectPlanApprovalService projectPlanApprovalService;
    @Mock
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;

    @Test
    void onApplicationEvent_matchesDefaultProcessAndForwardsAllFields() {
        stubDefaultPlanProcessKey();
        BpmTaskCompletedEvent event = event(PLAN_PROCESS_KEY, "7");

        listener.onApplicationEvent(event);

        verify(projectPlanApprovalService).markFirstApprovalNodeCompleted(PROCESS_INSTANCE_ID, TASK_ID,
                TASK_DEFINITION_KEY, TENANT_ID, COMPLETED_AT);
    }

    @Test
    void onApplicationEvent_matchesConfiguredProcessKey() {
        when(projectApplicationProcessConfigService.matchesPlanApprovalProcessKey(CUSTOM_PLAN_PROCESS_KEY))
                .thenReturn(true);
        BpmTaskCompletedEvent event = event(CUSTOM_PLAN_PROCESS_KEY, "7");

        listener.onApplicationEvent(event);

        verify(projectPlanApprovalService).markFirstApprovalNodeCompleted(PROCESS_INSTANCE_ID, TASK_ID,
                TASK_DEFINITION_KEY, TENANT_ID, COMPLETED_AT);
    }

    @Test
    void onApplicationEvent_ignoresStartUserNodeEvenWhenSkipVariableWouldBePresent() {
        BpmTaskCompletedEvent event = event(PLAN_PROCESS_KEY, "7");
        event.setTaskDefinitionKey("StartUserNode");

        listener.onApplicationEvent(event);

        verifyNoInteractions(projectPlanApprovalService);
        verifyNoInteractions(projectApplicationProcessConfigService);
    }

    @Test
    void onApplicationEvent_ignoresNonMatchingProcessKeyWithoutSideEffects() {
        when(projectApplicationProcessConfigService.matchesPlanApprovalProcessKey("project_cost_apply"))
                .thenReturn(false);

        listener.onApplicationEvent(event("project_cost_apply", "7"));

        verifyNoInteractions(projectPlanApprovalService);
    }

    @Test
    void onApplicationEvent_propagatesServiceFailure() {
        stubDefaultPlanProcessKey();
        RuntimeException failure = new RuntimeException("marker failed");
        doThrow(failure).when(projectPlanApprovalService).markFirstApprovalNodeCompleted(PROCESS_INSTANCE_ID,
                TASK_ID, TASK_DEFINITION_KEY, TENANT_ID, COMPLETED_AT);

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> listener.onApplicationEvent(event(PLAN_PROCESS_KEY, "7")));

        assertSame(failure, thrown);
    }

    @Test
    void onApplicationEvent_rejectsMissingTenantWithoutCallingService() {
        stubDefaultPlanProcessKey();
        BpmTaskCompletedEvent event = event(PLAN_PROCESS_KEY, null);

        assertThrows(IllegalArgumentException.class, () -> listener.onApplicationEvent(event));

        verifyNoInteractions(projectPlanApprovalService);
    }

    @Test
    void onApplicationEvent_rejectsNonNumericTenantWithoutCallingService() {
        stubDefaultPlanProcessKey();
        BpmTaskCompletedEvent event = event(PLAN_PROCESS_KEY, "tenant-7");

        assertThrows(IllegalArgumentException.class, () -> listener.onApplicationEvent(event));

        verifyNoInteractions(projectPlanApprovalService);
    }

    @Test
    void springMulticaster_dispatchesCompletedEventSynchronously() {
        stubDefaultPlanProcessKey();
        SimpleApplicationEventMulticaster multicaster = new SimpleApplicationEventMulticaster();
        multicaster.addApplicationListener(listener);

        multicaster.multicastEvent(event(PLAN_PROCESS_KEY, "7"));

        verify(projectPlanApprovalService).markFirstApprovalNodeCompleted(PROCESS_INSTANCE_ID, TASK_ID,
                TASK_DEFINITION_KEY, TENANT_ID, COMPLETED_AT);
    }

    private void stubDefaultPlanProcessKey() {
        when(projectApplicationProcessConfigService.matchesPlanApprovalProcessKey(PLAN_PROCESS_KEY))
                .thenReturn(true);
    }

    private BpmTaskCompletedEvent event(String processDefinitionKey, String tenantId) {
        BpmTaskCompletedEvent event = new BpmTaskCompletedEvent(this);
        event.setProcessInstanceId(PROCESS_INSTANCE_ID);
        event.setTaskId(TASK_ID);
        event.setTaskDefinitionKey(TASK_DEFINITION_KEY);
        event.setProcessDefinitionKey(processDefinitionKey);
        event.setTenantId(tenantId);
        event.setCompletedAt(COMPLETED_AT);
        return event;
    }

}
