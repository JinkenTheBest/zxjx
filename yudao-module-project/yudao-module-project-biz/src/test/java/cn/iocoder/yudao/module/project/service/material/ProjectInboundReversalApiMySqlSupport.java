package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.bpm.service.task.*;
import cn.iocoder.yudao.module.bpm.service.definition.*;
import cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO;
import cn.iocoder.yudao.module.project.service.approval.*;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.project.controller.admin.approval.ProjectApprovalCenterController;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.junit.jupiter.api.AfterEach;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;

/** 保留C1真实事务/监听链；增加真实BPM Task服务、审批中心、方法安全和MockMvc。 */
abstract class ProjectInboundReversalApiMySqlSupport extends ProjectInboundReversalMySqlSupport {
    ProjectApprovalCenterServiceImpl center;
    BpmTaskService tasks;
    Object queries;
    MockMvc http;
    AnnotationConfigApplicationContext context;
    final Permissions permissions=new Permissions();

    @Override void configureReversal(SqlSessionTemplate session,DriverManagerDataSource ds,ProjectWarehouseServiceImpl warehouse) throws Exception {
        super.configureReversal(session,ds,warehouse);
        // RED必须先确认新行为缺失；不以编译失败或装配异常冒充红测。
        required("service.approval.ProjectInboundReversalApprovalHelper");
        for(Class<?> mapper:Arrays.asList(ProjectCostApplyMapper.class,ProjectMaterialRequisitionMapper.class))session.getConfiguration().addMapper(mapper);
        String schema=new String(Files.readAllBytes(Paths.get("db/schema.sql")),StandardCharsets.UTF_8).replace("`","");
        for(String table:Arrays.asList("project_cost_apply","project_material_requisition")){
            jdbc.execute("DROP TABLE IF EXISTS "+table);
            Matcher ddl=Pattern.compile("CREATE TABLE IF NOT EXISTS "+table+"\\s*\\([\\s\\S]+?\\) ENGINE[^;]*;").matcher(schema);assertTrue(ddl.find());jdbc.execute(ddl.group());
        }
        BpmProcessDefinitionService definitions=mock(BpmProcessDefinitionService.class);
        when(definitions.getProcessDefinition(anyString())).thenAnswer(i->engine.getRepositoryService().getProcessDefinition(i.getArgument(0)));
        when(definitions.getProcessDefinitionBpmnModel(anyString())).thenAnswer(i->engine.getRepositoryService().getBpmnModel(i.getArgument(0)));
        when(definitions.getProcessDefinitionInfo(anyString())).thenAnswer(i->{BpmProcessDefinitionInfoDO info=new BpmProcessDefinitionInfoDO();info.setProcessDefinitionId(i.getArgument(0));info.setModelType(10);info.setFormType(20);return info;});
        BpmModelService models=mock(BpmModelService.class);
        when(models.getBpmnModelByDefinitionId(anyString())).thenAnswer(i->engine.getRepositoryService().getBpmnModel(i.getArgument(0)));
        AdminUserApi users=mock(AdminUserApi.class);
        when(users.getUserMap(anyCollection())).thenAnswer(i->{Map<Long,AdminUserRespDTO> map=new HashMap<>();for(Object id:(Collection<?>)i.getArgument(0)){AdminUserRespDTO u=new AdminUserRespDTO();u.setId((Long)id);u.setNickname("用户"+id);u.setDeptId(7L);map.put((Long)id,u);}return map;});
        DeptApi depts=mock(DeptApi.class);when(depts.getDeptMap(anyCollection())).thenReturn(Collections.emptyMap());
        BpmTaskServiceImpl taskTarget=new BpmTaskServiceImpl();set(taskTarget,"taskService",engine.getTaskService());set(taskTarget,"historyService",engine.getHistoryService());set(taskTarget,"runtimeService",engine.getRuntimeService());set(taskTarget,"managementService",engine.getManagementService());
        set(taskTarget,"processInstanceService",proxy(bpm));set(taskTarget,"modelService",models);set(taskTarget,"bpmProcessDefinitionService",definitions);
        set(taskTarget,"applicationEventPublisher",mock(org.springframework.context.ApplicationEventPublisher.class));set(taskTarget,"adminUserApi",users);set(taskTarget,"deptApi",depts);
        tasks=proxy(taskTarget);((org.springframework.aop.framework.Advised)tasks).addAdvisor(new cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionAnnotationAdvisor());
        set(bpm,"taskService",tasks);set(bpm,"processDefinitionService",definitions);set(bpm,"adminUserApi",users);set(bpm,"deptApi",depts);
        queries=instance("service.material.ProjectInboundReversalQueryService");
        set(queries,"reversalMapper",session.getMapper(ProjectInboundReversalMapper.class));
        set(queries,"purchaseMapper",session.getMapper(ProjectPurchaseInboundMapper.class));set(queries,"purchaseItemMapper",session.getMapper(ProjectPurchaseInboundItemMapper.class));
        set(queries,"productMapper",session.getMapper(ProjectProductInboundMapper.class));set(queries,"productItemMapper",session.getMapper(ProjectProductInboundItemMapper.class));
        set(queries,"projectMapper",session.getMapper(ProjectBaseMapper.class));set(queries,"planMapper",session.getMapper(ProjectPlanApprovalMapper.class));set(queries,"warehouseMapper",session.getMapper(ProjectWarehouseMapper.class));set(queries,"adminUserApi",users);
        Object helper=instance("service.approval.ProjectInboundReversalApprovalHelper");set(helper,"reversalMapper",session.getMapper(ProjectInboundReversalMapper.class));set(helper,"queryService",queries);set(helper,"bpmTaskService",tasks);set(helper,"bpmProcessInstanceService",proxy(bpm));
        center=new ProjectApprovalCenterServiceImpl();set(center,"inboundReversalHelper",helper);set(center,"bpmTaskService",tasks);set(center,"bpmProcessInstanceService",proxy(bpm));
        ProjectApplicationProcessConfigServiceImpl config=new ProjectApplicationProcessConfigServiceImpl();set(config,"objectDefMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper.class));
        set(center,"projectApplicationProcessConfigService",config);set(center,"projectCostApplyMapper",session.getMapper(ProjectCostApplyMapper.class));set(center,"projectMaterialRequisitionMapper",session.getMapper(ProjectMaterialRequisitionMapper.class));set(center,"projectPlanApprovalMapper",session.getMapper(ProjectPlanApprovalMapper.class));
        context=new AnnotationConfigApplicationContext();context.getBeanFactory().registerSingleton("ss",permissions);context.getBeanFactory().registerSingleton("reversalService",reversal);context.getBeanFactory().registerSingleton("queryService",queries);
        context.getBeanFactory().registerSingleton("projectApprovalCenterService",center);
        ProjectApprovalResponseNameAssembler names=new ProjectApprovalResponseNameAssembler();set(names,"adminUserApi",users);set(names,"deptApi",depts);context.getBeanFactory().registerSingleton("approvalNameAssembler",names);
        cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projects=new cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler();set(projects,"projectBaseMapper",session.getMapper(ProjectBaseMapper.class));context.getBeanFactory().registerSingleton("projectNameAssembler",projects);
        context.register(Security.class,ProjectApprovalCenterController.class,required("controller.admin.material.ProjectInboundReversalController"));context.refresh();
        permissions.allowed.add("project:product-inbound:update");permissions.allowed.add("project:product-inbound:query");permissions.allowed.add("project:approval:update");
        http=MockMvcBuilders.standaloneSetup(context.getBean(required("controller.admin.material.ProjectInboundReversalController")),context.getBean(ProjectApprovalCenterController.class)).setControllerAdvice(new Errors()).build();
    }
    @AfterEach void closeHttp(){if(context!=null)context.close();}
    void postSource(String type){
        if(PURCHASE_INBOUND.equals(type)){
            jdbc.update("INSERT INTO project_plan_approval(id,plan_no,project_id,plan_type,status,applicant_user_id,applicant_dept_id,tenant_id) VALUES(500,'PLAN-500',101,'purchase','approved',30,7,1)");
            jdbc.update("INSERT INTO project_purchase_inbound(id,inbound_no,plan_approval_id,plan_no,project_id,inbound_date,total_qty,status,confirm_user_id,confirm_time,tenant_id) VALUES(100,'PUR-100',500,'PLAN-500',101,'2026-10-01',10,'confirmed',30,'2026-10-02 10:00:00',1)");
            jdbc.update("INSERT INTO project_purchase_inbound_item(id,inbound_id,plan_item_id,material_id,warehouse_id,warehouse_code,warehouse_name,material_name,unit,qty,unit_price,amount,tenant_id) VALUES(101,100,901,20,11,'A','物料库','物料','件',10,1.5,15,1)");
        }else{
            jdbc.update("INSERT INTO project_product_inbound(id,inbound_no,project_id,inbound_date,total_qty,status,confirm_user_id,confirm_time,tenant_id) VALUES(100,'PRD-100',101,'2026-10-01',10,'confirmed',30,'2026-10-02 10:00:00',1)");
            jdbc.update("INSERT INTO project_product_inbound_item(id,inbound_id,acceptance_record_id,material_id,warehouse_id,warehouse_code,warehouse_name,product_name,unit,qty,unit_price,amount,tenant_id) VALUES(101,100,800,20,11,'A','物料库','产品','件',10,1.5,15,1)");
        }
        stockService.increaseStock(ProjectStockAdjustReqDTO.builder().bizType(type).bizId(100L).bizItemId(101L).bizNo(PURCHASE_INBOUND.equals(type)?"PUR-100":"PRD-100").materialId(20L).projectId(101L).warehouseCode("A").unit("件").qty(new BigDecimal("10")).unitPrice(new BigDecimal("1.5")).amount(new BigDecimal("15")).operatorUserId(30L).idempotencyKey(type+":100:101").build());
        read(()->service.createForInbound(type,100L,11L));
    }
    public static class Permissions{final Set<String> allowed=new HashSet<>();public boolean hasPermission(String permission){return allowed.contains(permission);}}
    @Configuration @EnableGlobalMethodSecurity(prePostEnabled=true,proxyTargetClass=true) static class Security{}
    @RestControllerAdvice static class Errors{
        @ExceptionHandler(cn.iocoder.yudao.framework.common.exception.ServiceException.class) @ResponseStatus(org.springframework.http.HttpStatus.BAD_REQUEST) Map<String,Object> business(cn.iocoder.yudao.framework.common.exception.ServiceException ex){return Collections.singletonMap("msg",ex.getMessage());}
        @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class) @ResponseStatus(org.springframework.http.HttpStatus.FORBIDDEN) Map<String,Object> denied(){return Collections.singletonMap("msg","无权限");}
    }
}
