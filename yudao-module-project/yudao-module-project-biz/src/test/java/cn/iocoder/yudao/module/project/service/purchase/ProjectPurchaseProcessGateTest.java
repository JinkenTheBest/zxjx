package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.event.BpmTaskApproveBeforeEvent;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.flowable.bpmn.model.*;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ProjectPurchaseProcessGateTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectPurchaseProcessGate gate;
    @Mock private BpmTaskCandidateInvoker taskCandidateInvoker;
    @Mock private AdminUserApi adminUserApi;
    @Mock private PermissionApi permissionApi;
    @Mock private RoleApi roleApi;
    @Mock private RepositoryService repositoryService;
    @Mock private ProjectPlanApprovalMapper planApprovalMapper;
    @Mock private ProjectPlanPurchaseItemService purchaseItemService;
    @Mock private cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper objectDefMapper;

    @Test void reboundModelDoesNotTreatOldDefaultKeyAsCurrentBinding() {
        when(objectDefMapper.selectByObjectCode("project_plan_approval")).thenReturn(
                new cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO()
                        .setEnableProcess(true).setDefaultProcessKey("custom"));
        gate.validateModelChange(new cn.iocoder.yudao.module.bpm.api.event.BpmModelValidationEvent(this)
                .setTenantId("166").setProcessDefinitionKey("project_plan_approval").setBpmnXml(new byte[0]));
        verifyNoInteractions(taskCandidateInvoker);
    }
    @Test void emptyModelRejected() { assertThrows(ServiceException.class, () -> validate(model())); }
    @Test void ordinaryRoleRejectedDespitePurchaseNodeName() {
        BpmnModel model = model(node("采购", 30)); candidates(1L); user(1L, 0, "tenant_admin", 0);
        assertThrows(ServiceException.class, () -> validate(model));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {10,20,21,22,23,30,40})
    void renamedPurchaseNodeAccepted(int strategy) {
        BpmnModel model = model(node("随便名称", strategy)); candidates(1L); user(1L, 0, "project_purchase", 0);
        assertDoesNotThrow(() -> validate(model));
    }
    @Test void disabledRoleRejected() {
        BpmnModel model = model(node("审批", 30)); candidates(1L); user(1L, 0, "project_purchase", 1);
        assertThrows(ServiceException.class, () -> validate(model));
    }
    @Test void disabledFallbackUserRejected() {
        BpmnModel model = model(node("审批", 30)); candidates(1L); user(1L, 1, "project_purchase", 0);
        assertThrows(ServiceException.class, () -> validate(model));
    }
    @Test void mixedNodeAccepted() {
        BpmnModel model = model(node("审批", 30)); candidates(1L, 2L);
        user(1L, 0, "ordinary", 0); user(2L, 0, "project_purchase", 0);
        assertDoesNotThrow(() -> validate(model));
    }
    @Test void dynamicNodeDoesNotCountAtSaveOrInvokeWithoutContext() {
        BpmnModel model = model(node("选择", 35));
        assertThrows(ServiceException.class, () -> validate(model));
        verifyNoInteractions(taskCandidateInvoker);
    }
    @Test void dynamicNodeAlongsideStaticPurchaseDoesNotBlockSave() {
        BpmnModel model = model(node("选择", 35), node("采购权限", 30));
        candidates(1L); user(1L, 0, "project_purchase", 0);
        assertDoesNotThrow(() -> validate(model));
        verify(taskCandidateInvoker, times(1)).calculateUsersByActivity(eq(model), eq("采购权限"), isNull(), isNull(), anyMap(), eq(true));
    }
    @Test void unpricedPurchaseNodeRejectedForActualInstance() {
        BpmTaskApproveBeforeEvent event = event();
        candidates(1L); user(1L, 0, "project_purchase", 0);
        doAnswer(call -> { ProjectPlanPurchaseItemService.validatePricingComplete(Collections.emptyList(), null); return null; })
                .when(purchaseItemService).validateLockedPricing(1L, null);
        assertThrows(ServiceException.class, () -> gate.validateTaskApproval(event));
        verify(planApprovalMapper).selectByProcessInstanceId("old-instance");
        verify(purchaseItemService).validateLockedPricing(1L, null);
    }
    @Test void startingPurchaseSupportsLongMaxValueBusinessId() {
        BpmTaskApproveBeforeEvent event = startingEvent(String.valueOf(Long.MAX_VALUE));
        when(planApprovalMapper.selectById(Long.MAX_VALUE)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(Long.MAX_VALUE).planType("purchase").status("draft").build());
        when(planApprovalMapper.selectByIdForUpdate(Long.MAX_VALUE)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(Long.MAX_VALUE).planType("purchase").status("draft").build());
        doAnswer(call -> { ProjectPlanPurchaseItemService.validatePricingComplete(Collections.emptyList(), null); return null; })
                .when(purchaseItemService).validateLockedPricing(Long.MAX_VALUE, null);
        candidates(1L); user(1L, 0, "project_purchase", 0);
        assertThrows(ServiceException.class, () -> gate.validateTaskApproval(event));
        verify(planApprovalMapper).selectById(Long.MAX_VALUE);
    }
    @Test void overflowingBusinessIdDoesNotAssociateOrLeakNumberFormatException() {
        BpmTaskApproveBeforeEvent event = startingEvent("9223372036854775808");
        assertDoesNotThrow(() -> gate.validateTaskApproval(event));
        verify(planApprovalMapper, never()).selectById(anyLong());
    }
    private BpmTaskApproveBeforeEvent startingEvent(String businessKey) {
        Task task = mock(Task.class); ProcessInstance instance = mock(ProcessInstance.class);
        when(task.getTenantId()).thenReturn("166"); when(task.getProcessInstanceId()).thenReturn("old-instance");
        when(task.getProcessDefinitionId()).thenReturn("old-definition");
        BpmTaskApproveBeforeEvent event = new BpmTaskApproveBeforeEvent(this).setTask(task).setInstance(instance);
        if (String.valueOf(Long.MAX_VALUE).equals(businessKey)) {
            when(task.getTaskDefinitionKey()).thenReturn("节点");
            when(instance.getStartUserId()).thenReturn("9");
            when(repositoryService.getBpmnModel("old-definition")).thenReturn(model(node("节点",30)));
        }
        Map<String,Object> variables = new HashMap<>(); variables.put("planApprovalId", businessKey); variables.put("planType", "purchase");
        when(event.getInstance().getProcessVariables()).thenReturn(variables);
        when(event.getInstance().getBusinessKey()).thenReturn(businessKey);
        org.flowable.engine.repository.ProcessDefinition definition = mock(org.flowable.engine.repository.ProcessDefinition.class);
        when(definition.getKey()).thenReturn("project_plan_approval");
        when(repositoryService.getProcessDefinition("old-definition")).thenReturn(definition);
        return event;
    }
    @Test void ordinaryPrecedingNodeAllowsUnpricedApplication() {
        BpmTaskApproveBeforeEvent event = event();
        candidates(1L); user(1L, 0, "ordinary", 0);
        assertDoesNotThrow(() -> gate.validateTaskApproval(event));
        verifyNoInteractions(purchaseItemService);
        assertTrue(event.getAuthoritativeVariables().containsKey("amount"));
        assertNull(event.getAuthoritativeVariables().get("amount"));
    }
    @Test void laterOrdinaryNodeUsesLockedPurchaseAmount() {
        BpmTaskApproveBeforeEvent event = event();
        candidates(1L); user(1L, 0, "ordinary", 0);
        when(planApprovalMapper.selectByIdForUpdate(1L)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(1L).planType("purchase").amount(new java.math.BigDecimal("3.71")).build());
        gate.validateTaskApproval(event);
        assertEquals(new java.math.BigDecimal("3.71"),event.getAuthoritativeVariables().get("amount"));
        verifyNoInteractions(purchaseItemService);
    }
    private BpmTaskApproveBeforeEvent event() {
        Task task = mock(Task.class); ProcessInstance instance = mock(ProcessInstance.class);
        when(task.getTenantId()).thenReturn("166"); when(task.getProcessInstanceId()).thenReturn("old-instance");
        when(task.getProcessDefinitionId()).thenReturn("old-definition"); when(task.getTaskDefinitionKey()).thenReturn("节点");
        when(instance.getStartUserId()).thenReturn("9"); when(instance.getProcessVariables()).thenReturn(Collections.emptyMap());
        when(planApprovalMapper.selectByProcessInstanceId("old-instance")).thenReturn(ProjectPlanApprovalDO.builder().id(1L).planType("purchase").build());
        when(planApprovalMapper.selectByIdForUpdate(1L)).thenReturn(ProjectPlanApprovalDO.builder().id(1L).planType("purchase").build());
        when(repositoryService.getBpmnModel("old-definition")).thenReturn(model(node("节点",30)));
        return new BpmTaskApproveBeforeEvent(this).setTask(task).setInstance(instance);
    }
    private void candidates(Long... ids) {
        when(taskCandidateInvoker.calculateUsersByActivity(any(), anyString(), any(), any(), anyMap(), anyBoolean()))
                .thenReturn(new LinkedHashSet<>(Arrays.asList(ids)));
    }
    private void user(Long id, int status, String code, int roleStatus) {
        when(adminUserApi.getUser(id)).thenReturn(new AdminUserRespDTO().setId(id).setStatus(status));
        if (status != 0) return;
        when(permissionApi.getUserRoleIdListByUserId(id)).thenReturn(Collections.singleton(id));
        when(roleApi.getRoleList(Collections.singleton(id))).thenReturn(Collections.singletonList(new RoleRespDTO().setId(id).setCode(code).setStatus(roleStatus)));
    }
    private void validate(BpmnModel model) { gate.validateModel(model, null, null, Collections.emptyMap(), true, "保存"); }
    private static UserTask node(String name, int strategy) {
        UserTask task = new UserTask(); task.setId(name); task.setName(name);
        BpmnModelUtils.addCandidateElements(strategy, "1", task); return task;
    }
    private static BpmnModel model(UserTask... tasks) {
        BpmnModel model = new BpmnModel(); org.flowable.bpmn.model.Process process = new org.flowable.bpmn.model.Process();
        process.setId("purchase"); model.addProcess(process); for (UserTask task : tasks) process.addFlowElement(task); return model;
    }
}
