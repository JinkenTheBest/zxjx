package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.approval.*;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.material.*;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.*;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 真实验收入库保存/确认/批次/FIFO/成本/详情和数据库插件；履约容量、索引和流程发起为外围替身。
 * BPM仅发起API替身和手工状态事件，独立SQL状态夹具证明同事务，不代表真实引擎或HTTP验收。 */
public abstract class ProjectProductInboundBatchMySqlSupport {
    static final String DATABASE="ph2_036_product_inbound", CONTAINER="ph2-036-product-inbound-mysql-20261029";
    static final List<String> TABLES=Arrays.asList("project_product_inbound_item","project_product_inbound","project_stock_batch_consumption","project_stock_batch_price_revision","project_stock_batch",
            "project_stock_ledger","project_stock_balance","project_company_cost","project_cost_ledger","project_operation_log",
            "project_material_requisition_item","project_material_requisition","project_receipt_record","project_material","project_warehouse","project_base","ph2036d_bpm_fixture");
    static final ObjectMapper JSON=new ObjectMapper().registerModule(new JavaTimeModule());
    JdbcTemplate jdbc;
    DataSourceTransactionManager tx;
    ProjectMaterialRequisitionService service;
    ProjectProductInboundService inbound;
    ProjectProductInboundDetailQueryService detail;
    ProjectFulfillmentProgressService fulfillment;
    ProjectApplicationApprovalService approval;
    ProjectMaterialRequisitionApprovalEventListener listener;
    ProjectStockFifoService fifo;
    ProjectMaterialRequisitionMapper headers;
    PermissionCommonApi permissions;
    final Trace trace=new Trace();
    boolean verified;

    public static void verifyIdentity() throws Exception {
        assertEquals("desktop-linux",docker("context","show"));
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine",docker("--context","desktop-linux","context","inspect","desktop-linux","--format","{{.Endpoints.docker.Host}}"));
        String[] identity=docker("--context","desktop-linux","inspect",CONTAINER,"--format","{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}").split("\\|",-1);
        assertEquals(5,identity.length);assertEquals("/"+CONTAINER,identity[0]);
        assertEquals("PH2-036",JSON.readTree(identity[1]).path("codex.task").asText());
        assertEquals("product-inbound-confirm-test",JSON.readTree(identity[1]).path("purpose").asText());
        JsonNode ports=JSON.readTree(identity[2]).path("3306/tcp");assertEquals(1,ports.size());
        assertEquals("127.0.0.1",ports.get(0).path("HostIp").asText());assertEquals("13350",ports.get(0).path("HostPort").asText());
        assertEquals("true",identity[3]);for(JsonNode mount:JSON.readTree(identity[4]))assertNotEquals("bind",mount.path("Type").asText());
    }
    /** 原WarehouseTest仅换装本任务专属子库，不占用原035容器。 */
    public static javax.sql.DataSource legacyDocumentDataSource() throws Exception {
        verifyIdentity();
        JdbcTemplate admin=new JdbcTemplate(new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13350/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true","root",""));
        assertEquals(DATABASE,admin.queryForObject("SELECT DATABASE()",String.class));
        admin.execute("CREATE DATABASE IF NOT EXISTS "+DATABASE+"_legacy CHARACTER SET utf8mb4");
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13350/"+DATABASE+"_legacy?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        cleanLegacyDocumentDatabase(new JdbcTemplate(ds));return ds;
    }
    public static void cleanLegacyDocumentDatabase(JdbcTemplate target) throws Exception {
        verifyIdentity();assertEquals(DATABASE+"_legacy",target.queryForObject("SELECT DATABASE()",String.class));
        try(Connection c=target.getDataSource().getConnection()){assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13350/"+DATABASE+"_legacy?"));}
        for(String table:Arrays.asList("project_stock_batch","project_product_inbound_item","project_product_inbound","project_stock_ledger","project_stock_balance","project_material","project_warehouse"))target.execute("DROP TABLE IF EXISTS "+table);
    }
    static String docker(String... args) throws Exception {
        List<String> command=new ArrayList<>();command.add("docker");Collections.addAll(command,args);
        Process process=new ProcessBuilder(command).redirectErrorStream(true).start();
        java.io.ByteArrayOutputStream output=new java.io.ByteArrayOutputStream();byte[] bytes=new byte[4096];int size;
        while((size=process.getInputStream().read(bytes))!=-1)output.write(bytes,0,size);
        assertTrue(process.waitFor(30,TimeUnit.SECONDS));String result=new String(output.toByteArray(),StandardCharsets.UTF_8).trim();
        assertEquals(0,process.exitValue(),result);return result;
    }
    @BeforeEach void setup() throws Exception {
        verifyIdentity();
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13350/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        jdbc=new JdbcTemplate(ds);assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class));verified=true;
        dropTriggers();
        jdbc.execute("CREATE TABLE IF NOT EXISTS ph2036d_bpm_fixture(id BIGINT PRIMARY KEY,status VARCHAR(20)) ENGINE=InnoDB");
        for(String table:TABLES)jdbc.execute("DELETE FROM "+table);
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,total_cost_amount,received_amount,profit_amount,profit_rate,tenant_id) VALUES(100,'P100','本人项目',7,8,12.34,100,87.66,87.66,1),(200,'P200','无权项目',99,99,0,0,0,0,1),(300,'P300','他租户',7,8,0,0,0,0,2)");
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(11,'A','甲仓',0,1),(12,'B','乙仓',0,1),(13,'X','他租户仓',0,2)");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,reference_price,tenant_id) VALUES(20,'M20','材料20','件',0,0,999,1),(21,'M21','材料21','件',0,0,999,1)");
        jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(100,'cost_apply',900,'expense',12.34,'2026-10-01',1)");
        jdbc.update("INSERT INTO project_company_cost(occur_date,cost_type,amount,source_type,source_id,operator_user_id,tenant_id) VALUES('2026-10-01','其他',56.78,'MANUAL',900,7,1)");
        // 该夹具仅固定实际落库流水日期，测试业务必须从真实持久化create_time取成本日期。
        jdbc.execute("CREATE TRIGGER ph2036d_outbound_date BEFORE INSERT ON project_stock_ledger FOR EACH ROW SET NEW.create_time=IF(NEW.direction='out','2026-11-02 16:00:00',NEW.create_time)");
        login(1L,7L);permissions=mock(PermissionCommonApi.class);restrictDepartments(8L);
        MybatisConfiguration config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        for(Class<?> mapper:Arrays.asList(ProjectMaterialRequisitionMapper.class,ProjectMaterialRequisitionItemMapper.class,ProjectMaterialMapper.class,
                ProjectStockLedgerMapper.class,ProjectStockBalanceMapper.class,ProjectStockBatchMapper.class,ProjectStockFifoMapper.class,
                ProjectStockBatchConsumptionMapper.class,ProjectBaseMapper.class,ProjectWarehouseMapper.class,ProjectCostLedgerMapper.class,
                ProjectCompanyCostMapper.class,ProjectOperationLogMapper.class,ProjectReceiptRecordMapper.class,ProjectProductInboundMapper.class,ProjectProductInboundItemMapper.class,ProjectStockInboundBatchMapper.class,ProjectProductInboundDetailQueryMapper.class))config.addMapper(mapper);
        MybatisPlusInterceptor plugin=new MybatisPlusInterceptor();plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        ProjectDataPermissionConfiguration permissionConfig=new ProjectDataPermissionConfiguration();
        DeptDataPermissionRule departments=new DeptDataPermissionRule(permissions);permissionConfig.projectDeptDataPermissionRuleCustomizer().customize(departments);
        new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugin,new DataPermissionRuleFactoryImpl(Arrays.asList(permissionConfig.projectResourceDataPermissionRule(permissions),departments)));
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);factory.setGlobalConfig(global);factory.setPlugins(plugin,trace);
        SqlSessionTemplate session=new SqlSessionTemplate(factory.getObject());tx=new DataSourceTransactionManager(ds);headers=session.getMapper(ProjectMaterialRequisitionMapper.class);
        ProjectWarehouseServiceImpl warehouse=new ProjectWarehouseServiceImpl();set(warehouse,"warehouseMapper",session.getMapper(ProjectWarehouseMapper.class));
        ProjectUnifiedStockService unified=new ProjectUnifiedStockService();set(unified,"warehouseService",warehouse);set(unified,"materialMapper",session.getMapper(ProjectMaterialMapper.class));set(unified,"balanceMapper",session.getMapper(ProjectStockBalanceMapper.class));
        ProjectStockBalanceServiceImpl balance=new ProjectStockBalanceServiceImpl();set(balance,"warehouseService",warehouse);set(balance,"unifiedStockService",proxy(unified));
        set(balance,"projectStockBalanceMapper",session.getMapper(ProjectStockBalanceMapper.class));set(balance,"projectStockLedgerMapper",session.getMapper(ProjectStockLedgerMapper.class));set(balance,"applicationEventPublisher",mock(ApplicationEventPublisher.class));
        ProjectMaterialRequisitionStockService oldStock=new ProjectMaterialRequisitionStockService();set(oldStock,"warehouseService",warehouse);set(oldStock,"stockService",proxy(balance));set(oldStock,"materialMapper",session.getMapper(ProjectMaterialMapper.class));
        ProjectStockFifoService fifoTarget=new ProjectStockFifoService();set(fifoTarget,"warehouseService",warehouse);set(fifoTarget,"unifiedStockService",proxy(unified));set(fifoTarget,"stockBalanceService",proxy(balance));
        set(fifoTarget,"fifoMapper",session.getMapper(ProjectStockFifoMapper.class));set(fifoTarget,"consumptionMapper",session.getMapper(ProjectStockBatchConsumptionMapper.class));fifo=proxy(fifoTarget);
        ProjectCostLedgerServiceImpl costTarget=new ProjectCostLedgerServiceImpl();set(costTarget,"projectBaseMapper",session.getMapper(ProjectBaseMapper.class));set(costTarget,"projectCostLedgerMapper",session.getMapper(ProjectCostLedgerMapper.class));
        ProjectCostLedgerService cost=proxy(costTarget);
        ProjectStatsServiceImpl statsTarget=new ProjectStatsServiceImpl();set(statsTarget,"projectBaseMapper",session.getMapper(ProjectBaseMapper.class));set(statsTarget,"projectCostLedgerMapper",session.getMapper(ProjectCostLedgerMapper.class));set(statsTarget,"projectReceiptRecordMapper",session.getMapper(ProjectReceiptRecordMapper.class));
        ProjectStatsServiceImpl stats=proxy(statsTarget);
        ProjectOperationLogServiceImpl logsTarget=new ProjectOperationLogServiceImpl();set(logsTarget,"projectOperationLogMapper",session.getMapper(ProjectOperationLogMapper.class));ProjectOperationLogServiceImpl logs=proxy(logsTarget);
        ProjectMaterialRequisitionServiceImpl target=new ProjectMaterialRequisitionServiceImpl();
        set(target,"projectMaterialRequisitionMapper",headers);set(target,"projectMaterialRequisitionItemMapper",session.getMapper(ProjectMaterialRequisitionItemMapper.class));set(target,"projectMaterialMapper",session.getMapper(ProjectMaterialMapper.class));
        if(org.springframework.util.ReflectionUtils.findField(target.getClass(),"projectStockLedgerMapper")!=null)set(target,"projectStockLedgerMapper",session.getMapper(ProjectStockLedgerMapper.class));
        ProjectMaterialRequisitionOwnershipPolicy ownership=new ProjectMaterialRequisitionOwnershipPolicy();set(ownership,"projectBaseMapper",session.getMapper(ProjectBaseMapper.class));set(target,"ownershipPolicy",ownership);
        set(target,"warehouseService",warehouse);set(target,"requisitionStockService",proxy(oldStock));set(target,"applicationActionPolicy",new ProjectApplicationActionPolicy());
        BpmProcessInstanceApi bpm=mock(BpmProcessInstanceApi.class);set(target,"processInstanceApi",bpm);
        ProjectApplicationProcessConfigService configs=mock(ProjectApplicationProcessConfigService.class);when(configs.getMaterialRequisitionProcessKey()).thenReturn("material-flow");when(configs.matchesMaterialRequisitionProcessKey("material-flow")).thenReturn(true);set(target,"projectApplicationProcessConfigService",configs);
        set(target,"projectCustomIndexService",mock(ProjectCustomIndexService.class));set(target,"projectOperationLogService",logs);set(target,"applicationEventPublisher",mock(ApplicationEventPublisher.class));
        // 首轮红测装配既有真实生产路径；实现类出现后同一夹具自动装配其真实事务代理，绝不mock成本/汇总。
        if(org.springframework.util.ReflectionUtils.findField(target.getClass(),"postingService")!=null){
            Object company=Class.forName("cn.iocoder.yudao.module.project.service.companycost.ProjectMaterialRequisitionCompanyCostService").newInstance();set(company,"companyCostMapper",session.getMapper(ProjectCompanyCostMapper.class));
            Object posting=Class.forName("cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionPostingService").newInstance();
            set(posting,"requisitionMapper",headers);set(posting,"projectMapper",session.getMapper(ProjectBaseMapper.class));set(posting,"fifoService",fifo);set(posting,"costLedgerService",cost);set(posting,"companyCostService",proxy(company));set(posting,"statsService",stats);set(target,"postingService",proxy(posting));
        }
        ProjectStockInboundBatchService batchTarget=new ProjectStockInboundBatchService();
        set(batchTarget,"sourceMapper",session.getMapper(ProjectStockInboundBatchMapper.class));set(batchTarget,"batchMapper",session.getMapper(ProjectStockBatchMapper.class));
        set(batchTarget,"fifoMapper",session.getMapper(ProjectStockFifoMapper.class));set(batchTarget,"warehouseService",warehouse);set(batchTarget,"unifiedStockService",proxy(unified));
        ProjectProductInboundServiceImpl inboundTarget=new ProjectProductInboundServiceImpl();
        set(inboundTarget,"projectProductInboundMapper",session.getMapper(ProjectProductInboundMapper.class));set(inboundTarget,"projectProductInboundItemMapper",session.getMapper(ProjectProductInboundItemMapper.class));
        set(inboundTarget,"projectMaterialMapper",session.getMapper(ProjectMaterialMapper.class));set(inboundTarget,"projectStockBalanceService",proxy(balance));set(inboundTarget,"warehouseService",warehouse);
        fulfillment=mock(ProjectFulfillmentProgressService.class);
        doAnswer(call->{assertNotNull(session.getMapper(ProjectBaseMapper.class).selectByIdForUpdate(call.getArgument(0)));return null;}).when(fulfillment).lockProjectForUpdate(anyLong());
        set(inboundTarget,"projectFulfillmentProgressService",fulfillment);set(inboundTarget,"projectCustomIndexService",mock(ProjectCustomIndexService.class));set(inboundTarget,"projectOperationLogService",logs);
        if(org.springframework.util.ReflectionUtils.findField(inboundTarget.getClass(),"inboundBatchService")!=null)set(inboundTarget,"inboundBatchService",proxy(batchTarget));
        inbound=proxy(inboundTarget);
        detail=new ProjectProductInboundDetailQueryService();set(detail,"inboundService",inbound);set(detail,"mapper",session.getMapper(ProjectProductInboundDetailQueryMapper.class));
        ProjectWarehouseResponseAssembler assembler=mock(ProjectWarehouseResponseAssembler.class);when(assembler.fillInbound(any(cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO.class))).thenAnswer(call->call.getArgument(0));set(detail,"warehouseResponseAssembler",assembler);detail=proxy(detail);
        service=proxy(target);
        ProjectApplicationApprovalServiceImpl approveTarget=new ProjectApplicationApprovalServiceImpl();set(approveTarget,"projectMaterialRequisitionMapper",headers);set(approveTarget,"projectMaterialRequisitionService",service);
        if(org.springframework.util.ReflectionUtils.findField(approveTarget.getClass(),"projectMaterialRequisitionItemMapper")!=null)set(approveTarget,"projectMaterialRequisitionItemMapper",session.getMapper(ProjectMaterialRequisitionItemMapper.class));
        set(approveTarget,"projectCostLedgerService",cost);set(approveTarget,"projectStatsService",stats);set(approveTarget,"projectOperationLogService",logs);approval=proxy(approveTarget);
        listener=new ProjectMaterialRequisitionApprovalEventListener();set(listener,"projectApplicationApprovalService",approval);set(listener,"projectApplicationProcessConfigService",configs);
        assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(service));assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(cost));assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(stats));trace.sql.clear();trace.errors.clear();
    }
    @AfterEach void finish(){try{trace.release();if(verified)dropTriggers();}finally{DataPermissionContextHolder.clear();TenantContextHolder.clear();SecurityContextHolder.clearContext();}}
    void dropTriggers(){for(String name:Arrays.asList("ph2036d_outbound_date","ph2036d_fail_tail","ph2036d_fail_batch"))jdbc.execute("DROP TRIGGER IF EXISTS "+name);}
    static void set(Object target,String field,Object value){ReflectionTestUtils.setField(target,field,value);}
    @SuppressWarnings("unchecked") <T>T proxy(T target){ProxyFactory factory=new ProxyFactory(target);factory.setProxyTargetClass(true);factory.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));return(T)factory.getProxy();}
    void login(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));}
    void restrictDepartments(long dept){when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(false).setDeptIds(Collections.singleton(dept)));login(1L,7L);}
    ProjectMaterialRequisitionSaveReqVO.Item item(long warehouse,long material,String qty){ProjectMaterialRequisitionSaveReqVO.Item i=new ProjectMaterialRequisitionSaveReqVO.Item();i.setWarehouseId(warehouse);i.setMaterialId(material);i.setQty(new BigDecimal(qty));i.setUnitPrice(new BigDecimal("999"));return i;}
    long create(String owner,ProjectMaterialRequisitionSaveReqVO.Item... items){ProjectMaterialRequisitionSaveReqVO req=new ProjectMaterialRequisitionSaveReqVO();req.setOwnerType(owner);req.setProjectId("PROJECT".equals(owner)?100L:null);req.setRequisitionNo("LL-"+UUID.randomUUID());req.setReason("实际FIFO领料");req.setItems(Arrays.asList(items));long id=service.createMaterialRequisition(7L,8L,req);
        jdbc.update("UPDATE project_material_requisition SET approval_status='processing',process_instance_id=?,create_time='2026-10-31 10:00:00' WHERE id=?","process-"+id,id);jdbc.update("INSERT INTO ph2036d_bpm_fixture VALUES(?,'processing')",id);return id;}
    void approve(long id,long operator){new TransactionTemplate(tx).execute(status->{jdbc.update("UPDATE ph2036d_bpm_fixture SET status='approved' WHERE id=?",id);BpmProcessInstanceStatusEvent event=new BpmProcessInstanceStatusEvent(this);event.setId("process-"+id);event.setProcessDefinitionKey("material-flow");event.setBusinessKey(String.valueOf(id));event.setStatus(BpmProcessInstanceStatusEnum.APPROVE.getStatus());event.setOperatorUserId(operator);event.setOriginalReason("同意");listener.onApplicationEvent(event);return null;});}
    int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
    String snapshot(){Map<String,Object> result=new LinkedHashMap<>();for(String table:TABLES)result.put(table,jdbc.queryForList("SELECT * FROM "+table+" ORDER BY id"));try{return JSON.writeValueAsString(result);}catch(Exception e){throw new AssertionError(e);}}
    void decimal(String expected,Object actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(new BigDecimal(actual.toString())));}
    @Intercepts({@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}),@Signature(type=StatementHandler.class,method="update",args={Statement.class}),@Signature(type=StatementHandler.class,method="query",args={Statement.class,org.apache.ibatis.session.ResultHandler.class})})
    public static class Trace implements Interceptor {
        public final List<String> sql=new CopyOnWriteArrayList<>(),errors=new CopyOnWriteArrayList<>();
        volatile Set<String> gated=Collections.emptySet();volatile CountDownLatch reached,proceed;volatile boolean gateInsert;
        void gateFirstInsert(String... threads){gate(threads);gateInsert=true;}
        void gate(String... threads){gateInsert=false;gated=new HashSet<>(Arrays.asList(threads));reached=new CountDownLatch(threads.length);proceed=new CountDownLatch(1);}
        void release(){if(proceed!=null)proceed.countDown();}
        @Override public Object intercept(Invocation inv)throws Throwable{String text=((StatementHandler)inv.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");String thread=Thread.currentThread().getName();
            if("prepare".equals(inv.getMethod().getName())){sql.add(thread+"|"+text);if(gated.contains(thread)&&(gateInsert?text.startsWith("insert into project_stock_ledger"):text.startsWith("select")&&text.contains("project_stock_batch_consumption")&&text.contains("for update"))){reached.countDown();assertTrue(proceed.await(15,TimeUnit.SECONDS),"独立源单并发栅栏超时");}}
            try{return inv.proceed();}catch(Throwable error){for(Throwable cause=error;cause!=null;cause=cause.getCause())if(cause instanceof SQLException){SQLException e=(SQLException)cause;String detail=thread+" SQLState="+e.getSQLState()+" code="+e.getErrorCode()+" message="+e.getMessage()+" SQL="+text;errors.add(detail);System.out.println(detail);break;}throw error;}}
    }
}
