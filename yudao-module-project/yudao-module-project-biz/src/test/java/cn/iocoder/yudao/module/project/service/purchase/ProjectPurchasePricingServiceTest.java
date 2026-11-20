package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPurchasePricingReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.flowable.bpmn.model.*;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.bpm.enums.ErrorCodeConstants.TASK_OPERATE_FAIL_ASSIGN_NOT_SELF;

/** 真实领域计算与Gate，外部权限、BPM和Mapper使用mock；不声称数据库事务证据。 */
class ProjectPurchasePricingServiceTest {
    private ProjectPurchasePricingService service;
    private BpmTaskService tasks;
    private BpmProcessInstanceService instances;
    private ProjectPlanApprovalMapper plans;
    private ProjectPlanPurchaseItemMapper items;
    private RuntimeService runtime;
    private ProjectOperationLogService logs;
    private AdminUserApi users;
    private PermissionApi permissions;
    private RoleApi roles;
    private BpmTaskCandidateInvoker candidates;
    private Task task;
    private ProjectPlanApprovalDO plan;
    private List<ProjectPlanPurchaseItemDO> rows;

    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(166L);
        service = new ProjectPurchasePricingService();
        tasks = inject(service,"bpmTaskService",BpmTaskService.class);
        instances = inject(service,"processInstanceService",BpmProcessInstanceService.class);
        plans = inject(service,"planApprovalMapper",ProjectPlanApprovalMapper.class);
        items = inject(service,"itemMapper",ProjectPlanPurchaseItemMapper.class);
        runtime = inject(service,"runtimeService",RuntimeService.class);
        logs = inject(service,"operationLogService",ProjectOperationLogService.class);
        ProjectPurchaseProcessGate gate = new ProjectPurchaseProcessGate(); ReflectionTestUtils.setField(service,"purchaseGate",gate);
        users = inject(gate,"adminUserApi",AdminUserApi.class);
        permissions = inject(gate,"permissionApi",PermissionApi.class);
        roles = inject(gate,"roleApi",RoleApi.class);
        candidates = inject(gate,"taskCandidateInvoker",BpmTaskCandidateInvoker.class);
        RepositoryService repository = inject(gate,"repositoryService",RepositoryService.class);
        BpmnModel model = new BpmnModel(); org.flowable.bpmn.model.Process process = new org.flowable.bpmn.model.Process(); process.setId("purchase"); model.addProcess(process);
        UserTask node = new UserTask(); node.setId("price"); BpmnModelUtils.addCandidateElements(30,"1",node); process.addFlowElement(node);
        when(repository.getBpmnModel("definition")).thenReturn(model);
        when(candidates.calculateUsersByActivity(any(),anyString(),any(),any(),anyMap(),eq(false))).thenReturn(Collections.singleton(1L));
        role("project_purchase",0,0);
        task = mock(Task.class); when(task.getId()).thenReturn("task"); when(task.getTenantId()).thenReturn("166"); when(task.getProcessInstanceId()).thenReturn("instance");
        when(task.getProcessDefinitionId()).thenReturn("definition"); when(task.getTaskDefinitionKey()).thenReturn("price"); when(task.getAssignee()).thenReturn("1");
        when(tasks.getTask("task")).thenReturn(task); when(tasks.validateTask(1L,"task")).thenReturn(task);
        ProcessInstance instance = mock(ProcessInstance.class); when(instance.getId()).thenReturn("instance"); when(instance.getTenantId()).thenReturn("166");
        when(instance.getStartUserId()).thenReturn("9"); when(instance.getProcessVariables()).thenReturn(Collections.emptyMap()); when(instances.getProcessInstance("instance")).thenReturn(instance);
        plan = ProjectPlanApprovalDO.builder().id(10L).planType("purchase").status("processing").processInstanceId("instance").build(); plan.setTenantId(166L);
        when(plans.selectByProcessInstanceId("instance")).thenReturn(plan); when(plans.selectByIdForUpdate(10L)).thenReturn(plan);
        rows = Arrays.asList(row(11L,"3"),row(12L,"2")); when(items.selectListByPlanApprovalIdForUpdate(10L)).thenReturn(rows);
        when(items.updateById(any(ProjectPlanPurchaseItemDO.class))).thenReturn(1); when(plans.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(1);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }
    @Test void storesExactPricesAndTotalAndVariableWithoutCompletingTask() {
        service.savePricing(1L,2L,request("1.23","0.01"));
        verify(plans).updateById(argThat((ProjectPlanApprovalDO update) -> update.getId().equals(10L) && update.getAmount().compareTo(new BigDecimal("3.71"))==0));
        verify(runtime).setVariable("instance","amount",new BigDecimal("3.71"));
        verify(items,times(2)).updateById(any(ProjectPlanPurchaseItemDO.class)); verify(logs).createOperationLog(any());
        verify(tasks,never()).approveTask(any(),any());
        org.mockito.InOrder order = inOrder(plans,tasks,items,runtime);
        order.verify(tasks).getTask("task"); order.verify(plans).selectByProcessInstanceId("instance");
        order.verify(plans).selectByIdForUpdate(10L); order.verify(tasks).getTask("task");
    }
    @ParameterizedTest @ValueSource(strings={"ordinary","super_admin","tenant_admin"})
    void ordinaryAndAdministratorsHaveNoPricingPermission(String code) {
        role(code,0,0); assertFalse(service.canPricePurchase(1L,"task","instance"));
        assertThrows(ServiceException.class,()->service.savePricing(1L,2L,request("1","1"))); verifyNoInteractions(runtime); verify(items,never()).updateById(any(ProjectPlanPurchaseItemDO.class));
    }
    @Test void disabledRoleRejected() { role("project_purchase",1,0); assertDenied(); }
    @Test void disabledUserRejected() { role("project_purchase",0,1); assertDenied(); }
    @Test void nonPurchaseNodeRejected() { when(candidates.calculateUsersByActivity(any(),anyString(),any(),any(),anyMap(),eq(false))).thenReturn(Collections.emptySet()); assertDenied(); }
    @Test void wrongOperatorRejected() { when(tasks.validateTask(1L,"task")).thenThrow(exception(TASK_OPERATE_FAIL_ASSIGN_NOT_SELF)); assertDenied(); }
    @Test void taskCompletedWhileWaitingForPlanLockRejected() { when(tasks.getTask("task")).thenReturn(task).thenReturn(null); assertThrows(ServiceException.class,()->service.savePricing(1L,2L,request("1","1"))); verifyNoInteractions(runtime); }
    @Test void inactiveTaskRejected() { when(task.isSuspended()).thenReturn(true); assertDenied(); }
    @Test void otherTenantRejected() { when(task.getTenantId()).thenReturn("167"); assertDenied(); }
    @Test void metadataRequiresExactInstance() { assertFalse(service.canPricePurchase(1L,"task","other")); }
    @Test void validMetadataTrue() { assertTrue(service.canPricePurchase(1L,"task","instance")); }
    @Test void technicalPermissionFailureNotHiddenAsFalse() { when(users.getUser(1L)).thenThrow(new IllegalStateException("unavailable")); assertThrows(RuntimeException.class,()->service.canPricePurchase(1L,"task","instance")); }
    @ParameterizedTest @ValueSource(strings={"draft","rejected","approved","withdrawn"})
    void notProcessingRejected(String state) { plan.setStatus(state); assertDenied(); }
    @Test void missingRowRejected() { ProjectPurchasePricingReqVO req=request("1","1"); req.setItems(Collections.singletonList(req.getItems().get(0))); invalidRows(req); }
    @Test void repeatedRowRejected() { ProjectPurchasePricingReqVO req=request("1","1"); req.getItems().get(1).setId(11L); invalidRows(req); }
    @Test void foreignRowRejected() { ProjectPurchasePricingReqVO req=request("1","1"); req.getItems().get(1).setId(99L); invalidRows(req); }
    @Test void blankPriceIdentifiesLine() { ProjectPurchasePricingReqVO req=request("1","1"); req.getItems().get(1).setUnitPrice(null); ServiceException ex=assertThrows(ServiceException.class,()->service.savePricing(1L,2L,req)); assertTrue(ex.getMessage().contains("第2行")); }
    @Test void invalidPriceWritesNothing() { invalidRows(request("1","1.234567891")); }
    @Test void storesEightDecimalPricesAndRoundedTotalInPlanWorkflowAndAudit() {
        rows.get(0).setQty(BigDecimal.ONE); rows.get(1).setQty(BigDecimal.ONE);
        service.savePricing(1L,2L,request("1.23456789","1.23456789"));
        verify(items,times(2)).updateById(argThat((ProjectPlanPurchaseItemDO update) -> new BigDecimal("1.23456789").equals(update.getUnitPrice())));
        verify(plans).updateById(argThat((ProjectPlanApprovalDO update) -> new BigDecimal("2.47").equals(update.getAmount())));
        verify(runtime).setVariable("instance","amount",new BigDecimal("2.47"));
        verify(logs).createOperationLog(argThat(log -> new BigDecimal("2.47").equals(log.getAfterSnapshot().get("amount"))));
        verify(tasks,never()).approveTask(any(),any());
    }
    @Test void authorizedPricingStoresOnlyManualDetailsAndPriceAndAuditsBothSnapshots() {
        ProjectPlanPurchaseItemDO manual = rows.get(0);
        manual.setManualMaterial(true);
        manual.setMaterialName("轴承");
        manual.setSpecModel("6205");
        manual.setUnit("件");
        ProjectPurchasePricingReqVO req = request("1.23456789", "0.01");
        ProjectPurchasePricingReqVO.Item first = req.getItems().get(0);
        first.setMaterialName(" 深沟球轴承 ");
        first.setSpecModel("6205-2RS");
        first.setUnit("套");

        service.savePricing(1L, 2L, req);

        verify(items).updateById(argThat((ProjectPlanPurchaseItemDO row) -> row.getId().equals(11L)
                && "深沟球轴承".equals(row.getMaterialName()) && "6205-2RS".equals(row.getSpecModel()) && "套".equals(row.getUnit())
                && new BigDecimal("1.23456789").equals(row.getUnitPrice()) && row.getQty() == null
                && row.getMaterialId() == null && row.getManualMaterial() == null && row.getOwnerType() == null));
        verify(runtime).setVariable("instance", "amount", new BigDecimal("3.72"));
        verify(logs).createOperationLog(argThat(log -> log.getBeforeSnapshot().get("materialDetails").toString().contains("specModel=6205,")
                && log.getAfterSnapshot().get("materialDetails").toString().contains("specModel=6205-2RS,")));
    }

    @Test void rejectsBlankManualPricingFieldsBeforeAnyWrite() {
        rows.get(1).setManualMaterial(true);
        ProjectPurchasePricingReqVO req = request("1", "1");
        req.getItems().get(1).setMaterialName("轴承");
        req.getItems().get(1).setUnit("套");

        invalidRows(req);
    }

    @Test void rejectsLegacyMaterialEditsAtPricing() {
        ProjectPurchasePricingReqVO req = request("1", "1");
        req.getItems().get(0).setMaterialName("轴承");

        invalidRows(req);
    }

    @Test void missingSqlRowFailsBeforeVariableWrite() { when(items.updateById(any(ProjectPlanPurchaseItemDO.class))).thenReturn(0); assertThrows(ServiceException.class,()->service.savePricing(1L,2L,request("1","1"))); verifyNoInteractions(runtime); }
    @Test void acceptsPersistedIntegerScaleAndUsesStoredQuantity() { rows.get(0).setQty(new BigDecimal("3.0000")); service.savePricing(1L,2L,request("1.23","0.01")); verify(runtime).setVariable("instance","amount",new BigDecimal("3.71")); }
    @Test void decimalStoredQuantityWritesNothing() { rows.get(0).setQty(new BigDecimal("0.125")); invalidRows(request("1","1")); }
    @Test void totalOverflowWritesNothing() { invalidRows(request("9999999999999999.99","1")); }
    @Test void missingPlanUpdateFailsBeforeVariableWrite() { when(plans.updateById(any(ProjectPlanApprovalDO.class))).thenReturn(0); assertThrows(ServiceException.class,()->service.savePricing(1L,2L,request("1","1"))); verifyNoInteractions(runtime); }
    @Test void flowableFailureIsChineseBusinessError() { doThrow(new IllegalStateException("sql internal")).when(runtime).setVariable(anyString(),anyString(),any()); ServiceException ex=assertThrows(ServiceException.class,()->service.savePricing(1L,2L,request("1","1"))); assertTrue(ex.getMessage().contains("采购定价")); assertFalse(ex.getMessage().contains("sql internal")); verifyNoInteractions(logs); }
    private void invalidRows(ProjectPurchasePricingReqVO req) { assertThrows(ServiceException.class,()->service.savePricing(1L,2L,req)); verify(items,never()).updateById(any(ProjectPlanPurchaseItemDO.class)); verifyNoInteractions(runtime); }
    private void assertDenied() { assertFalse(service.canPricePurchase(1L,"task","instance")); assertThrows(ServiceException.class,()->service.savePricing(1L,2L,request("1","1"))); verifyNoInteractions(runtime); }
    private void role(String code,int roleStatus,int userStatus) {
        when(users.getUser(1L)).thenReturn(new AdminUserRespDTO().setId(1L).setStatus(userStatus));
        when(permissions.getUserRoleIdListByUserId(1L)).thenReturn(Collections.singleton(4L));
        when(roles.getRoleList(Collections.singleton(4L))).thenReturn(Collections.singletonList(new RoleRespDTO().setCode(code).setStatus(roleStatus)));
    }
    private ProjectPlanPurchaseItemDO row(long id,String qty) { ProjectPlanPurchaseItemDO row=ProjectPlanPurchaseItemDO.builder().id(id).planApprovalId(10L).qty(new BigDecimal(qty)).build(); row.setTenantId(166L); return row; }
    private ProjectPurchasePricingReqVO request(String first,String second) { ProjectPurchasePricingReqVO req=new ProjectPurchasePricingReqVO(); req.setTaskId("task"); List<ProjectPurchasePricingReqVO.Item> list=new ArrayList<>(); int index=0; for(String price:Arrays.asList(first,second)) { ProjectPurchasePricingReqVO.Item item=new ProjectPurchasePricingReqVO.Item(); item.setId(11L+index++); item.setUnitPrice(new BigDecimal(price)); list.add(item); } req.setItems(list); return req; }
    private <T> T inject(Object target,String field,Class<T> type) { T mock=mock(type); ReflectionTestUtils.setField(target,field,mock); return mock; }
}
