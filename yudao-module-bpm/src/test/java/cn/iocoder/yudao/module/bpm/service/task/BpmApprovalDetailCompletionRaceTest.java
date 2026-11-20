package cn.iocoder.yudao.module.bpm.service.task;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants;
import cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.history.HistoricProcessInstanceQuery;
import org.flowable.engine.impl.persistence.entity.HistoricProcessInstanceEntityImpl;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.Execution;
import org.flowable.task.api.Task;
import org.flowable.variable.service.impl.persistence.entity.HistoricVariableInstanceEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;
import java.util.Date;

import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_NEED_SIMULATE_TASK_IDS;
import static org.flowable.bpmn.constants.BpmnXMLConstants.ELEMENT_EVENT_END;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BpmApprovalDetailCompletionRaceTest extends BaseMockitoUnitTest {

    private static final String PROCESS_ID = "completed-concurrently";
    private static final String DEFINITION_ID = "approval-definition";
    private static final long USER_ID = 42L;

    @InjectMocks
    private BpmProcessInstanceServiceImpl instanceService;
    @Mock
    private RuntimeService runtimeService;
    @Mock
    private HistoryService historyService;
    @Mock
    private BpmProcessDefinitionService processDefinitionService;
    @Mock
    private BpmTaskService taskService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;
    @Mock
    private HistoricProcessInstanceQuery historyQuery;

    @BeforeEach
    void setUpRunningHistory() {
        when(historyService.createHistoricProcessInstanceQuery()).thenReturn(historyQuery);
        when(historyQuery.processInstanceId(PROCESS_ID)).thenReturn(historyQuery);
        when(historyQuery.includeProcessVariables()).thenReturn(historyQuery);
        ProcessDefinition definition = mock(ProcessDefinition.class);
        when(definition.getId()).thenReturn(DEFINITION_ID);
        when(processDefinitionService.getProcessDefinition(DEFINITION_ID)).thenReturn(definition);
    }

    @Test
    void returnsFinalHistoryWhenExecutionCompletesDuringDetailRead() {
        HistoricProcessInstance running = history(BpmProcessInstanceStatusEnum.RUNNING);
        HistoricProcessInstanceEntityImpl completed = history(BpmProcessInstanceStatusEnum.APPROVE);
        Date endTime = new Date(1780000000000L);
        completed.setEndTime(endTime);
        when(historyQuery.singleResult()).thenReturn(running, completed);
        when(runtimeService.getVariable(PROCESS_ID, PROCESS_INSTANCE_VARIABLE_NEED_SIMULATE_TASK_IDS))
                .thenThrow(new FlowableObjectNotFoundException(Execution.class));
        HistoricActivityInstance end = mock(HistoricActivityInstance.class);
        when(end.getId()).thenReturn("completed-end");
        when(end.getActivityType()).thenReturn(ELEMENT_EVENT_END);
        when(end.getStartTime()).thenReturn(endTime);
        when(end.getEndTime()).thenReturn(endTime);
        when(taskService.getActivityListByProcessInstanceId(PROCESS_ID))
                .thenReturn(Collections.emptyList()).thenReturn(Collections.singletonList(end));
        when(adminUserApi.getUserMap(anySet())).thenReturn(Collections.emptyMap());
        when(deptApi.getDeptMap(anySet())).thenReturn(Collections.emptyMap());

        BpmApprovalDetailRespVO detail = getApprovalDetail();

        assertEquals(BpmProcessInstanceStatusEnum.APPROVE.getStatus(), detail.getStatus());
        assertEquals(PROCESS_ID, detail.getProcessInstance().getId());
        assertEquals(BpmProcessInstanceStatusEnum.APPROVE.getStatus(), detail.getProcessInstance().getStatus());
        assertEquals("completed-end", detail.getActivityNodes().get(0).getId());
        assertNull(detail.getTodoTask());
        verify(runtimeService).getVariable(PROCESS_ID, PROCESS_INSTANCE_VARIABLE_NEED_SIMULATE_TASK_IDS);
    }

    @Test
    void propagatesMissingExecutionWhenHistoryHasNotEnded() {
        HistoricProcessInstance running = history(BpmProcessInstanceStatusEnum.RUNNING);
        when(historyQuery.singleResult()).thenReturn(running);
        FlowableObjectNotFoundException missing = new FlowableObjectNotFoundException(Execution.class);
        when(runtimeService.getVariable(PROCESS_ID, PROCESS_INSTANCE_VARIABLE_NEED_SIMULATE_TASK_IDS))
                .thenThrow(missing);

        assertSame(missing, assertThrows(FlowableObjectNotFoundException.class, this::getApprovalDetail));
    }

    @Test
    void propagatesUnrelatedMissingObjectWithoutRefreshingHistory() {
        HistoricProcessInstance running = history(BpmProcessInstanceStatusEnum.RUNNING);
        when(historyQuery.singleResult()).thenReturn(running);
        FlowableObjectNotFoundException missing = new FlowableObjectNotFoundException(Task.class);
        when(runtimeService.getVariable(PROCESS_ID, PROCESS_INSTANCE_VARIABLE_NEED_SIMULATE_TASK_IDS))
                .thenThrow(missing);

        assertSame(missing, assertThrows(FlowableObjectNotFoundException.class, this::getApprovalDetail));
        verify(historyQuery).singleResult();
    }

    private BpmApprovalDetailRespVO getApprovalDetail() {
        return instanceService.getApprovalDetail(USER_ID, new BpmApprovalDetailReqVO().setProcessInstanceId(PROCESS_ID));
    }

    private HistoricProcessInstanceEntityImpl history(BpmProcessInstanceStatusEnum status) {
        HistoricProcessInstanceEntityImpl instance = new HistoricProcessInstanceEntityImpl();
        instance.setId(PROCESS_ID);
        instance.setStartUserId(Long.toString(USER_ID));
        instance.setProcessDefinitionId(DEFINITION_ID);
        HistoricVariableInstanceEntity statusVariable = mock(HistoricVariableInstanceEntity.class);
        when(statusVariable.getId()).thenReturn("process-status");
        when(statusVariable.getName()).thenReturn(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_STATUS);
        when(statusVariable.getValue()).thenReturn(status.getStatus());
        instance.setQueryVariables(Collections.singletonList(statusVariable));
        return instance;
    }

}
