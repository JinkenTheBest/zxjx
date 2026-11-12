package cn.iocoder.yudao.module.project.controller.admin.stockcost;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMapping;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.*;
import cn.iocoder.yudao.module.project.service.stockcost.*;
import cn.iocoder.yudao.module.project.service.approval.*;
import cn.iocoder.yudao.module.project.controller.admin.approval.*;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.*;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.bpm.service.task.*;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.*;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.*;
import cn.iocoder.yudao.module.bpm.controller.admin.base.user.UserSimpleBaseVO;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.flowable.task.api.Task;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.repository.ProcessDefinition;
import org.junit.jupiter.api.AfterEach;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ProjectStockCostAdjustmentControllerTest {
    @Test void dedicatedControllerExposesStockCostContract() throws Exception {
        Class<?> type=null;
        try { type=Class.forName("cn.iocoder.yudao.module.project.controller.admin.stockcost.ProjectStockCostAdjustmentController"); }
        catch(ClassNotFoundException expected) { /* 首红：该独立HTTP能力尚未实现。 */ }
        assertNotNull(type,"PH2-034独立成本调整HTTP能力尚未实现");
        assertArrayEquals(new String[]{"/project/stock-cost-adjustment"},type.getAnnotation(RequestMapping.class).value());
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();TenantContextHolder.clear();}
    static void login(){TenantContextHolder.setTenantId(1L);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(8L).setTenantId(1L),null,Collections.emptyList()));}
    static void set(Object target,String field,Object value){ReflectionTestUtils.setField(target,field,value);}
    @Test void requestsKeepLargeIdsAndEightDigitsAndRejectInjectedFacts()throws Exception{
        ObjectMapper json=new ObjectMapper();ProjectStockCostAdjustmentCommandReqVO.Save request=json.readValue("{\"sourceDocumentId\":\"9007199254740993\",\"sourceItemId\":\"2\",\"warehouseId\":\"3\",\"targetUnitPrice\":\"1.23456789\",\"reason\":\"正式价\"}",ProjectStockCostAdjustmentCommandReqVO.Save.class);
        assertEquals(9007199254740993L,request.command(false).getSourceDocumentId());assertEquals("1.23456789",request.command(false).getTargetUnitPrice().toPlainString());
        assertThrows(Exception.class,()->json.readValue("{\"actor\":\"9\"}",ProjectStockCostAdjustmentCommandReqVO.Action.class));
        assertThrows(Exception.class,()->json.readValue("{\"adjustmentId\":9007199254740993}",ProjectStockCostAdjustmentCommandReqVO.Action.class));
        request.setTargetUnitPrice("0");assertThrows(ServiceException.class,()->request.command(false));request.setTargetUnitPrice("1.123456789");assertThrows(ServiceException.class,()->request.command(false));
        ProjectStockCostAdjustmentCommandReqVO.Action a=new ProjectStockCostAdjustmentCommandReqVO.Action();a.setAdjustmentId("1");a.setTaskId("task-uuid-1");assertEquals("task-uuid-1",a.command().getTaskId());
    }
    @Test void nestedBpmPeopleUseStringsButExistingStatusAndTimeProtocolRemain()throws Exception{
        ObjectMapper json=new ObjectMapper().registerModule(new JavaTimeModule()).registerModule(new YudaoJacksonAutoConfiguration().timestampSupportModuleBean());
        BpmApprovalDetailRespVO.ActivityNode node=new BpmApprovalDetailRespVO.ActivityNode();node.setId("node-uuid");node.setStatus(1);node.setStartTime(LocalDateTime.of(2026,10,29,10,0));
        UserSimpleBaseVO small=new UserSimpleBaseVO();small.setId(8L);UserSimpleBaseVO big=new UserSimpleBaseVO();big.setId(9007199254740993L);node.setCandidateUsers(Arrays.asList(small,big));
        BpmApprovalDetailRespVO bpm=new BpmApprovalDetailRespVO();bpm.setStatus(1);bpm.setActivityNodes(Collections.singletonList(node));Detail detail=new Detail();detail.setId("9007199254740993");detail.setApprovalDetail(bpm);
        JsonNode wire=json.readTree(json.writeValueAsString(detail));JsonNode actual=wire.path("approvalDetail").path("activityNodes").get(0);
        assertEquals("8",actual.path("candidateUsers").get(0).path("id").textValue());assertEquals("9007199254740993",actual.path("candidateUsers").get(1).path("id").textValue());assertTrue(actual.path("status").isIntegralNumber());assertTrue(actual.path("startTime").isIntegralNumber());assertTrue(wire.get("task").isNull());
        assertTrue(json.readTree(json.writeValueAsString(bpm)).path("activityNodes").get(0).path("candidateUsers").get(0).path("id").isNumber(),"局部合同不能改变公共BPM序列化");
    }
    @Configuration @EnableGlobalMethodSecurity(prePostEnabled=true)
    static class Config {
        @Bean ProjectStockCostAdjustmentController controller(){return new ProjectStockCostAdjustmentController();}
        @Bean(name="ss") Checks checks(){return new Checks();}
    }
    public static class Checks {final Set<String> permissions=new HashSet<>();public boolean hasPermission(String p){return permissions.contains(p);}public boolean hasAnyPermissions(String... ps){return Arrays.stream(ps).anyMatch(permissions::contains);}}
    @Test void dedicatedMethodSecurityAndActorDelegationDoNotNeedOldApprovalGrant(){
        login();try(AnnotationConfigApplicationContext c=new AnnotationConfigApplicationContext()){
            // 外部业务服务为已构造的明确替身；只让真实Controller进入Spring生命周期和方法安全代理。
            c.getBeanFactory().registerSingleton("queryService",mock(ProjectStockCostAdjustmentQueryService.class));
            c.getBeanFactory().registerSingleton("applicationService",mock(ProjectStockCostAdjustmentApplicationService.class));
            c.getBeanFactory().registerSingleton("processService",mock(ProjectStockCostAdjustmentProcessService.class));
            c.getBeanFactory().registerSingleton("approvalHelper",mock(ProjectStockCostAdjustmentApprovalHelper.class));
            c.register(Config.class);c.refresh();
            ProjectStockCostAdjustmentController controller=c.getBean(ProjectStockCostAdjustmentController.class);Checks checks=c.getBean(Checks.class);ProjectStockCostAdjustmentProcessService process=c.getBean(ProjectStockCostAdjustmentProcessService.class);
            ProjectStockCostAdjustmentCommandReqVO.Action request=new ProjectStockCostAdjustmentCommandReqVO.Action();request.setAdjustmentId("1");request.setTaskId("uuid-task");request.setReason("已核对");
            assertThrows(AccessDeniedException.class,()->controller.approve(request));verifyNoInteractions(process);
            checks.permissions.add("project:stock-cost-adjustment:check");when(process.approve(any(),eq(8L))).thenReturn("finance_pending");
            assertEquals("待财务审核",controller.approve(request).getData().getStatusName());verify(process).approve(argThat(a->a.getAdjustmentId()==1L && "uuid-task".equals(a.getTaskId())),eq(8L));
        }
    }
    @Test void oldApprovalControllerKeepsItsOriginalPermission()throws Exception{
        assertEquals("@ss.hasPermission('project:approval:update')",ProjectApprovalCenterController.class.getMethod("approveTask",BpmTaskApproveReqVO.class).getAnnotation(PreAuthorize.class).value());
        assertEquals("@ss.hasPermission('project:approval:update')",ProjectApprovalCenterController.class.getMethod("rejectTask",BpmTaskRejectReqVO.class).getAnnotation(PreAuthorize.class).value());
    }
    @Test void helperRequiresRealBindingAssigneeTenantAndStage(){
        login();ProjectStockCostAdjustmentApprovalHelper helper=new ProjectStockCostAdjustmentApprovalHelper();ProjectStockCostAdjustmentQueryService query=mock(ProjectStockCostAdjustmentQueryService.class);BpmTaskService tasks=mock(BpmTaskService.class);BpmProcessInstanceService instances=mock(BpmProcessInstanceService.class);
        set(helper,"queryService",query);set(helper,"bpmTaskService",tasks);set(helper,"bpmProcessInstanceService",instances);
        when(instances.getApprovalDetail(eq(8L),any())).thenReturn(new BpmApprovalDetailRespVO());
        Detail d=new Detail();d.setId("1");d.setStatus("warehouse_pending");d.setProcessInstanceId("instance-uuid");d.setProcessDefinitionKey("defined");when(query.get(1L,8L)).thenAnswer(call->{d.setTask(null);return d;});when(query.allowed(8L,"check")).thenReturn(true);
        HistoricProcessInstance instance=mock(HistoricProcessInstance.class);when(instance.getTenantId()).thenReturn("1");when(instance.getBusinessKey()).thenReturn("stock_cost_adjustment:1");when(instance.getProcessDefinitionKey()).thenReturn("defined");when(instances.getHistoricProcessInstance("instance-uuid")).thenReturn(instance);
        Task task=mock(Task.class);when(task.getId()).thenReturn("task-uuid");when(task.getAssignee()).thenReturn("8");when(task.getTenantId()).thenReturn("1");when(task.getTaskDefinitionKey()).thenReturn("stock_cost_warehouse_check");when(tasks.getRunningTaskListByProcessInstanceId("instance-uuid",true,null)).thenReturn(Collections.singletonList(task));
        assertTrue(helper.detail(1L,8L,null).getTask().isCanApprove());when(task.getAssignee()).thenReturn("9");assertNull(helper.detail(1L,8L,null).getTask());when(task.getAssignee()).thenReturn("8");when(task.getTenantId()).thenReturn("2");assertNull(helper.detail(1L,8L,null).getTask());when(task.getTenantId()).thenReturn("1");when(task.getTaskDefinitionKey()).thenReturn("stock_cost_finance_post");assertFalse(helper.detail(1L,8L,null).getTask().isCanApprove());when(instance.getBusinessKey()).thenReturn("stock_cost_adjustment:2");assertThrows(ServiceException.class,()->helper.detail(1L,8L,null));
    }
    @Test void submitPreviewUsesActualDefinitionAndServerVariablesWithoutBinding(){
        login();ProjectStockCostAdjustmentApprovalHelper helper=new ProjectStockCostAdjustmentApprovalHelper();ProjectStockCostAdjustmentQueryService query=mock(ProjectStockCostAdjustmentQueryService.class);ProjectApplicationProcessConfigService config=mock(ProjectApplicationProcessConfigService.class);ProjectStockCostAdjustmentProcessGate gate=mock(ProjectStockCostAdjustmentProcessGate.class);BpmProcessInstanceService bpm=mock(BpmProcessInstanceService.class);
        set(helper,"queryService",query);set(helper,"processConfig",config);set(helper,"processGate",gate);set(helper,"bpmProcessInstanceService",bpm);Detail d=new Detail();d.setStatus("draft");d.setCanSubmit(true);d.setRequestKey("original-key");when(query.get(1L,8L)).thenReturn(d);when(config.getStockCostAdjustmentProcessKey()).thenReturn("actual-key");ProcessDefinition def=mock(ProcessDefinition.class);when(def.getId()).thenReturn("actual-key:7:uuid");when(gate.definition("actual-key")).thenReturn(def);when(bpm.getApprovalDetail(eq(8L),any())).thenReturn(new BpmApprovalDetailRespVO());
        assertEquals("original-key",helper.submitPreview(1L,8L).getRequestKey());verify(bpm).getApprovalDetail(eq(8L),argThat(r->"actual-key:7:uuid".equals(r.getProcessDefinitionId()) && r.getProcessInstanceId()==null && "PENDING".equals(r.getProcessVariables().get("stockCostPostingResult")) && Long.valueOf(1).equals(r.getProcessVariables().get("stockCostAdjustmentId"))));
        when(config.getStockCostAdjustmentProcessKey()).thenThrow(new ServiceException(400,"成本调整流程尚未配置"));assertThrows(ServiceException.class,()->helper.submitPreview(1L,8L));
    }
    @Test void centerDispatchesNewTypeToBoundActionAndKeepsOldTypeRoute(){
        login();ProjectApprovalCenterServiceImpl center=new ProjectApprovalCenterServiceImpl();ProjectStockCostAdjustmentApprovalHelper helper=mock(ProjectStockCostAdjustmentApprovalHelper.class);ProjectInboundReversalApprovalHelper reversal=mock(ProjectInboundReversalApprovalHelper.class);BpmTaskService bpm=mock(BpmTaskService.class);
        set(center,"stockCostHelper",helper);set(center,"inboundReversalHelper",reversal);set(center,"bpmTaskService",bpm);Task task=mock(Task.class);when(task.getProcessInstanceId()).thenReturn("instance");when(bpm.validateTask(8L,"task")).thenReturn(task);BpmTaskApproveReqVO req=new BpmTaskApproveReqVO();req.setId("task");
        when(helper.buildSummary("instance")).thenReturn(new ProjectApprovalTaskRespVO().setApplicationType("stock_cost_adjustment"));center.approveTask(8L,req);verify(helper).approve(8L,task,req);verify(bpm,never()).approveTask(anyLong(),any());
        when(helper.buildSummary("instance")).thenReturn(null);ProjectCostApplyMapper cost=mock(ProjectCostApplyMapper.class);ProjectMaterialRequisitionMapper material=mock(ProjectMaterialRequisitionMapper.class);ProjectPlanApprovalMapper plan=mock(ProjectPlanApprovalMapper.class);set(center,"projectCostApplyMapper",cost);set(center,"projectMaterialRequisitionMapper",material);set(center,"projectPlanApprovalMapper",plan);ProjectPlanApprovalDO old=new ProjectPlanApprovalDO();old.setId(2L);old.setStatus("processing");when(plan.selectByProcessInstanceId("instance")).thenReturn(old);center.approveTask(8L,req);verify(bpm).approveTask(8L,req);
    }
    @Test void nextNodePreviewUsesServerPriceVersionAndRejectsWrongTaskOrFailedRead(){
        ProjectStockCostAdjustmentApprovalHelper helper=spy(new ProjectStockCostAdjustmentApprovalHelper());BpmProcessInstanceService bpm=mock(BpmProcessInstanceService.class);set(helper,"bpmProcessInstanceService",bpm);
        Detail detail=new Detail();detail.setProcessInstanceId("actual-instance");detail.setCheckedPriceVersion(1);detail.setCurrentPriceVersion(2);detail.setCheckedUnitPrice("12.00000000");detail.setCurrentUnitPrice("11.00000000");TaskInfo task=new TaskInfo();task.setTaskId("actual-task");task.setTaskDefinitionKey("stock_cost_finance_post");task.setCanApprove(true);detail.setTask(task);doReturn(detail).when(helper).detail(1L,8L,"actual-task");
        BpmApprovalDetailRespVO.ActivityNode warehouse=new BpmApprovalDetailRespVO.ActivityNode();warehouse.setId("stock_cost_warehouse_check");when(bpm.getNextApprovalNodes(eq(8L),any())).thenReturn(Collections.singletonList(warehouse));
        assertEquals("stock_cost_warehouse_check",helper.nextApprovalNodes(1L,"actual-task",8L).getNextApprovalNodes().get(0).getId());verify(bpm).getNextApprovalNodes(eq(8L),argThat(r->"RECHECK_REQUIRED".equals(r.getProcessVariables().get("stockCostPostingResult")) && r.getProcessVariables().size()==1));
        detail.setCurrentPriceVersion(1);detail.setCurrentUnitPrice("12.00000000");when(bpm.getNextApprovalNodes(eq(8L),any())).thenReturn(Collections.emptyList());assertTrue(helper.nextApprovalNodes(1L,"actual-task",8L).getNextApprovalNodes().isEmpty());
        when(bpm.getNextApprovalNodes(eq(8L),any())).thenReturn(null);assertThrows(ServiceException.class,()->helper.nextApprovalNodes(1L,"actual-task",8L));task.setCanApprove(false);clearInvocations(bpm);assertThrows(ServiceException.class,()->helper.nextApprovalNodes(1L,"actual-task",8L));verifyNoInteractions(bpm);
    }
    @Test void priorRoundTaskRemainsReadonlyWhenActorHasANewCurrentTask(){
        login();ProjectStockCostAdjustmentApprovalHelper helper=new ProjectStockCostAdjustmentApprovalHelper();ProjectStockCostAdjustmentQueryService query=mock(ProjectStockCostAdjustmentQueryService.class);BpmTaskService tasks=mock(BpmTaskService.class);BpmProcessInstanceService bpm=mock(BpmProcessInstanceService.class);
        set(helper,"queryService",query);set(helper,"bpmTaskService",tasks);set(helper,"bpmProcessInstanceService",bpm);
        when(query.get(1L,8L)).thenAnswer(call->{Detail d=new Detail();d.setId("1");d.setStatus("warehouse_pending");d.setProcessInstanceId("instance");d.setProcessDefinitionKey("defined");return d;});when(query.allowed(8L,"check")).thenReturn(true);
        HistoricProcessInstance instance=mock(HistoricProcessInstance.class);when(instance.getTenantId()).thenReturn("1");when(instance.getBusinessKey()).thenReturn("stock_cost_adjustment:1");when(instance.getProcessDefinitionKey()).thenReturn("defined");when(bpm.getHistoricProcessInstance("instance")).thenReturn(instance);when(bpm.getApprovalDetail(eq(8L),any())).thenReturn(new BpmApprovalDetailRespVO());
        Task current=mock(Task.class);when(current.getId()).thenReturn("round-2");when(current.getAssignee()).thenReturn("8");when(current.getTenantId()).thenReturn("1");when(current.getProcessInstanceId()).thenReturn("instance");when(current.getTaskDefinitionKey()).thenReturn("stock_cost_warehouse_check");when(tasks.getRunningTaskListByProcessInstanceId("instance",true,null)).thenReturn(Collections.singletonList(current));
        org.flowable.task.api.history.HistoricTaskInstance old=mock(org.flowable.task.api.history.HistoricTaskInstance.class);when(old.getId()).thenReturn("round-1");when(old.getAssignee()).thenReturn("8");when(old.getTenantId()).thenReturn("1");when(old.getProcessInstanceId()).thenReturn("instance");when(old.getEndTime()).thenReturn(new Date());when(tasks.getTaskListByProcessInstanceId("instance",true)).thenReturn(Collections.singletonList(old));
        Detail historical=helper.detail(1L,8L,"round-1");
        assertNull(historical.getTask(),"历史轮次仅展示，不能借本人新待办授予办理资格");
        assertNotNull(historical.getApprovalDetail(),"历史轮次也应显示审批节点");
        assertNull(historical.getApprovalDetail().getTodoTask(),"历史轮次不能带出当前办理入口");
        assertThrows(ServiceException.class,()->helper.nextApprovalNodes(1L,"round-1",8L));verify(bpm,never()).getNextApprovalNodes(anyLong(),any());
        assertEquals("round-2",helper.detail(1L,8L,null).getTask().getTaskId());assertTrue(helper.detail(1L,8L,"round-2").getTask().isCanApprove());
        when(old.getTenantId()).thenReturn("2");assertThrows(ServiceException.class,()->helper.detail(1L,8L,"round-1"));when(old.getTenantId()).thenReturn("1");
        when(old.getAssignee()).thenReturn("9");assertThrows(ServiceException.class,()->helper.detail(1L,8L,"round-1"));when(old.getAssignee()).thenReturn("8");
        when(old.getProcessInstanceId()).thenReturn("other-instance");assertThrows(ServiceException.class,()->helper.detail(1L,8L,"round-1"));when(old.getProcessInstanceId()).thenReturn("instance");
        when(old.getEndTime()).thenReturn(null);assertThrows(ServiceException.class,()->helper.detail(1L,8L,"round-1"));assertThrows(ServiceException.class,()->helper.detail(1L,8L,"unknown-task"));
    }
    @Test void readonlyViewersSeeApprovalNodesWithoutReceivingATodoTask(){
        login();ProjectStockCostAdjustmentApprovalHelper helper=new ProjectStockCostAdjustmentApprovalHelper();
        ProjectStockCostAdjustmentQueryService query=mock(ProjectStockCostAdjustmentQueryService.class);
        BpmTaskService tasks=mock(BpmTaskService.class);BpmProcessInstanceService bpm=mock(BpmProcessInstanceService.class);
        set(helper,"queryService",query);set(helper,"bpmTaskService",tasks);set(helper,"bpmProcessInstanceService",bpm);
        Detail d=new Detail();d.setId("1");d.setStatus("warehouse_pending");d.setProcessInstanceId("instance");d.setProcessDefinitionKey("defined");
        when(query.get(1L,8L)).thenReturn(d);
        HistoricProcessInstance instance=mock(HistoricProcessInstance.class);when(instance.getTenantId()).thenReturn("1");when(instance.getBusinessKey()).thenReturn("stock_cost_adjustment:1");when(instance.getProcessDefinitionKey()).thenReturn("defined");when(bpm.getHistoricProcessInstance("instance")).thenReturn(instance);
        when(tasks.getRunningTaskListByProcessInstanceId("instance",true,null)).thenReturn(Collections.emptyList());
        BpmApprovalDetailRespVO.ActivityNode node=new BpmApprovalDetailRespVO.ActivityNode();node.setId("stock_cost_warehouse_check");node.setName("仓库核对");
        when(bpm.getApprovalDetail(eq(8L),any())).thenAnswer(call->{BpmApprovalDetailRespVO approval=new BpmApprovalDetailRespVO();approval.setActivityNodes(Collections.singletonList(node));approval.setTodoTask(new BpmTaskRespVO());return approval;});
        Detail result=helper.detail(1L,8L,null);
        assertNotNull(result.getApprovalDetail(),"非待办办理人也能查看审批流程");
        assertEquals("仓库核对",result.getApprovalDetail().getActivityNodes().get(0).getName());
        assertNull(result.getTask());assertNull(result.getApprovalDetail().getTodoTask());
        d.setStatus("posted");assertNotNull(helper.detail(1L,8L,null).getApprovalDetail(),"结束后仍保留流程");
        when(instance.getTenantId()).thenReturn("2");clearInvocations(bpm);
        assertThrows(ServiceException.class,()->helper.detail(1L,8L,null));verify(bpm,never()).getApprovalDetail(anyLong(),any());
        when(instance.getTenantId()).thenReturn("1");when(bpm.getApprovalDetail(eq(8L),any())).thenReturn(null);
        assertThrows(ServiceException.class,()->helper.detail(1L,8L,null),"流程读取失败不能伪装成未发起");
    }
}
