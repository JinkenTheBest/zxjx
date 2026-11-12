package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.bpm.api.event.BpmTaskApproveBeforeEvent;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskServiceImpl;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.flowable.engine.*;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** 真实 H2/Flowable 执行实例；业务读模型与权限 API mock，不代表 HTTP/MySQL 联验。 */
class ProjectPurchaseGateFlowableTest {
    @Test void directBpmApproveAndAutomaticApproveLeaveRealTaskUnchanged() {
        ProcessEngine engine = ProcessEngineConfiguration.createStandaloneInMemProcessEngineConfiguration()
                .setJdbcUrl("jdbc:h2:mem:ph2_027;DB_CLOSE_DELAY=-1;MODE=LEGACY")
                .setDatabaseSchemaUpdate("true").setAsyncExecutorActivate(false).buildProcessEngine();
        try {
            engine.getRepositoryService().createDeployment().tenantId("166").addString("purchase.bpmn20.xml", xml()).deploy();
            engine.getIdentityService().setAuthenticatedUserId("9");
            Map<String,Object> variables = new HashMap<>(); variables.put("planApprovalId", 1L); variables.put("planType", "purchase");
            ProcessInstance instance = engine.getRuntimeService().startProcessInstanceByKeyAndTenantId("project_plan_approval", "1", variables, "166");
            Task task = engine.getTaskService().createTaskQuery().processInstanceId(instance.getId()).singleResult();
            ProjectPurchaseProcessGate gate = new ProjectPurchaseProcessGate();
            ProjectPlanApprovalMapper mapper = mock(ProjectPlanApprovalMapper.class);
            ReflectionTestUtils.setField(gate,"planApprovalMapper",mapper);
            ReflectionTestUtils.setField(gate,"objectDefMapper",mock(ProjectObjectDefMapper.class));
            ReflectionTestUtils.setField(gate,"repositoryService",engine.getRepositoryService());
            ProjectPlanPurchaseItemService purchaseItems = new ProjectPlanPurchaseItemService();
            ReflectionTestUtils.setField(purchaseItems,"itemMapper",mock(cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper.class));
            ReflectionTestUtils.setField(gate,"purchaseItemService",purchaseItems);
            ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder().id(1L).planType("purchase").status("draft").build();
            // 模拟发起仍在 createProcessInstance 中、申请尚未回写实例 ID 的严格关联路径。
            when(mapper.selectById(1L)).thenReturn(plan);
            when(mapper.selectByIdForUpdate(1L)).thenReturn(plan);
            BpmTaskCandidateInvoker invoker = mock(BpmTaskCandidateInvoker.class);
            when(invoker.calculateUsersByActivity(any(), anyString(), any(), any(), anyMap(), anyBoolean())).thenReturn(Collections.singleton(1L));
            ReflectionTestUtils.setField(gate,"taskCandidateInvoker",invoker);
            AdminUserApi users = mock(AdminUserApi.class); when(users.getUser(1L)).thenReturn(new AdminUserRespDTO().setId(1L).setStatus(0));
            PermissionApi permissions = mock(PermissionApi.class); when(permissions.getUserRoleIdListByUserId(1L)).thenReturn(Collections.singleton(10L));
            RoleApi roles = mock(RoleApi.class); when(roles.getRoleList(any())).thenReturn(Collections.singletonList(new RoleRespDTO().setCode("project_purchase").setStatus(0)));
            ReflectionTestUtils.setField(gate,"adminUserApi",users); ReflectionTestUtils.setField(gate,"permissionApi",permissions); ReflectionTestUtils.setField(gate,"roleApi",roles);
            BpmTaskServiceImpl service = new BpmTaskServiceImpl();
            ReflectionTestUtils.setField(service,"taskService",engine.getTaskService());
            BpmProcessInstanceService instances = mock(BpmProcessInstanceService.class);
            when(instances.getProcessInstance(anyString())).thenAnswer(call -> engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(call.getArgument(0)).includeProcessVariables().singleResult());
            ReflectionTestUtils.setField(service,"processInstanceService",instances);
            ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
            doAnswer(call -> { gate.validateTaskApproval(call.getArgument(0)); return null; }).when(publisher).publishEvent(any(BpmTaskApproveBeforeEvent.class));
            ReflectionTestUtils.setField(service,"applicationEventPublisher",publisher);
            for (Long operator : Arrays.asList(1L, null)) {
                assertThrows(ServiceException.class, () -> service.approveTask(operator,new BpmTaskApproveReqVO().setId(task.getId())));
                assertEquals(1, engine.getTaskService().createTaskQuery().processInstanceId(instance.getId()).count());
                assertTrue(engine.getTaskService().getTaskComments(task.getId()).isEmpty());
                assertTrue(engine.getTaskService().getVariablesLocal(task.getId()).isEmpty());
                assertEquals(variables, engine.getRuntimeService().getVariables(instance.getId()));
            }
            engine.getRuntimeService().addEventListener(new org.flowable.common.engine.api.delegate.event.FlowableEventListener() {
                public void onEvent(org.flowable.common.engine.api.delegate.event.FlowableEvent event) {
                    Task created = (Task) ((org.flowable.common.engine.api.delegate.event.FlowableEntityEvent) event).getEntity();
                    service.approveTask(null, new BpmTaskApproveReqVO().setId(created.getId()));
                }
                public boolean isFailOnException() { return true; }
                public boolean isFireOnTransactionLifecycleEvent() { return false; }
                public String getOnTransaction() { return null; }
            }, org.flowable.common.engine.api.delegate.event.FlowableEngineEventType.TASK_CREATED);
            RuntimeException startFailure = assertThrows(RuntimeException.class, () -> engine.getRuntimeService()
                    .startProcessInstanceByKeyAndTenantId("project_plan_approval", "1", variables, "166"));
            Throwable reason = startFailure;
            while (reason.getCause() != null) reason = reason.getCause();
            assertTrue(reason instanceof ServiceException);
            assertTrue(reason.getMessage().contains("采购定价"));
            assertEquals(1, engine.getRuntimeService().createProcessInstanceQuery().count());
            assertEquals(1, engine.getTaskService().createTaskQuery().count());
            verify(instances,never()).recordProcessInstanceOperator(anyString(),anyLong());
            verify(instances,never()).clearProcessInstanceOperator(anyString());
        } finally { engine.close(); }
    }
    private String xml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" xmlns:flowable=\"http://flowable.org/bpmn\" targetNamespace=\"test\"><process id=\"project_plan_approval\" isExecutable=\"true\"><startEvent id=\"start\"/><sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"price\"/><userTask id=\"price\" name=\"renamed\" flowable:assignee=\"1\"><extensionElements><flowable:candidateStrategy>30</flowable:candidateStrategy><flowable:candidateParam>1</flowable:candidateParam></extensionElements></userTask><sequenceFlow id=\"f2\" sourceRef=\"price\" targetRef=\"end\"/><endEvent id=\"end\"/></process></definitions>";
    }
}
