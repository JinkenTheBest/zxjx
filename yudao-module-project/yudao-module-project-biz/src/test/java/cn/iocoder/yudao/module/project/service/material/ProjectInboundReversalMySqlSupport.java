package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;

import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;

import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.fasterxml.jackson.databind.*;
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
import java.sql.Connection;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 实际MySQL、MyBatis与Spring事务；只可清理带任务标签的专属业务数据库。 */
abstract class ProjectInboundReversalMySqlSupport {
    static final String DATABASE="ph2_036_inbound_reversal_business";
    static final List<String> TABLES=Arrays.asList("project_inbound_reversal","project_object_def","project_plan_approval","project_purchase_inbound_item","project_purchase_inbound","project_product_inbound_item","project_product_inbound","project_stock_batch_price_revision","project_stock_batch_consumption","project_stock_batch","project_operation_log","project_stock_ledger","project_stock_balance","project_material","project_warehouse","project_base");
    JdbcTemplate jdbc;
    DataSourceTransactionManager tx;
    ProjectStockInboundBatchService service;
    ProjectStockBalanceService stockService;
    ProjectStockInboundBatchMapper sourceFacts;
    ProjectStockFifoService fifoService;
    ProjectStockBatchTraceService batchTrace;
    ProjectStockFifoMapper fifoFacts;
    
    ProjectStockLedgerMapper publicLedgers;
    
    final Trace trace=new Trace();
    boolean verified;

    @BeforeEach void setup() throws Exception {
        required("service.material.ProjectInboundReversalService");
        assertEquals("desktop-linux",dockerOutput("context","show"),"拒绝非本机Docker上下文");
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine",dockerOutput("--context","desktop-linux","context","inspect","desktop-linux","--format","{{.Endpoints.docker.Host}}"),"拒绝非本机Docker端点");
        String identity=dockerOutput("--context","desktop-linux","inspect","ph2-036-inbound-reversal-mysql-20261027","--format",
                "{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}");
        String[] parts=identity.split("\\|",-1); assertEquals(5,parts.length);
        ObjectMapper json=new ObjectMapper();
        assertEquals("/ph2-036-inbound-reversal-mysql-20261027",parts[0]);
        assertEquals("PH2-036",json.readTree(parts[1]).path("codex.task").asText());
        assertEquals("stock-inbound-reversal-test",json.readTree(parts[1]).path("purpose").asText());
        JsonNode ports=json.readTree(parts[2]).path("3306/tcp"); assertEquals(1,ports.size());
        assertEquals("127.0.0.1",ports.get(0).path("HostIp").asText()); assertEquals("13341",ports.get(0).path("HostPort").asText());
        assertEquals("true",parts[3]);
        for(JsonNode mount:json.readTree(parts[4])) assertNotEquals("bind",mount.path("Type").asText());
        DriverManagerDataSource admin=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13341/?useSSL=false&allowPublicKeyRetrieval=true", "root", "");
        new JdbcTemplate(admin).execute("CREATE DATABASE IF NOT EXISTS "+DATABASE+" CHARACTER SET utf8mb4");
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13341/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        jdbc=new JdbcTemplate(ds);
        try(Connection c=ds.getConnection()){assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13341/"+DATABASE+"?"));}
        assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class)); verified=true;
        for(String table:TABLES) jdbc.execute("DROP TABLE IF EXISTS "+table);
        String schema=new String(Files.readAllBytes(Paths.get("db/schema.sql")),StandardCharsets.UTF_8).replace("`", "");
        for(String table:TABLES) {
            if(table.equals("project_warehouse")) continue;
            Matcher m=Pattern.compile("CREATE TABLE IF NOT EXISTS "+table+"\\s*\\([\\s\\S]+?\\) ENGINE[^;]*;").matcher(schema);
            assertTrue(m.find(),"缺少真实表结构："+table);
            if(table.equals("project_inbound_reversal")){
                String migration=new String(Files.readAllBytes(Paths.get("db/project_inbound_reversal_migration_20261027.sql")),StandardCharsets.UTF_8);
                String ddl=migration.substring(migration.indexOf("CREATE TABLE"));assertEquals(m.group().trim(),ddl.trim());jdbc.execute(ddl);jdbc.execute(ddl);
            }else jdbc.execute(m.group());
        }
        jdbc.execute("CREATE TABLE project_warehouse(id BIGINT PRIMARY KEY,code VARCHAR(64),name VARCHAR(200),status INT,creator VARCHAR(64),updater VARCHAR(64),create_time DATETIME,update_time DATETIME,deleted BIT DEFAULT 0,tenant_id BIGINT DEFAULT 1)");
        jdbc.execute("ALTER TABLE project_stock_ledger MODIFY unit_price DECIMAL(24,8),MODIFY amount DECIMAL(42,12)");
        // project_base的客户绑定列来自已存在的20260922迁移，仅补齐专属测试库当前依赖。
        jdbc.execute("ALTER TABLE project_base ADD COLUMN customer_id BIGINT NULL");
        login(1L);
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(11,'A','物料库',0,1),(12,'B','备件库',0,1),(13,'C','停用仓',1,1),(14,'D','另一租户',0,2)");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(20,'M20','测试物料','件',0,0,1),(21,'M21','另一租户物料','件',0,0,2)");
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,tenant_id) VALUES(101,'VISIBLE','本人项目',30,7,1),(102,'HIDDEN','不可见项目',99,99,1),(201,'OTHER','另一租户项目',30,7,2)");
        MybatisConfiguration config=new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        // 必须先绑定全局配置，再注册Mapper；否则MP的putIfAbsent会保留首次产生的空审计配置。
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        List<Class<?>> mappers=Arrays.asList(ProjectWarehouseMapper.class,ProjectMaterialMapper.class,ProjectStockBalanceMapper.class,ProjectStockLedgerMapper.class,ProjectStockBatchMapper.class,ProjectOperationLogMapper.class,ProjectStockInitializationMapper.class,ProjectStockFifoMapper.class,ProjectStockBatchConsumptionMapper.class,ProjectStockBatchFactsMapper.class,ProjectStockBatchPriceRevisionMapper.class,ProjectStockInboundBatchMapper.class,
                ProjectPurchaseInboundMapper.class,ProjectPurchaseInboundItemMapper.class,ProjectProductInboundMapper.class,ProjectProductInboundItemMapper.class);
        for(Class<?> mapper:mappers) config.addMapper(mapper);
        for(String name:Arrays.asList("dal.mysql.material.ProjectInboundReversalMapper","dal.mysql.material.ProjectInboundReversalFactsMapper")) config.addMapper(required(name));
        config.addMapper(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class);
        config.addMapper(cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper.class);
        config.addMapper(cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper.class);
        MybatisPlusInterceptor plugin=new MybatisPlusInterceptor(); plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        PermissionCommonApi permissions=mock(PermissionCommonApi.class);
        when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setSelf(true).setDeptIds(Collections.singleton(7L)));
        when(permissions.getDeptDataPermission(31L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setSelf(false).setDeptIds(Collections.emptySet()));
        ProjectDataPermissionConfiguration permissionConfig=new ProjectDataPermissionConfiguration();
        DeptDataPermissionRule departments=new DeptDataPermissionRule(permissions);
        permissionConfig.projectDeptDataPermissionRuleCustomizer().customize(departments);
        // 与运行服务相同的配置入口：真实数据权限拦截器置前，租户插件继续保留。
        new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugin,new DataPermissionRuleFactoryImpl(
                Arrays.asList(permissionConfig.projectResourceDataPermissionRule(permissions),departments)));
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds);factory.setConfiguration(config);factory.setPlugins(plugin,trace);
        factory.setGlobalConfig(global);
        assertSame(global.getMetaObjectHandler(),com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.getMetaObjectHandler(config).orElse(null));
        SqlSessionTemplate session=new SqlSessionTemplate(factory.getObject()); tx=new DataSourceTransactionManager(ds);
        
        publicLedgers=session.getMapper(ProjectStockLedgerMapper.class);
        
        ProjectWarehouseServiceImpl warehouse=new ProjectWarehouseServiceImpl();set(warehouse,"warehouseMapper",session.getMapper(ProjectWarehouseMapper.class));
        ProjectUnifiedStockService unified=new ProjectUnifiedStockService();set(unified,"warehouseService",warehouse);set(unified,"materialMapper",session.getMapper(ProjectMaterialMapper.class));set(unified,"balanceMapper",session.getMapper(ProjectStockBalanceMapper.class));
        ProjectStockBalanceServiceImpl stock=new ProjectStockBalanceServiceImpl();set(stock,"warehouseService",warehouse);set(stock,"unifiedStockService",proxy(unified));
        set(stock,"projectStockBalanceMapper",session.getMapper(ProjectStockBalanceMapper.class));set(stock,"projectStockLedgerMapper",session.getMapper(ProjectStockLedgerMapper.class));

        set(stock,"applicationEventPublisher",mock(org.springframework.context.ApplicationEventPublisher.class));
        fifoFacts=session.getMapper(ProjectStockFifoMapper.class);
        ProjectStockFifoService fifo=new ProjectStockFifoService();
        set(fifo,"warehouseService",warehouse);set(fifo,"unifiedStockService",proxy(unified));
        set(fifo,"stockBalanceService",proxy(stock));set(fifo,"fifoMapper",fifoFacts);
        set(fifo,"consumptionMapper",session.getMapper(ProjectStockBatchConsumptionMapper.class));
        ProjectStockBatchTraceService traceTarget=new ProjectStockBatchTraceService();
        set(traceTarget,"batchMapper",session.getMapper(ProjectStockBatchMapper.class));
        set(traceTarget,"consumptionMapper",session.getMapper(ProjectStockBatchConsumptionMapper.class));
        set(traceTarget,"priceRevisionMapper",session.getMapper(ProjectStockBatchPriceRevisionMapper.class));
        set(traceTarget,"factsMapper",session.getMapper(ProjectStockBatchFactsMapper.class));
        set(traceTarget,"warehouseMapper",session.getMapper(ProjectWarehouseMapper.class));
        batchTrace=proxy(traceTarget);
        fifoService=proxy(fifo);
        stockService=proxy(stock);
        ProjectStockInboundBatchService target=new ProjectStockInboundBatchService();
        sourceFacts=session.getMapper(ProjectStockInboundBatchMapper.class);
        set(target,"sourceMapper",sourceFacts);set(target,"batchMapper",session.getMapper(ProjectStockBatchMapper.class));
        set(target,"fifoMapper",fifoFacts);set(target,"warehouseService",warehouse);set(target,"unifiedStockService",proxy(unified));
        service=proxy(target); configureReversal(session,ds,warehouse);trace.sql.clear();
    }
    Object reversal;
    org.springframework.context.ApplicationListener<cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent> listener;
    org.flowable.engine.ProcessEngine engine;
    cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceServiceImpl bpm;
    ProjectFulfillmentProgressService fulfillment;
    static Class<?> required(String name){try{return Class.forName("cn.iocoder.yudao.module.project."+name);}catch(ClassNotFoundException ex){throw new AssertionError("PH2-036 C1 功能尚未实现："+name,ex);}}
    Object instance(String name){try{return required(name).newInstance();}catch(Exception ex){throw new AssertionError(ex);}}
    Object invoke(Object object,String name,Object... args){
        for(java.lang.reflect.Method method:object.getClass().getMethods()) if(method.getName().equals(name)&&method.getParameterCount()==args.length){
            try{return method.invoke(object,args);}catch(java.lang.reflect.InvocationTargetException ex){Throwable cause=ex.getCause();if(cause instanceof RuntimeException)throw(RuntimeException)cause;if(cause instanceof Error)throw(Error)cause;throw new AssertionError(cause);}catch(Exception ex){throw new AssertionError(ex);}}
        throw new AssertionError("缺少方法："+name);
    }
    void configureReversal(SqlSessionTemplate session,DriverManagerDataSource ds,ProjectWarehouseServiceImpl warehouse) throws Exception {
        cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl logs=new cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl();
        set(logs,"projectOperationLogMapper",session.getMapper(ProjectOperationLogMapper.class));
        cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService purchase=new cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService();
        set(purchase,"inboundMapper",session.getMapper(ProjectPurchaseInboundMapper.class));set(purchase,"itemMapper",session.getMapper(ProjectPurchaseInboundItemMapper.class));
        set(purchase,"planMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper.class));
        set(purchase,"projectMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class));
        cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundSourceService purchaseSource=new cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundSourceService();
        set(purchaseSource,"projectMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class));
        set(purchase,"sourceService",purchaseSource);
        set(purchase,"stockService",stockService);set(purchase,"warehouseService",warehouse);set(purchase,"operationLogService",logs);
        ProjectProductInboundServiceImpl product=new ProjectProductInboundServiceImpl();
        set(product,"projectProductInboundMapper",session.getMapper(ProjectProductInboundMapper.class));set(product,"projectProductInboundItemMapper",session.getMapper(ProjectProductInboundItemMapper.class));
        set(product,"projectMaterialMapper",session.getMapper(ProjectMaterialMapper.class));set(product,"projectStockBalanceService",stockService);
        fulfillment=mock(ProjectFulfillmentProgressService.class);
        doAnswer(inv->{assertNotNull(session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class).selectByIdForUpdate(inv.getArgument(0)));return null;}).when(fulfillment).lockProjectForUpdate(anyLong());
        set(product,"projectFulfillmentProgressService",fulfillment);set(product,"projectOperationLogService",logs);set(product,"warehouseService",warehouse);
        Object sources=instance("service.material.ProjectInboundReversalSourceService");
        set(sources,"purchaseMapper",session.getMapper(ProjectPurchaseInboundMapper.class));set(sources,"productMapper",session.getMapper(ProjectProductInboundMapper.class));
        set(sources,"planMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper.class));
        set(sources,"projectMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class));
        set(sources,"inboundBatchService",service);set(sources,"fifoMapper",fifoFacts);set(sources,"factsMapper",session.getMapper(required("dal.mysql.material.ProjectInboundReversalFactsMapper")));
        set(sources,"traceService",batchTrace);set(sources,"purchaseService",proxy(purchase));set(sources,"productService",proxy(product));
        cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigServiceImpl processConfig=new cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigServiceImpl();
        set(processConfig,"objectDefMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper.class));
        Object application=instance("service.material.ProjectInboundReversalService");
        set(application,"reversalMapper",session.getMapper(required("dal.mysql.material.ProjectInboundReversalMapper")));set(application,"sourceService",proxy(sources));
        set(application,"processConfigService",processConfig);set(application,"operationLogService",logs);
        reversal=proxy(application);
        Object bridge=instance("service.approval.ProjectInboundReversalApprovalEventListener");set(bridge,"reversalService",reversal);
        listener=(org.springframework.context.ApplicationListener<cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent>)bridge;
        org.springframework.context.event.SimpleApplicationEventMulticaster events=new org.springframework.context.event.SimpleApplicationEventMulticaster();events.addApplicationListener(listener);
        bpm=new cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceServiceImpl();
        set(bpm,"processDefinitionService",mock(cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService.class));
        set(bpm,"messageService",mock(cn.iocoder.yudao.module.bpm.service.message.BpmMessageService.class));
        set(bpm,"processInstanceEventPublisher",new cn.iocoder.yudao.module.bpm.framework.flowable.core.event.BpmProcessInstanceEventPublisher(event->events.multicastEvent((org.springframework.context.ApplicationEvent)event)));
        cn.iocoder.yudao.module.bpm.framework.flowable.core.listener.BpmProcessInstanceEventListener engineListener=new cn.iocoder.yudao.module.bpm.framework.flowable.core.listener.BpmProcessInstanceEventListener();
        set(engineListener,"processInstanceService",bpm);
        org.flowable.spring.SpringProcessEngineConfiguration engineConfig=new org.flowable.spring.SpringProcessEngineConfiguration();
        engineConfig.setDataSource(ds);engineConfig.setTransactionManager(tx);engineConfig.setDatabaseSchemaUpdate("true");engineConfig.setAsyncExecutorActivate(false);
        engine=engineConfig.buildProcessEngine();
        set(bpm,"runtimeService",engine.getRuntimeService());set(bpm,"historyService",engine.getHistoryService());
        // 专属上例部署的清理不属于本例业务；清理完成后实际注册生产监听器，再运行所有场景。
        for(org.flowable.engine.repository.Deployment old:engine.getRepositoryService().createDeploymentQuery().list())engine.getRepositoryService().deleteDeployment(old.getId(),true);
        engine.getRuntimeService().addEventListener(engineListener);
        deploy("reversal_test",false);deploy("reversal_instant",true);
        jdbc.update("INSERT INTO project_object_def(object_code,object_name,table_name,object_type,enable_process,default_process_key,status,tenant_id) VALUES('project_inbound_reversal','入库数量冲销','project_inbound_reversal',1,1,'reversal_test',0,1)");
        // 启动API仅替换表单/流程配置的外层装配：真实Flowable启动和生产完成Listener/Service/Convert/Publisher不mock。
        set(application,"processInstanceApi",new cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi(){
            public String createProcessInstance(Long user,cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO request){
                Map<String,Object> vars=new HashMap<>(request.getVariables());vars.put("PROCESS_STATUS",1);
                // 专用自动结束夹具定义实际处理人，验证同步回调时序，不代表已配置生产自动审批。
                if(request.getProcessDefinitionKey().equals("reversal_instant")){vars.put("PROCESS_OPERATOR_USER_ID",30L);vars.put("PROCESS_ORIGINAL_REASON","自动流程夹具");}
                org.flowable.common.engine.impl.identity.Authentication.setAuthenticatedUserId(user.toString());
                try{return engine.getRuntimeService().createProcessInstanceBuilder().processDefinitionKey(request.getProcessDefinitionKey()).businessKey(request.getBusinessKey()).tenantId(TenantContextHolder.getTenantId().toString()).variables(vars).start().getId();}
                finally{org.flowable.common.engine.impl.identity.Authentication.setAuthenticatedUserId(null);}
            }
            public void cancelProcessInstanceByAdmin(Long user,String id,String reason){throw new UnsupportedOperationException("C1不提供撤回");}
        });
    }
    void deploy(String key,boolean instant){
        org.flowable.bpmn.model.BpmnModel model=new org.flowable.bpmn.model.BpmnModel();org.flowable.bpmn.model.Process process=new org.flowable.bpmn.model.Process();process.setId(key);process.setName(key);process.setExecutable(true);model.addProcess(process);
        org.flowable.bpmn.model.StartEvent start=new org.flowable.bpmn.model.StartEvent();start.setId("start");process.addFlowElement(start);
        org.flowable.bpmn.model.EndEvent end=new org.flowable.bpmn.model.EndEvent();end.setId("end");process.addFlowElement(end);
        if(!instant){org.flowable.bpmn.model.UserTask task=new org.flowable.bpmn.model.UserTask();task.setId("approve");task.setName("数量冲销审批");task.setAssignee("30");process.addFlowElement(task);process.addFlowElement(new org.flowable.bpmn.model.SequenceFlow("start","approve"));process.addFlowElement(new org.flowable.bpmn.model.SequenceFlow("approve","end"));}
        else process.addFlowElement(new org.flowable.bpmn.model.SequenceFlow("start","end"));
        engine.getRepositoryService().createDeployment().tenantId("1").addBpmnModel(key+".bpmn20.xml",model).deploy();
    }
    Long submit(String type,long source,String key,String reason){
        Object request=instance("service.material.ProjectInboundReversalSubmitReqDTO");
        set(request,"sourceType",type);set(request,"sourceDocumentId",source);set(request,"warehouseId",11L);set(request,"requestKey",key);set(request,"reason",reason);
        return(Long)invoke(reversal,"submit",request,30L);
    }
    String state(Long id){return jdbc.queryForObject("SELECT approval_status FROM project_inbound_reversal WHERE id=?",String.class,id);}
    String process(Long id){return jdbc.queryForObject("SELECT process_instance_id FROM project_inbound_reversal WHERE id=?",String.class,id);}
    void decide(Long id,boolean approved){
        String pi=process(id);org.flowable.task.api.Task task=engine.getTaskService().createTaskQuery().processInstanceId(pi).singleResult();assertNotNull(task);
        assertEquals("30",task.getAssignee());
        Map<String,Object> vars=new HashMap<>();
        vars.put(cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_STATUS,approved?2:3);
        vars.put(cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID,30L);
        vars.put(cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_ORIGINAL_REASON,approved?"同意冲销":"原因不充分");
        read(()->{engine.getTaskService().complete(task.getId(),vars);return null;});
    }
    private String dockerOutput(String...args)throws Exception{
        List<String> command=new ArrayList<>();command.add("docker");command.addAll(Arrays.asList(args));
        Process process=new ProcessBuilder(command).redirectErrorStream(true).start();
        if(!process.waitFor(10,TimeUnit.SECONDS)){process.destroyForcibly();fail("PH2-036本机Docker身份核验超时，拒绝数据库操作");}
        String output;try(Scanner scanner=new Scanner(process.getInputStream(),"UTF-8").useDelimiter("\\A")){output=scanner.hasNext()?scanner.next().trim():"";}
        assertEquals(0,process.exitValue(),"PH2-036本机Docker身份核验失败："+output);return output;
    }
    @AfterEach void cleanup(){try{trace.release();if(verified)jdbc.execute("DROP TRIGGER IF EXISTS ph2036_reversal_fail");if(engine!=null)engine.close();}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}}
    void login(long tenant){login(tenant,30L);}
    void login(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));}
    <T>T read(Supplier<T> action){TransactionTemplate template=new TransactionTemplate(tx);template.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);return template.execute(status->action.get());}
    int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
    void assertDecimal(String expected,BigDecimal actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(actual));}
    void set(Object obj,String field,Object value){ReflectionTestUtils.setField(obj,field,value);}
    @SuppressWarnings("unchecked") <T>T proxy(T target){ProxyFactory factory=new ProxyFactory(target);factory.setProxyTargetClass(true);factory.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));return(T)factory.getProxy();}
    @Intercepts(@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}))
    static class Trace implements Interceptor {
        final List<String> sql=new CopyOnWriteArrayList<>();
        volatile String pauseThread;volatile CountDownLatch reached,proceed;
        void pause(String thread){pauseThread=thread;reached=new CountDownLatch(1);proceed=new CountDownLatch(1);}
        void release(){if(proceed!=null)proceed.countDown();}
        @Override public Object intercept(Invocation inv)throws Throwable{
            String sqlText=((StatementHandler)inv.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");sql.add(sqlText);
            if(Thread.currentThread().getName().equals(pauseThread)&&sqlText.startsWith("insert into project_stock_batch (")){pauseThread=null;reached.countDown();assertTrue(proceed.await(10,TimeUnit.SECONDS));}
            return inv.proceed();
        }
    }
}
