package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.convert.task.BpmProcessInstanceConvert;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import org.flowable.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectApplicationApprovalEventListenerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectCostApplyApprovalEventListener costApplyApprovalEventListener;
    @InjectMocks
    private ProjectMaterialRequisitionApprovalEventListener materialRequisitionApprovalEventListener;
    @InjectMocks
    private ProjectPlanApprovalEventListener planApprovalEventListener;

    @Mock
    private ProjectApplicationApprovalService projectApplicationApprovalService;
    @Mock
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Mock
    private ProjectPlanApprovalService projectPlanApprovalService;

    @Test
    void testCostApplyApproved_callsApprovalService() {
        String processInstanceId = "cost-process-1";
        String approvalOpinion = "费用合理";

        BpmProcessInstanceStatusEvent event = buildEvent("project_cost_apply", processInstanceId,
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()).setOriginalReason(approvalOpinion);
        costApplyApprovalEventListener.onApplicationEvent(event);

        verify(projectApplicationApprovalService).approveCostApply(processInstanceId, 30L, approvalOpinion);
        verifyNoMoreInteractions(projectApplicationApprovalService);
    }

    @Test
    void testCostApplyApproved_delegateFailurePropagates() {
        String processInstanceId = "cost-process-1";
        RuntimeException failure = new RuntimeException("cost approval failed");
        doThrow(failure).when(projectApplicationApprovalService)
                .approveCostApply(processInstanceId, 30L, null);

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> costApplyApprovalEventListener.onApplicationEvent(buildEvent("project_cost_apply",
                        processInstanceId, BpmProcessInstanceStatusEnum.APPROVE.getStatus())));

        assertSame(failure, actual);
    }

    @Test
    void testCostApplyRejected_callsApprovalService() {
        String processInstanceId = "cost-process-1";
        String originalReason = "预算超限";

        BpmProcessInstanceStatusEvent event = buildEvent("project_cost_apply", processInstanceId,
                BpmProcessInstanceStatusEnum.REJECT.getStatus())
                .setReason("审批不通过任务，原因：" + originalReason)
                .setOriginalReason(originalReason);
        costApplyApprovalEventListener.onApplicationEvent(event);

        verify(projectApplicationApprovalService).rejectCostApply(processInstanceId, 30L, originalReason);
        verifyNoMoreInteractions(projectApplicationApprovalService);
    }

    @Test
    void testCostApplyConfiguredProcessKey_callsApprovalService() {
        String processInstanceId = "cost-process-custom";
        when(projectApplicationProcessConfigService.matchesCostApplyProcessKey("custom_cost_flow")).thenReturn(true);

        costApplyApprovalEventListener.onApplicationEvent(buildEvent("custom_cost_flow", processInstanceId,
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()));

        verify(projectApplicationApprovalService).approveCostApply(processInstanceId, 30L, null);
    }

    @Test
    void testCostApplyRunning_ignored() {
        costApplyApprovalEventListener.onApplicationEvent(buildEvent("project_cost_apply", "cost-process-1",
                BpmProcessInstanceStatusEnum.RUNNING.getStatus()));

        verifyNoInteractions(projectApplicationApprovalService);
    }

    @Test
    void testCostApplyOtherProcess_ignored() {
        costApplyApprovalEventListener.onApplicationEvent(buildEvent("project_material_requisition", "process-1",
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()));

        verifyNoInteractions(projectApplicationApprovalService);
    }

    @Test
    void testMaterialRequisitionApproved_callsApprovalService() {
        String processInstanceId = "material-process-1";
        String approvalOpinion = "同意领料";

        BpmProcessInstanceStatusEvent event = buildEvent("project_material_requisition", processInstanceId,
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()).setOriginalReason(approvalOpinion);
        materialRequisitionApprovalEventListener.onApplicationEvent(event);

        verify(projectApplicationApprovalService).approveMaterialRequisition(processInstanceId, 30L,
                approvalOpinion);
        verifyNoMoreInteractions(projectApplicationApprovalService);
    }

    @Test
    void testMaterialRequisitionApproved_delegateFailurePropagates() {
        String processInstanceId = "material-process-1";
        RuntimeException failure = new RuntimeException("material approval failed");
        doThrow(failure).when(projectApplicationApprovalService)
                .approveMaterialRequisition(processInstanceId, 30L, null);

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> materialRequisitionApprovalEventListener.onApplicationEvent(
                        buildEvent("project_material_requisition", processInstanceId,
                                BpmProcessInstanceStatusEnum.APPROVE.getStatus())));

        assertSame(failure, actual);
    }

    @Test
    void testMaterialRequisitionRejected_callsApprovalService() {
        String processInstanceId = "material-process-1";
        String originalReason = "库存用途不符";

        BpmProcessInstanceStatusEvent event = buildEvent("project_material_requisition", processInstanceId,
                BpmProcessInstanceStatusEnum.REJECT.getStatus())
                .setReason("审批不通过任务，原因：" + originalReason)
                .setOriginalReason(originalReason);
        materialRequisitionApprovalEventListener.onApplicationEvent(event);

        verify(projectApplicationApprovalService).rejectMaterialRequisition(processInstanceId, 30L,
                originalReason);
        verifyNoMoreInteractions(projectApplicationApprovalService);
    }

    @Test
    void testMaterialRequisitionConfiguredProcessKey_callsApprovalService() {
        String processInstanceId = "material-process-custom";
        when(projectApplicationProcessConfigService.matchesMaterialRequisitionProcessKey("custom_material_flow"))
                .thenReturn(true);

        materialRequisitionApprovalEventListener.onApplicationEvent(buildEvent("custom_material_flow",
                processInstanceId, BpmProcessInstanceStatusEnum.APPROVE.getStatus()));

        verify(projectApplicationApprovalService).approveMaterialRequisition(processInstanceId, 30L, null);
    }

    @Test
    void testMaterialRequisitionCancel_ignored() {
        materialRequisitionApprovalEventListener.onApplicationEvent(buildEvent("project_material_requisition",
                "material-process-1", BpmProcessInstanceStatusEnum.CANCEL.getStatus()));

        verifyNoInteractions(projectApplicationApprovalService);
    }

    @Test
    void testMaterialRequisitionOtherProcess_ignored() {
        materialRequisitionApprovalEventListener.onApplicationEvent(buildEvent("project_cost_apply", "process-1",
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()));

        verifyNoInteractions(projectApplicationApprovalService);
    }

    @Test
    void testPlanApprovalApproved_callsPlanApprovalService() {
        String processInstanceId = "plan-process-1";
        String approvalOpinion = "同意，按计划执行";

        BpmProcessInstanceStatusEvent event = buildEvent("project_plan_approval", processInstanceId,
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()).setOriginalReason(approvalOpinion);
        planApprovalEventListener.onApplicationEvent(event);

        verify(projectPlanApprovalService).approvePlanApproval(processInstanceId, 30L, approvalOpinion);
    }

    @Test
    void testPlanApprovalApproved_delegateFailurePropagates() {
        String processInstanceId = "plan-process-1";
        RuntimeException failure = new RuntimeException("plan approval failed");
        doThrow(failure).when(projectPlanApprovalService)
                .approvePlanApproval(processInstanceId, 30L, null);

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> planApprovalEventListener.onApplicationEvent(buildEvent("project_plan_approval",
                        processInstanceId, BpmProcessInstanceStatusEnum.APPROVE.getStatus())));

        assertSame(failure, actual);
    }

    @Test
    void testPlanApprovalRejected_callsPlanApprovalService() {
        String processInstanceId = "plan-process-1";

        BpmProcessInstanceStatusEvent event = buildEvent("project_plan_approval", processInstanceId,
                BpmProcessInstanceStatusEnum.REJECT.getStatus())
                .setReason("审批不通过任务，原因：预算超限")
                .setOriginalReason("预算超限");
        planApprovalEventListener.onApplicationEvent(event);

        verify(projectPlanApprovalService).rejectPlanApproval(processInstanceId, 30L, "预算超限");
        verifyNoMoreInteractions(projectPlanApprovalService);
    }

    @Test
    void testPlanApprovalRejected_preservesOriginalFiveHundredCharacterReasonAfterBpmWrap() {
        String processInstanceId = "plan-process-1";
        String originalReason = String.join("", Collections.nCopies(500, "驳"));
        String wrappedReason = "审批不通过任务，原因：" + originalReason;
        ProcessInstance processInstance = mock(ProcessInstance.class);
        Map<String, Object> processVariables = new HashMap<>();
        processVariables.put(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID, 30L);
        processVariables.put(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_ORIGINAL_REASON, originalReason);
        when(processInstance.getId()).thenReturn(processInstanceId);
        when(processInstance.getProcessDefinitionKey()).thenReturn("project_plan_approval");
        when(processInstance.getProcessVariables()).thenReturn(processVariables);
        BpmProcessInstanceStatusEvent event = BpmProcessInstanceConvert.INSTANCE.buildProcessInstanceStatusEvent(
                this, processInstance, BpmProcessInstanceStatusEnum.REJECT.getStatus(), wrappedReason);

        planApprovalEventListener.onApplicationEvent(event);

        assertEquals(wrappedReason, event.getReason());
        assertEquals(originalReason, event.getOriginalReason());
        assertEquals(30L, event.getOperatorUserId());
        verify(projectPlanApprovalService).rejectPlanApproval(processInstanceId, 30L, originalReason);
    }

    @Test
    void testPlanApprovalConfiguredProcessKey_callsPlanApprovalService() {
        String processInstanceId = "plan-process-custom";
        when(projectApplicationProcessConfigService.matchesPlanApprovalProcessKey("custom_plan_flow")).thenReturn(true);

        planApprovalEventListener.onApplicationEvent(buildEvent("custom_plan_flow", processInstanceId,
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()));

        verify(projectPlanApprovalService).approvePlanApproval(processInstanceId, 30L, null);
    }

    @Test
    void testPlanApprovalOtherProcess_ignored() {
        planApprovalEventListener.onApplicationEvent(buildEvent("project_cost_apply", "process-1",
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()));

        verifyNoInteractions(projectPlanApprovalService);
    }

    private BpmProcessInstanceStatusEvent buildEvent(String processDefinitionKey, String processInstanceId,
            Integer status) {
        return new BpmProcessInstanceStatusEvent(this)
                .setProcessDefinitionKey(processDefinitionKey)
                .setId(processInstanceId)
                .setStatus(status)
                .setOperatorUserId(30L);
    }

}
