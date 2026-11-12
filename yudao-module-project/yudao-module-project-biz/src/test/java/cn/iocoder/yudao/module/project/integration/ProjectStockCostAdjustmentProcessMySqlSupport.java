package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.cost.*;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.service.stockcost.*;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.material.*;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import cn.iocoder.yudao.module.project.service.companycost.ProjectMaterialRequisitionCompanyCostService;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.*;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.*;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentPostingDTO.*;

/** 真实MySQL、生产Mapper/成本修订/汇总/日志和事务代理；仅权限目录API为固定响应。 */
abstract class ProjectStockCostAdjustmentProcessMySqlSupport {
    static final String DATABASE="ph2_034_stock_cost_b1";
    static final String[] TABLES={"project_object_def","project_stock_cost_impact","project_stock_cost_voucher","project_stock_cost_adjustment","project_stock_batch_price_revision","project_stock_batch_consumption","project_stock_batch","project_stock_ledger","project_stock_balance","project_purchase_inbound_item","project_purchase_inbound","project_material_requisition_item","project_material_requisition","project_cost_revision","project_cost_ledger","project_company_cost","project_operation_log","project_receipt_record","project_base","project_material","project_warehouse"};
    JdbcTemplate jdbc;DataSourceTransactionManager tx;SqlSessionTemplate session;
    ProjectStockCostAdjustmentPostingService core;ProjectStockCostAdjustmentPostingExecutor executor;
    ProjectCostRevisionService revisions;
    ProjectMaterialRequisitionPostingService requisitionPosting;
    final Trace trace=new Trace();
    @BeforeEach void setup() throws Exception {
        required("service.stockcost.ProjectStockCostAdjustmentApplicationService");
        // 复用A1只读容器身份核验，绝不调用其A1数据库setup/migration。
        ProjectStockCostAdjustmentMySqlSupport.verifyIdentity();
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13352/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&sessionVariables=innodb_lock_wait_timeout=5","root","");
        jdbc=new JdbcTemplate(ds);assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:TABLES)jdbc.execute("DROP TABLE IF EXISTS "+table);
        String schema=read("db/schema.sql"),company=read("db/project_phase2_company_cost_migration_20260924.sql"),warehouse=read("db/project_phase2_warehouse_migration_20261022.sql"),revision=read("db/project_phase2_cost_foundation_migration_20260922.sql");
        for(String table:TABLES){String text=table.equals("project_company_cost")?company:table.equals("project_warehouse")?warehouse:table.equals("project_cost_revision")?revision:schema;
            Matcher ddl=Pattern.compile("(?s)CREATE TABLE(?: IF NOT EXISTS)? `?"+table+"`? \\(.*?;").matcher(text);assertTrue(ddl.find(),"真实DDL缺失 "+table);jdbc.execute(ddl.group());}
        // 当前既有迁移的增量字段，均仅作用于本次新隔离库。
        jdbc.execute("ALTER TABLE project_base ADD COLUMN customer_id BIGINT NULL");
        jdbc.execute("ALTER TABLE project_cost_revision ADD COLUMN before_occur_date DATE NULL, ADD COLUMN after_occur_date DATE NULL");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_cost_ledger' AND column_name='source_document_id'",Integer.class)==0)jdbc.execute("ALTER TABLE project_cost_ledger ADD COLUMN source_document_id BIGINT NULL, ADD COLUMN person_id BIGINT NULL");
        login(1);ObjectMapper json=new ObjectMapper().registerModule(new JavaTimeModule());com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(json);
        MybatisConfiguration config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        for(Class<?> m:Arrays.asList(ProjectStockCostAdjustmentPostingMapper.class,ProjectStockCostAdjustmentMapper.class,ProjectStockCostVoucherMapper.class,ProjectStockCostImpactMapper.class,
                ProjectStockBatchPriceRevisionMapper.class,ProjectStockFifoMapper.class,ProjectCostLedgerMapper.class,ProjectCostRevisionMapper.class,ProjectCompanyCostMapper.class,ProjectBaseMapper.class,ProjectOperationLogMapper.class,ProjectReceiptRecordMapper.class,ProjectMaterialRequisitionMapper.class,
                ProjectMaterialRequisitionItemMapper.class,ProjectWarehouseMapper.class,ProjectMaterialMapper.class,ProjectStockBalanceMapper.class,ProjectStockLedgerMapper.class,ProjectStockBatchConsumptionMapper.class))config.addMapper(m);
        for(String mapperName:Arrays.asList("dal.mysql.stockcost.ProjectStockCostAdjustmentProcessMapper","dal.mysql.purchase.ProjectPurchaseInboundMapper","dal.mysql.purchase.ProjectPurchaseInboundItemMapper","dal.mysql.config.ProjectObjectDefMapper"))config.addMapper(required(mapperName));
        MybatisPlusInterceptor plugin=new MybatisPlusInterceptor();plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        PermissionCommonApi permissions=mock(PermissionCommonApi.class);when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(false).setDeptIds(Collections.singleton(999L)));
        ProjectDataPermissionConfiguration permissionConfig=new ProjectDataPermissionConfiguration();DeptDataPermissionRule departments=new DeptDataPermissionRule(permissions);permissionConfig.projectDeptDataPermissionRuleCustomizer().customize(departments);
        new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugin,new DataPermissionRuleFactoryImpl(Arrays.asList(permissionConfig.projectResourceDataPermissionRule(permissions),departments)));
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);factory.setGlobalConfig(global);factory.setPlugins(plugin,trace);session=new SqlSessionTemplate(factory.getObject());tx=new DataSourceTransactionManager(ds);
        ProjectStatsServiceImpl stats=new ProjectStatsServiceImpl();set(stats,"projectBaseMapper",m(ProjectBaseMapper.class));set(stats,"projectCostLedgerMapper",m(ProjectCostLedgerMapper.class));set(stats,"projectReceiptRecordMapper",m(ProjectReceiptRecordMapper.class));
        ProjectCostRevisionServiceImpl revisionService=new ProjectCostRevisionServiceImpl();set(revisionService,"ledgerMapper",m(ProjectCostLedgerMapper.class));set(revisionService,"revisionMapper",m(ProjectCostRevisionMapper.class));set(revisionService,"projectMapper",m(ProjectBaseMapper.class));set(revisionService,"projectStatsService",proxy(stats));
        revisions=proxy(revisionService);
        ProjectMaterialRequisitionCostRevisionService costs=new ProjectMaterialRequisitionCostRevisionService();set(costs,"ledgerMapper",m(ProjectCostLedgerMapper.class));set(costs,"revisionMapper",m(ProjectCostRevisionMapper.class));set(costs,"companyMapper",m(ProjectCompanyCostMapper.class));set(costs,"revisionService",revisions);
        ProjectStockCostAdjustmentFacts facts=new ProjectStockCostAdjustmentFacts();set(facts,"mapper",m(ProjectStockCostAdjustmentPostingMapper.class));set(facts,"fifoMapper",m(ProjectStockFifoMapper.class));
        ProjectOperationLogServiceImpl logs=new ProjectOperationLogServiceImpl();set(logs,"projectOperationLogMapper",m(ProjectOperationLogMapper.class));
        ProjectStockCostAdjustmentPostingService target=new ProjectStockCostAdjustmentPostingService();set(target,"postingMapper",m(ProjectStockCostAdjustmentPostingMapper.class));set(target,"adjustmentMapper",m(ProjectStockCostAdjustmentMapper.class));set(target,"voucherMapper",m(ProjectStockCostVoucherMapper.class));set(target,"impactMapper",m(ProjectStockCostImpactMapper.class));set(target,"priceRevisionMapper",m(ProjectStockBatchPriceRevisionMapper.class));set(target,"facts",facts);set(target,"costs",proxy(costs));set(target,"operationLogs",logs);core=proxy(target);
        executor=new ProjectStockCostAdjustmentPostingExecutor();set(executor,"transactionManager",tx);set(executor,"postingService",core);
        ProjectWarehouseServiceImpl warehouses=new ProjectWarehouseServiceImpl();set(warehouses,"warehouseMapper",m(ProjectWarehouseMapper.class));
        ProjectUnifiedStockService unified=new ProjectUnifiedStockService();set(unified,"warehouseService",warehouses);set(unified,"materialMapper",m(ProjectMaterialMapper.class));set(unified,"balanceMapper",m(ProjectStockBalanceMapper.class));
        ProjectStockBalanceServiceImpl balances=new ProjectStockBalanceServiceImpl();set(balances,"warehouseService",warehouses);set(balances,"unifiedStockService",proxy(unified));set(balances,"projectStockBalanceMapper",m(ProjectStockBalanceMapper.class));set(balances,"projectStockLedgerMapper",m(ProjectStockLedgerMapper.class));
        // 唯一外部事件消费者替身；真实余额、流水、耗用及事务均不替换。
        set(balances,"applicationEventPublisher",mock(org.springframework.context.ApplicationEventPublisher.class));
        ProjectStockFifoService fifo=new ProjectStockFifoService();set(fifo,"warehouseService",warehouses);set(fifo,"unifiedStockService",proxy(unified));set(fifo,"stockBalanceService",proxy(balances));set(fifo,"fifoMapper",m(ProjectStockFifoMapper.class));set(fifo,"consumptionMapper",m(ProjectStockBatchConsumptionMapper.class));
        ProjectMaterialRequisitionCompanyCostService companyCosts=new ProjectMaterialRequisitionCompanyCostService();set(companyCosts,"companyCostMapper",m(ProjectCompanyCostMapper.class));
        ProjectMaterialRequisitionPostingService posting=new ProjectMaterialRequisitionPostingService();set(posting,"requisitionMapper",m(ProjectMaterialRequisitionMapper.class));set(posting,"projectMapper",m(ProjectBaseMapper.class));set(posting,"fifoService",proxy(fifo));set(posting,"companyCostService",proxy(companyCosts));set(posting,"statsService",proxy(stats));requisitionPosting=proxy(posting);
        seed(0,true); jdbc.update("DELETE FROM project_stock_cost_adjustment"); configureWorkflow(ds);
    }
    org.flowable.engine.ProcessEngine engine;
    cn.iocoder.yudao.module.bpm.service.task.BpmTaskService tasks;
    Object application,process,gate,listener;
    Runnable afterBefore;
    Runnable afterResult;
    final Set<String> denied=new HashSet<>();
    void configureWorkflow(DriverManagerDataSource ds)throws Exception {
        org.flowable.spring.SpringProcessEngineConfiguration cfg=new org.flowable.spring.SpringProcessEngineConfiguration();cfg.setDataSource(ds);cfg.setTransactionManager(tx);cfg.setDatabaseSchemaUpdate("true");cfg.setAsyncExecutorActivate(false);
        cn.iocoder.yudao.module.bpm.framework.flowable.core.behavior.BpmActivityBehaviorFactory behaviors=new cn.iocoder.yudao.module.bpm.framework.flowable.core.behavior.BpmActivityBehaviorFactory();cfg.setActivityBehaviorFactory(behaviors);engine=cfg.buildProcessEngine();
        for(org.flowable.engine.repository.Deployment old:engine.getRepositoryService().createDeploymentQuery().list())engine.getRepositoryService().deleteDeployment(old.getId(),true);
        cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService definitions=mock(cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService.class);
        when(definitions.getProcessDefinition(anyString())).thenAnswer(i->engine.getRepositoryService().getProcessDefinition(i.getArgument(0)));
        when(definitions.getProcessDefinitionBpmnModel(anyString())).thenAnswer(i->engine.getRepositoryService().getBpmnModel(i.getArgument(0)));
        when(definitions.getProcessDefinitionInfo(anyString())).thenAnswer(i->{cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO info=new cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO();info.setProcessDefinitionId(i.getArgument(0));info.setModelType(10);info.setFormType(20);return info;});
        cn.iocoder.yudao.module.bpm.service.definition.BpmModelService models=mock(cn.iocoder.yudao.module.bpm.service.definition.BpmModelService.class);
        when(models.getBpmnModelByDefinitionId(anyString())).thenAnswer(i->engine.getRepositoryService().getBpmnModel(i.getArgument(0)));
        cn.iocoder.yudao.module.system.api.user.AdminUserApi users=mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
        when(users.getUser(anyLong())).thenAnswer(i->{cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO u=new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();u.setId(i.getArgument(0));u.setNickname("用户"+i.getArgument(0));return u;});
        when(users.getUserMap(anyCollection())).thenAnswer(i->{Map<Long,cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO> result=new HashMap<>();for(Long id:(Collection<Long>)i.getArgument(0)){cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO u=new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();u.setId(id);u.setStatus(0);result.put(id,u);}return result;});
        cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceServiceImpl bpm=new cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceServiceImpl();
        set(bpm,"processDefinitionService",definitions);set(bpm,"messageService",mock(cn.iocoder.yudao.module.bpm.service.message.BpmMessageService.class));set(bpm,"runtimeService",engine.getRuntimeService());set(bpm,"historyService",engine.getHistoryService());set(bpm,"adminUserApi",users);
        listener=instance("service.stockcost.ProjectStockCostAdjustmentProcessListener");set(listener,"historyService",engine.getHistoryService());
        org.springframework.context.ApplicationEventPublisher events=event->{if(event instanceof cn.iocoder.yudao.module.bpm.api.event.BpmTaskApproveBeforeEvent){invoke(listener,"before",event);if(afterBefore!=null)afterBefore.run();}if(event instanceof cn.iocoder.yudao.module.bpm.api.event.BpmTaskCompletedEvent)invoke(listener,"completed",event);if(event instanceof cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent){invoke(listener,"result",event);if(afterResult!=null)afterResult.run();}};
        set(bpm,"processInstanceEventPublisher",new cn.iocoder.yudao.module.bpm.framework.flowable.core.event.BpmProcessInstanceEventPublisher(events));
        cn.iocoder.yudao.module.bpm.service.task.BpmTaskServiceImpl taskTarget=new cn.iocoder.yudao.module.bpm.service.task.BpmTaskServiceImpl();set(taskTarget,"taskService",engine.getTaskService());set(taskTarget,"historyService",engine.getHistoryService());set(taskTarget,"runtimeService",engine.getRuntimeService());set(taskTarget,"managementService",engine.getManagementService());
        set(taskTarget,"processInstanceService",proxy(bpm));set(taskTarget,"modelService",models);set(taskTarget,"bpmProcessDefinitionService",definitions);set(taskTarget,"applicationEventPublisher",events);set(taskTarget,"adminUserApi",users);set(taskTarget,"messageService",mock(cn.iocoder.yudao.module.bpm.service.message.BpmMessageService.class));
        tasks=proxy(taskTarget);((org.springframework.aop.framework.Advised)tasks).addAdvisor(new cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionAnnotationAdvisor());set(bpm,"taskService",tasks);
        cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService bpmProxy=proxy(bpm);
        org.springframework.context.support.GenericApplicationContext context=new org.springframework.context.support.GenericApplicationContext();context.getBeanFactory().registerSingleton("bpmProcessInstanceService",bpmProxy);context.getBeanFactory().registerSingleton("managementService",engine.getManagementService());context.refresh();new cn.hutool.extra.spring.SpringUtil().postProcessBeanFactory(context.getBeanFactory());
        cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.user.BpmTaskCandidateUserStrategy fixed=new cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.user.BpmTaskCandidateUserStrategy();set(fixed,"adminUserApi",users);
        cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.dept.BpmTaskCandidateApproveUserSelectStrategy next=new cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.dept.BpmTaskCandidateApproveUserSelectStrategy();set(next,"processInstanceService",bpmProxy);
        cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.dept.BpmTaskCandidateStartUserSelectStrategy startSelected=new cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.strategy.dept.BpmTaskCandidateStartUserSelectStrategy();set(startSelected,"processInstanceService",bpmProxy);
        behaviors.setTaskCandidateInvoker(new cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker(Arrays.asList(fixed,next,startSelected),users));
        cn.iocoder.yudao.module.bpm.framework.flowable.core.listener.BpmProcessInstanceEventListener piListener=new cn.iocoder.yudao.module.bpm.framework.flowable.core.listener.BpmProcessInstanceEventListener();set(piListener,"processInstanceService",proxy(bpm));
        cn.iocoder.yudao.module.bpm.framework.flowable.core.listener.BpmTaskEventListener taskListener=new cn.iocoder.yudao.module.bpm.framework.flowable.core.listener.BpmTaskEventListener();set(taskListener,"taskService",tasks);set(taskListener,"modelService",models);
        engine.getRuntimeService().addEventListener(piListener);engine.getRuntimeService().addEventListener(taskListener);
        Object mapper=session.getMapper(required("dal.mysql.stockcost.ProjectStockCostAdjustmentProcessMapper"));
        ProjectOperationLogServiceImpl logs=new ProjectOperationLogServiceImpl();set(logs,"projectOperationLogMapper",m(ProjectOperationLogMapper.class));
        gate=instance("service.stockcost.ProjectStockCostAdjustmentProcessGate");set(gate,"mapper",mapper);set(gate,"operationLogs",logs);set(gate,"repositoryService",engine.getRepositoryService());
        cn.iocoder.yudao.module.system.api.permission.PermissionApi permissions=mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);
        when(permissions.hasAnyPermissions(anyLong(),anyString())).thenAnswer(i->{Long actor=i.getArgument(0);String permission=i.getArgument(1);return !denied.contains(actor+":"+permission) && ((actor==7 && (permission.endsWith(":create")||permission.endsWith(":update")||permission.endsWith(":submit"))) || (actor==9 && permission.endsWith(":check")) || (actor==8 && permission.endsWith(":finance")));});
        set(gate,"permissionApi",permissions);
        Object source=instance("service.stockcost.ProjectStockCostAdjustmentSourceService");set(source,"mapper",mapper);set(source,"inboundMapper",session.getMapper(required("dal.mysql.purchase.ProjectPurchaseInboundMapper")));set(source,"itemMapper",session.getMapper(required("dal.mysql.purchase.ProjectPurchaseInboundItemMapper")));set(source,"projectMapper",m(ProjectBaseMapper.class));
        application=instance("service.stockcost.ProjectStockCostAdjustmentApplicationService");set(application,"mapper",mapper);set(application,"gate",gate);set(application,"sourceService",source);set(application,"runtimeService",engine.getRuntimeService());set(application,"repositoryService",engine.getRepositoryService());
        cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigServiceImpl config=new cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigServiceImpl();set(config,"objectDefMapper",session.getMapper(required("dal.mysql.config.ProjectObjectDefMapper")));set(application,"processConfigService",config);
        set(application,"processInstanceApi",new cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi(){
            public String createProcessInstance(Long actor,cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO request){Map<String,Object> vars=new HashMap<>(request.getVariables());vars.put("PROCESS_STATUS",1);vars.put("PROCESS_START_USER_ID",actor);if(request.getStartUserSelectAssignees()!=null)vars.put(cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_START_USER_SELECT_ASSIGNEES,request.getStartUserSelectAssignees());org.flowable.common.engine.impl.identity.Authentication.setAuthenticatedUserId(actor.toString());try{return engine.getRuntimeService().createProcessInstanceBuilder().tenantId("1").processDefinitionKey(request.getProcessDefinitionKey()).businessKey(request.getBusinessKey()).variables(vars).start().getId();}finally{org.flowable.common.engine.impl.identity.Authentication.setAuthenticatedUserId(null);}}
            public void cancelProcessInstanceByAdmin(Long actor,String id,String reason){throw new UnsupportedOperationException();}
        });application=proxy(application);
        process=instance("service.stockcost.ProjectStockCostAdjustmentProcessService");set(process,"mapper",mapper);set(process,"gate",gate);set(process,"postingService",core);set(process,"bpmTaskService",tasks);set(process,"taskService",engine.getTaskService());set(process,"runtimeService",engine.getRuntimeService());set(process,"historyService",engine.getHistoryService());process=proxy(process);set(listener,"processService",process);
        deploy("stock_cost_test");jdbc.update("INSERT INTO project_object_def(object_code,object_name,table_name,object_type,enable_process,default_process_key,status,tenant_id) VALUES('project_stock_cost_adjustment','库存成本调整','project_stock_cost_adjustment',1,1,'stock_cost_test',0,1)");
    }
    void deploy(String key){
        deploy(key,false);
    }
    void deploy(String key,boolean selected){
        org.flowable.bpmn.model.BpmnModel model=new org.flowable.bpmn.model.BpmnModel();org.flowable.bpmn.model.Process p=new org.flowable.bpmn.model.Process();p.setId(key);p.setName(key);p.setExecutable(true);model.addProcess(p);
        org.flowable.bpmn.model.StartEvent start=new org.flowable.bpmn.model.StartEvent();start.setId("start");p.addFlowElement(start);org.flowable.bpmn.model.EndEvent end=new org.flowable.bpmn.model.EndEvent();end.setId("end");p.addFlowElement(end);
        for(String node:Arrays.asList("stock_cost_warehouse_check","stock_cost_finance_post")){org.flowable.bpmn.model.UserTask t=new org.flowable.bpmn.model.UserTask();t.setId(node);t.setName(node);t.setAssignee(node.contains("warehouse")?"9":"8");
            cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils.addExtensionElement(t,cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants.USER_TASK_CANDIDATE_STRATEGY,selected?(node.contains("warehouse")?"35":"34"):"30");
            cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils.addExtensionElement(t,cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants.USER_TASK_CANDIDATE_PARAM,node.contains("warehouse")?"9":"8");
            cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils.addExtensionElement(t,cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants.USER_TASK_APPROVE_TYPE,"1");cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils.addExtensionElement(t,cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants.USER_TASK_REJECT_HANDLER_TYPE,"1");p.addFlowElement(t);}
        org.flowable.bpmn.model.ExclusiveGateway gateway=new org.flowable.bpmn.model.ExclusiveGateway();gateway.setId("stock_cost_post_result");p.addFlowElement(gateway);
        p.addFlowElement(new org.flowable.bpmn.model.SequenceFlow("start","stock_cost_warehouse_check"));p.addFlowElement(new org.flowable.bpmn.model.SequenceFlow("stock_cost_warehouse_check","stock_cost_finance_post"));p.addFlowElement(new org.flowable.bpmn.model.SequenceFlow("stock_cost_finance_post","stock_cost_post_result"));
        org.flowable.bpmn.model.SequenceFlow posted=new org.flowable.bpmn.model.SequenceFlow("stock_cost_post_result","end");posted.setConditionExpression("${stockCostPostingResult == 'POSTED'}");p.addFlowElement(posted);
        org.flowable.bpmn.model.SequenceFlow recheck=new org.flowable.bpmn.model.SequenceFlow("stock_cost_post_result","stock_cost_warehouse_check");recheck.setConditionExpression("${stockCostPostingResult == 'RECHECK_REQUIRED'}");p.addFlowElement(recheck);
        int flowNo=0;for(org.flowable.bpmn.model.SequenceFlow flow:p.findFlowElementsOfType(org.flowable.bpmn.model.SequenceFlow.class))flow.setId("stock_cost_flow_"+(++flowNo));
        engine.getRepositoryService().createDeployment().tenantId("1").addBpmnModel(key+".bpmn20.xml",model).deploy();
    }
    Object draft(String key,String price){Object c=instance("service.stockcost.ProjectStockCostAdjustmentCommandDTO$SaveDraft");set(c,"requestKey",key);set(c,"sourceDocumentId",10L);set(c,"sourceItemId",10L);set(c,"warehouseId",11L);set(c,"targetUnitPrice",d(price));set(c,"reason","正式价格核定");return c;}
    long create(String key,String price){return(Long)invoke(application,"createDraft",draft(key,price),7L);}
    String submit(long id){Object c=instance("service.stockcost.ProjectStockCostAdjustmentCommandDTO$Submit");set(c,"adjustmentId",id);return(String)invoke(application,"submit",c,7L);}
    String state(long id){return jdbc.queryForObject("SELECT status FROM project_stock_cost_adjustment WHERE id=?",String.class,id);}
    org.flowable.task.api.Task task(long id){String pi=jdbc.queryForObject("SELECT process_instance_id FROM project_stock_cost_adjustment WHERE id=?",String.class,id);return engine.getTaskService().createTaskQuery().processInstanceId(pi).singleResult();}
    Object action(long id){Object c=instance("service.stockcost.ProjectStockCostAdjustmentCommandDTO$TaskAction");set(c,"adjustmentId",id);set(c,"taskId",task(id).getId());set(c,"reason","核实通过");return c;}
    String approve(long id,long actor){return(String)invoke(process,"approve",action(id),actor);}
    static Class<?> required(String name){try{return Class.forName("cn.iocoder.yudao.module.project."+name);}catch(ClassNotFoundException e){throw new AssertionError("PH2-034 B1应用流程尚未实现："+name,e);}}
    Object instance(String name){try{return required(name).newInstance();}catch(Exception e){throw new AssertionError(e);}}
    Object invoke(Object target,String name,Object...args){for(java.lang.reflect.Method m:target.getClass().getMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length){try{return m.invoke(target,args);}catch(java.lang.reflect.InvocationTargetException e){Throwable c=e.getCause();if(c instanceof RuntimeException)throw(RuntimeException)c;if(c instanceof Error)throw(Error)c;throw new AssertionError(c);}catch(Exception e){throw new AssertionError(e);}}throw new AssertionError("缺少方法："+name);}
    static String read(String path)throws Exception{return new String(Files.readAllBytes(Paths.get(path)),StandardCharsets.UTF_8);}
    static void set(Object target,String key,Object value){ReflectionTestUtils.setField(target,key,value);}
    <T>T m(Class<T> type){return session.getMapper(type);}
    @SuppressWarnings("unchecked") <T>T proxy(T target){ProxyFactory f=new ProxyFactory(target);f.setProxyTargetClass(true);f.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));return(T)f.getProxy();}
    void login(long tenant){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(8L).setUserType(2).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));DataPermissionContextHolder.clear();}
    @AfterEach void finish(){if(engine!=null)engine.close();trace.release();TenantContextHolder.clear();SecurityContextHolder.clearContext();DataPermissionContextHolder.clear();}
    void seed(long offset,boolean company){
        long p=100+offset,w=11+offset,m=20+offset,b=10+offset,r=21+offset;
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,status,owner_user_id,owner_dept_id,total_cost_amount,received_amount,profit_amount,tenant_id) VALUES(?,?,?,'completed',7,8,230,1000,770,1)",p,"P"+p,"历史已完成项目");
        jdbc.update("INSERT INTO project_warehouse(id,code,name,tenant_id) VALUES(?,?,?,1)",w,"W"+w,"原仓");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(?,?,?,'件',40,40,1)",m,"M"+m,"原料");
        jdbc.update("INSERT INTO project_stock_balance(material_id,warehouse_code,current_qty,available_qty,tenant_id) VALUES(?,?,40,40,1)",m,"W"+w);
        batch(b,w,m,"10",false);batch(b+1,w,m,"3",true);
        requisition(r,p);allocation(1000+offset,r,p,b,w,m,"20","10");allocation(1001+offset,r,p,b+1,w,m,"10","3");
        jdbc.update("INSERT INTO project_cost_ledger(id,project_id,source_type,source_id,source_document_id,cost_type,amount,occur_date,creator,create_time,tenant_id) VALUES(?,?,'material_requisition',?,?,'material',230,'2025-12-31','7','2025-12-31 16:00:00',1)",2000+offset,p,r,r);
        if(company){requisition(r+1,null);allocation(1002+offset,r+1,0L,b,w,m,"40","10");jdbc.update("INSERT INTO project_company_cost(id,occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,creator,create_time,updater,update_time,tenant_id) VALUES(?,'2025-12-31','material',400,'MATERIAL_REQUISITION',?,?,7,'7','2025-12-31 16:00:00','7','2025-12-31 16:00:00',1)",3000+offset,r+1,r+1);}
        adjustment(1+offset,b,"12",0,"10");
    }
    void batch(long id,long warehouse,long material,String price,boolean initial){
        if(!initial){jdbc.update("INSERT INTO project_purchase_inbound(id,inbound_no,plan_approval_id,plan_no,inbound_date,total_qty,status,tenant_id) VALUES(?,?,1,'PLAN','2025-12-30',100,'confirmed',1)",id,"IN"+id);
            jdbc.update("INSERT INTO project_purchase_inbound_item(id,inbound_id,plan_item_id,material_id,warehouse_id,warehouse_code,warehouse_name,material_name,unit,qty,unit_price,amount,tenant_id) VALUES(?,?,?,?,?,?,'原仓','原料','件',100,?,?,1)",id,id,id,material,warehouse,"W"+warehouse,d(price),d(price).multiply(d("100")));}
        jdbc.update("INSERT INTO project_stock_ledger(id,material_id,project_id,biz_type,biz_id,biz_item_id,direction,warehouse_code,change_qty,before_qty,after_qty,unit_price,amount,tenant_id) VALUES(?,?,0,?,?,?,'in',?,100,0,100,?,?,1)",id,material,initial?"stock_initialization":"project_purchase_inbound",id,id,"W"+warehouse,d(price),d(price).multiply(d("100")));
        jdbc.update("INSERT INTO project_stock_batch(id,source_type,source_id,source_document_id,purchase_plan_item_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,unit,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,tenant_id) VALUES(?,?,?,?,?,?,?,?,'原仓',?,'原料','件','2025-12-30 10:00:00',100,?,?,?,1)",id,initial?"stock_initialization":"project_purchase_inbound",id,id,initial?null:id,id,warehouse,"W"+warehouse,material,initial?90:40,d(price),d(price));
    }
    void requisition(long id,Long project){jdbc.update("INSERT INTO project_material_requisition(id,requisition_no,project_id,applicant_user_id,applicant_dept_id,approval_status,tenant_id) VALUES(?,?,?,7,8,'confirmed',1)",id,"REQ"+id,project);}
    void allocation(long id,long req,Long project,long batch,long warehouse,long material,String qty,String price){
        jdbc.update("INSERT INTO project_stock_ledger(id,material_id,project_id,biz_type,biz_id,biz_item_id,direction,warehouse_code,change_qty,before_qty,after_qty,unit_price,amount,create_time,tenant_id) VALUES(?,?,?,'material_requisition',?,?,'out',?, ?,100,40,?,?,'2025-12-31 16:00:00',1)",id,material,project,req,id,"W"+warehouse,d(qty).negate(),d(price),d(qty).multiply(d(price)));
        jdbc.update("INSERT INTO project_stock_batch_consumption(id,batch_id,stock_ledger_id,biz_type,biz_id,biz_item_id,qty,unit_price,amount,price_version,create_time,tenant_id) VALUES(?,?,?,'material_requisition',?,?,?,?,?,0,'2025-12-31 16:00:00',1)",id,batch,id,req,id,d(qty),d(price),d(qty).multiply(d(price)));
    }
    void adjustment(long id,long batch,String target,int version,String before){jdbc.update("INSERT INTO project_stock_cost_adjustment(id,adjustment_no,request_key,source_document_id,source_document_no,source_item_id,purchase_plan_item_id,batch_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,unit,inbound_qty,original_unit_price,target_unit_price,reason,status,check_round,checked_price_version,checked_unit_price,checker_user_id,check_time,applicant_user_id,process_instance_id,tenant_id) SELECT ?,?,?,source_document_id,CONCAT('IN',source_document_id),source_id,purchase_plan_item_id,id,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,unit,inbound_qty,original_unit_price,?,'正式价格核定','finance_pending',1,?,?,9,'2026-10-29 10:00:00',7,?,tenant_id FROM project_stock_batch WHERE id=?",id,"CA"+id,"R"+id,d(target),version,d(before),"FLOW"+id,batch);}
    Command command(long id,int version){return Command.builder().adjustmentId(id).checkRound(1).checkedPriceVersion(version).processInstanceId("FLOW"+id).operatorUserId(8L).build();}
    Result post(long id,int version){return executor.execute(command(id,version));}
    void approveNewCompany(long id,String qty){
        cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils.executeIgnore(()->new TransactionTemplate(tx).execute(s->{
            jdbc.update("INSERT INTO project_material_requisition(id,requisition_no,applicant_user_id,applicant_dept_id,approval_status,tenant_id) VALUES(?,?,7,8,'processing',1)",id,"NEW"+id);
            jdbc.update("INSERT INTO project_material_requisition_item(id,requisition_id,material_id,warehouse_id,warehouse_code,warehouse_name,qty,tenant_id) VALUES(?,?,20,11,'W11','原仓',?,1)",id,id,d(qty));
            ProjectMaterialRequisitionDO header=m(ProjectStockCostAdjustmentPostingMapper.class).lockRequisition(1L,id);
            requisitionPosting.post(header,Collections.singletonList(m(ProjectMaterialRequisitionItemMapper.class).selectById(id)),8L);return null;
        }));
    }
    ServiceException rejected(org.junit.jupiter.api.function.Executable action,String message){ServiceException e=assertThrows(ServiceException.class,action);assertTrue(e.getMessage().contains(message),e.getMessage());return e;}
    void assertRr(){assertEquals("REPEATABLE-READ",jdbc.queryForObject("SELECT @@transaction_isolation",String.class));}
    void secondWarehouseAndPurchaseBatch(){
        jdbc.update("INSERT INTO project_warehouse(id,code,name,tenant_id) VALUES(12,'W12','第二仓',1)");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(21,'M21','第二料','件',90,90,1)");
        jdbc.update("INSERT INTO project_stock_balance(material_id,warehouse_code,current_qty,available_qty,tenant_id) VALUES(21,'W12',90,90,1)");
        jdbc.update("UPDATE project_stock_batch SET source_type='project_purchase_inbound',purchase_plan_item_id=11,warehouse_id=12,warehouse_code='W12',material_id=21 WHERE id=11");
        jdbc.update("UPDATE project_stock_ledger SET warehouse_code='W12',material_id=21 WHERE id IN(11,1001)");
        jdbc.update("UPDATE project_stock_ledger SET biz_type='project_purchase_inbound' WHERE id=11");
        jdbc.update("INSERT INTO project_purchase_inbound(id,inbound_no,plan_approval_id,plan_no,inbound_date,total_qty,status,tenant_id) VALUES(11,'IN11',2,'PLAN2','2025-12-30',100,'confirmed',1)");
        jdbc.update("INSERT INTO project_purchase_inbound_item(id,inbound_id,plan_item_id,material_id,warehouse_id,warehouse_code,warehouse_name,material_name,unit,qty,unit_price,amount,tenant_id) VALUES(11,11,11,21,12,'W12','第二仓','第二料','件',100,3,300,1)");
    }
    static BigDecimal d(String v){return new BigDecimal(v);}
    void amount(String expected,String sql){assertEquals(0,d(expected).compareTo(jdbc.queryForObject(sql,BigDecimal.class)),sql);}
    Map<String,Object> snapshot(){Map<String,Object> result=new LinkedHashMap<>();for(String table:TABLES)result.put(table,jdbc.queryForList("SELECT * FROM "+table+" ORDER BY id"));return result;}
    @Intercepts(@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}))
    public static class Trace implements Interceptor {
        final List<String> sql=Collections.synchronizedList(new ArrayList<>());final List<Throwable> failures=Collections.synchronizedList(new ArrayList<>());
        final List<String> rrProof=Collections.synchronizedList(new ArrayList<>());
        final List<String> lockOrder=Collections.synchronizedList(new ArrayList<>());
        final Queue<Gate> materialGates=new ConcurrentLinkedQueue<>();
        static final class Gate {final CountDownLatch arrived=new CountDownLatch(1),go=new CountDownLatch(1);}
        volatile String gateSql;volatile CountDownLatch arrived,go;volatile String workerPrefix="A2-";
        public Object intercept(Invocation call)throws Throwable {
            String text=((StatementHandler)call.getTarget()).getBoundSql().getSql().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);sql.add(text);
            if(text.startsWith("select id from project_warehouse") || text.startsWith("select id from project_material")){
                Object params=((StatementHandler)call.getTarget()).getBoundSql().getParameterObject();
                lockOrder.add(Thread.currentThread().getName()+":"+(text.contains("project_warehouse")?"warehouse":"material")+":"+((Map<?,?>)params).get("id"));
            }
            if(Thread.currentThread().getName().startsWith("A2-scope") && text.startsWith("select id from project_material")){
                Gate g=materialGates.poll();if(g!=null){g.arrived.countDown();assertTrue(g.go.await(15,TimeUnit.SECONDS),"新FIFO并发物料锁前栅栏超时");}
            }
            if(gateSql!=null && Thread.currentThread().getName().startsWith(workerPrefix) && text.contains(gateSql)){
                Connection connection=(Connection)call.getArgs()[0];assertEquals(Connection.TRANSACTION_REPEATABLE_READ,connection.getTransactionIsolation());assertFalse(connection.getAutoCommit());
                rrProof.add(Thread.currentThread().getName()+":RR/autocommit=false");arrived.countDown();if(!go.await(15,TimeUnit.SECONDS))throw new IllegalStateException("真实SQL栅栏超时");}
            try{return call.proceed();}catch(Throwable e){failures.add(e);throw e;}
        }
        void gate(String sql,int parties){gateSql=sql;arrived=new CountDownLatch(parties);go=new CountDownLatch(1);}
        void release(){if(go!=null)go.countDown();for(Gate g:materialGates)g.go.countDown();gateSql=null;}
    }
}
