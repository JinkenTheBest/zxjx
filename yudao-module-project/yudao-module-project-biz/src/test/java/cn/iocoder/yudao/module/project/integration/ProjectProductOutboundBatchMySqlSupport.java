package cn.iocoder.yudao.module.project.integration;
import cn.iocoder.yudao.module.project.service.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseBatchQueryService;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundSaveReqVO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;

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
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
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
public abstract class ProjectProductOutboundBatchMySqlSupport {
    static final String DATABASE="ph2_036_product_outbound_business";
    static final List<String> TABLES=Arrays.asList("project_cost_ledger","project_product_inbound_item","project_product_inbound","project_product_outbound_item","project_product_outbound","project_stock_batch_price_revision","project_stock_batch_consumption","project_stock_batch","project_operation_log","project_stock_ledger","project_stock_balance","project_material","project_warehouse","project_base");
    static final String CONTAINER="ph2-036-product-outbound-mysql-20261029";
    static final ObjectMapper JSON=new ObjectMapper();
    ProjectStockBalanceService stockService;
    ProjectProductOutboundService outbound;
    ProjectFulfillmentProgressService fulfillment;
    ProjectWarehouseBatchQueryService query;
    Object reversal;
    JdbcTemplate jdbc;
    DataSourceTransactionManager tx;
    ProjectStockInitializationService initialization;
    ProjectStockFifoService service;
    ProjectStockBatchTraceService batchTrace;
    ProjectStockFifoMapper fifoFacts;
    ProjectStockInitializationMapper facts;
    ProjectStockLedgerMapper publicLedgers;
    ProjectOperationLogMapper publicLogs;
    final Trace trace=new Trace();
    boolean verified;

    public static void main(String[] args) {
        org.junit.platform.launcher.listeners.SummaryGeneratingListener listener=new org.junit.platform.launcher.listeners.SummaryGeneratingListener();
        org.junit.platform.launcher.Launcher launcher=org.junit.platform.launcher.core.LauncherFactory.create();
        launcher.registerTestExecutionListeners(listener);
        launcher.execute(org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request().selectors(org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod("cn.iocoder.yudao.module.project.integration.ProjectProductOutboundBatchMySqlIT",args[0])).build());
        listener.getSummary().printTo(new java.io.PrintWriter(System.out,true));listener.getSummary().printFailuresTo(new java.io.PrintWriter(System.out,true));
        System.exit(listener.getSummary().getTestsFailedCount()==0&&listener.getSummary().getTestsSucceededCount()>0?0:1);
    }
    public static void verifyIdentity() throws Exception {
        assertEquals("desktop-linux",docker("context","show"));
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine",docker("--context","desktop-linux","context","inspect","desktop-linux","--format","{{.Endpoints.docker.Host}}"));
        String[] identity=docker("--context","desktop-linux","inspect",CONTAINER,"--format","{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}").split("\\|",-1);
        assertEquals(5,identity.length);assertEquals("/"+CONTAINER,identity[0]);
        assertEquals("PH2-036",JSON.readTree(identity[1]).path("codex.task").asText());
        assertEquals("product-outbound-fifo-test",JSON.readTree(identity[1]).path("purpose").asText());
        JsonNode ports=JSON.readTree(identity[2]).path("3306/tcp");assertEquals(1,ports.size());
        assertEquals("127.0.0.1",ports.get(0).path("HostIp").asText());assertEquals("13351",ports.get(0).path("HostPort").asText());
        assertEquals("true",identity[3]);for(JsonNode mount:JSON.readTree(identity[4]))assertNotEquals("bind",mount.path("Type").asText());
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
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13351/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        jdbc=new JdbcTemplate(ds);
        try(Connection c=ds.getConnection()){assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13351/"+DATABASE+"?"));}
        assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class)); verified=true;
        for(String table:TABLES) jdbc.execute("DROP TABLE IF EXISTS "+table);
        String schema=new String(Files.readAllBytes(Paths.get("db/schema.sql")),StandardCharsets.UTF_8);
        for(String table:TABLES) {
            if(table.equals("project_warehouse")) continue;
            Matcher m=Pattern.compile("CREATE TABLE IF NOT EXISTS "+table+"\\s*\\([\\s\\S]+?\\) ENGINE[^;]*;").matcher(schema);
            assertTrue(m.find(),"缺少真实表结构："+table); jdbc.execute(m.group());
        }
        String warehouseMigration=new String(Files.readAllBytes(Paths.get("db/project_phase2_warehouse_migration_20261022.sql")),StandardCharsets.UTF_8);
        Matcher warehouseDdl=Pattern.compile("CREATE TABLE IF NOT EXISTS project_warehouse\\s*\\([\\s\\S]+?\\) ENGINE[^;]*;").matcher(warehouseMigration);
        assertTrue(warehouseDdl.find(),"缺少既有仓库迁移的真实建表语句");jdbc.execute(warehouseDdl.group());
        jdbc.execute("ALTER TABLE project_stock_ledger MODIFY unit_price DECIMAL(24,8) NOT NULL DEFAULT 0 COMMENT '单价',MODIFY amount DECIMAL(42,12) NOT NULL DEFAULT 0 COMMENT '金额'");
        jdbc.execute("ALTER TABLE project_base ADD COLUMN customer_id BIGINT NULL");
        login(1L);
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(11,'A','物料库',0,1),(12,'B','备件库',0,1),(13,'C','停用仓',1,1),(14,'D','另一租户',0,2)");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(20,'M20','测试物料','件',0,0,1),(21,'M21','另一租户物料','件',0,0,2)");
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,tenant_id) VALUES(101,'VISIBLE','本人项目',30,7,1),(102,'HIDDEN','不可见项目',99,99,1),(201,'OTHER','另一租户项目',30,7,2)");
        jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(101,'cost_apply',990,'expense',12.34,'2026-10-01',1)");
        MybatisConfiguration config=new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        // 必须先绑定全局配置，再注册Mapper；否则MP的putIfAbsent会保留首次产生的空审计配置。
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        List<Class<?>> mappers=Arrays.asList(ProjectBaseMapper.class,ProjectProductOutboundMapper.class,ProjectProductOutboundItemMapper.class,ProjectWarehouseMapper.class,ProjectMaterialMapper.class,ProjectStockBalanceMapper.class,ProjectStockLedgerMapper.class,ProjectStockBatchMapper.class,ProjectOperationLogMapper.class,ProjectStockInitializationMapper.class,ProjectStockFifoMapper.class,ProjectStockBatchConsumptionMapper.class,ProjectStockBatchFactsMapper.class,ProjectStockBatchPriceRevisionMapper.class);
        for(Class<?> mapper:mappers) config.addMapper(mapper);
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
        facts=session.getMapper(ProjectStockInitializationMapper.class);
        publicLedgers=session.getMapper(ProjectStockLedgerMapper.class);
        publicLogs=session.getMapper(ProjectOperationLogMapper.class);
        ProjectWarehouseServiceImpl warehouse=new ProjectWarehouseServiceImpl();set(warehouse,"warehouseMapper",session.getMapper(ProjectWarehouseMapper.class));
        ProjectUnifiedStockService unified=new ProjectUnifiedStockService();set(unified,"warehouseService",warehouse);set(unified,"materialMapper",session.getMapper(ProjectMaterialMapper.class));set(unified,"balanceMapper",session.getMapper(ProjectStockBalanceMapper.class));
        ProjectStockBalanceServiceImpl stock=new ProjectStockBalanceServiceImpl();set(stock,"warehouseService",warehouse);set(stock,"unifiedStockService",proxy(unified));
        set(stock,"projectStockBalanceMapper",session.getMapper(ProjectStockBalanceMapper.class));set(stock,"projectStockLedgerMapper",session.getMapper(ProjectStockLedgerMapper.class));
        ProjectOperationLogServiceImpl logs=new ProjectOperationLogServiceImpl();set(logs,"projectOperationLogMapper",session.getMapper(ProjectOperationLogMapper.class));
        ProjectStockInitializationService target=new ProjectStockInitializationService();
        set(target,"warehouseService",warehouse);set(target,"unifiedStockService",proxy(unified));set(target,"stockBalanceService",proxy(stock));
        set(target,"operationLogService",logs);set(target,"stockBatchMapper",session.getMapper(ProjectStockBatchMapper.class));
        set(target,"initializationMapper",session.getMapper(ProjectStockInitializationMapper.class));
        initialization=proxy(target);
        set(stock,"applicationEventPublisher",mock(org.springframework.context.ApplicationEventPublisher.class));stockService=proxy(stock);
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
        service=proxy(fifo);
        if (org.springframework.util.ReflectionUtils.findField(ProjectProductOutboundServiceImpl.class,"fifoReversalService")!=null) {
            reversal=Class.forName("cn.iocoder.yudao.module.project.service.material.ProjectStockFifoReversalService").newInstance();
            set(reversal,"warehouseService",warehouse);set(reversal,"unifiedStockService",proxy(unified));set(reversal,"stockBalanceService",proxy(stock));
            set(reversal,"fifoMapper",fifoFacts);set(reversal,"factsMapper",session.getMapper(ProjectStockBatchFactsMapper.class));reversal=proxy(reversal);
        }
        ProjectProductOutboundServiceImpl out=new ProjectProductOutboundServiceImpl();
        set(out,"projectProductOutboundMapper",session.getMapper(ProjectProductOutboundMapper.class));set(out,"projectProductOutboundItemMapper",session.getMapper(ProjectProductOutboundItemMapper.class));
        set(out,"projectMaterialMapper",session.getMapper(ProjectMaterialMapper.class));set(out,"projectStockBalanceService",proxy(stock));set(out,"warehouseService",warehouse);
        fulfillment=mock(ProjectFulfillmentProgressService.class);
        doAnswer(call->{assertNotNull(session.getMapper(ProjectBaseMapper.class).selectByIdForUpdate(call.getArgument(0)));return null;}).when(fulfillment).lockProjectForUpdate(anyLong());
        set(out,"projectFulfillmentProgressService",fulfillment);set(out,"projectCustomIndexService",mock(ProjectCustomIndexService.class));set(out,"projectOperationLogService",logs);
        if(reversal!=null){set(out,"fifoService",service);set(out,"fifoReversalService",reversal);}
        outbound=proxy(out);
        ProjectWarehouseBatchQueryService queryTarget=new ProjectWarehouseBatchQueryService();
        set(queryTarget,"factsMapper",session.getMapper(ProjectStockBatchFactsMapper.class));set(queryTarget,"traceService",batchTrace);set(queryTarget,"warehouseMapper",session.getMapper(ProjectWarehouseMapper.class));
        AdminUserApi users=mock(AdminUserApi.class);when(users.getUserList(anyCollection())).thenAnswer(call->{List<AdminUserRespDTO> result=new ArrayList<>();for(Long id:(Collection<Long>)call.getArgument(0))result.add(new AdminUserRespDTO().setId(id).setNickname("人员"+id));return result;});
        set(queryTarget,"userApi",users);if(reversal!=null)set(queryTarget,"fifoReversalService",reversal);query=proxy(queryTarget);trace.sql.clear();
    }

    long addBatch(String qty,String price){
        jdbc.update("INSERT INTO project_product_inbound(id,inbound_no,project_id,inbound_date,status,confirm_user_id,confirm_time,tenant_id) VALUES(900,'RK-900',101,'2026-10-29','confirmed',30,NOW(),1)");
        stockService.increaseStock(ProjectStockAdjustReqDTO.builder().materialId(20L).projectId(101L).warehouseCode("A").qty(new BigDecimal(qty)).unitPrice(new BigDecimal(price)).amount(new BigDecimal(qty).multiply(new BigDecimal(price))).bizType("product_inbound").bizId(900L).bizItemId(901L).bizNo("RK-900").unit("件").operatorUserId(30L).idempotencyKey("product_inbound:900:901").build());
        long ledger=jdbc.queryForObject("SELECT id FROM project_stock_ledger WHERE idempotency_key='product_inbound:900:901'",Long.class);
        jdbc.update("INSERT INTO project_stock_batch(source_type,source_id,source_document_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_code,material_name,unit,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version,tenant_id) VALUES('product_inbound',901,900,?,11,'A','物料库',20,'M20','测试物料','件','2026-10-30',?,?,?,?,0,1)",ledger,new BigDecimal(qty),new BigDecimal(qty),new BigDecimal(price),new BigDecimal(price));
        return jdbc.queryForObject("SELECT MAX(id) FROM project_stock_batch",Long.class);
    }
    long create(long project,long warehouse,long material,String... quantities){
        ProjectProductOutboundSaveReqVO request=new ProjectProductOutboundSaveReqVO();request.setProjectId(project);request.setWarehouseId(String.valueOf(warehouse));request.setOutboundNo("CK-"+UUID.randomUUID());request.setOutboundDate(java.time.LocalDate.of(2026,10,29));
        List<ProjectProductOutboundSaveReqVO.Item> lines=new ArrayList<>();for(String qty:quantities){ProjectProductOutboundSaveReqVO.Item line=new ProjectProductOutboundSaveReqVO.Item();line.setMaterialId(material);line.setWarehouseId(warehouse);line.setQty(new BigDecimal(qty));line.setUnitPrice(new BigDecimal("999"));line.setProductName("测试成品");line.setUnit("件");lines.add(line);}request.setItems(lines);return outbound.createProductOutbound(request);
    }
    long seed(String qty,String price){initialization.confirm(req(qty,price));return jdbc.queryForObject("SELECT MAX(id) FROM project_stock_batch",Long.class);}
    String state(){Map<String,Object> rows=new LinkedHashMap<>();for(String table:TABLES)rows.put(table,jdbc.queryForList("SELECT * FROM "+table+" ORDER BY id"));return rows.toString();}
    public static javax.sql.DataSource legacyDocumentDataSource() throws Exception {
        verifyIdentity();JdbcTemplate admin=new JdbcTemplate(new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13351/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true","root",""));assertEquals(DATABASE,admin.queryForObject("SELECT DATABASE()",String.class));
        admin.execute("CREATE DATABASE IF NOT EXISTS "+DATABASE+"_legacy CHARACTER SET utf8mb4");
        javax.sql.DataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13351/"+DATABASE+"_legacy?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");cleanLegacyDocumentDatabase(new JdbcTemplate(ds));return ds;
    }
    public static void cleanLegacyDocumentDatabase(JdbcTemplate target) throws Exception {
        verifyIdentity();assertEquals(DATABASE+"_legacy",target.queryForObject("SELECT DATABASE()",String.class));
        try(Connection c=target.getDataSource().getConnection()){assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13351/"+DATABASE+"_legacy?"));}
        for(String table:TABLES)target.execute("DROP TABLE IF EXISTS "+table);
    }
    @AfterEach void cleanup(){try{trace.release();if(verified)jdbc.execute("DROP TRIGGER IF EXISTS ph2036_fifo_fail");}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}}
    void login(long tenant){login(tenant,30L);}
    void login(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));}
    <T>T read(Supplier<T> action){TransactionTemplate template=new TransactionTemplate(tx);template.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);return template.execute(status->action.get());}
    ProjectStockInitializationReqVO req(String qty,String price){ProjectStockInitializationReqVO req=new ProjectStockInitializationReqVO();req.setWarehouseId("11");req.setMaterialId("20");req.setQuantity(qty==null?null:new BigDecimal(qty));req.setUnitPrice(price==null?null:new BigDecimal(price));return req;}
    int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
    void assertDecimal(String expected,BigDecimal actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(actual));}
    void set(Object obj,String field,Object value){ReflectionTestUtils.setField(obj,field,value);}
    @SuppressWarnings("unchecked") <T>T proxy(T target){ProxyFactory factory=new ProxyFactory(target);factory.setProxyTargetClass(true);factory.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));return(T)factory.getProxy();}
    @Intercepts(@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}))
    static class Trace implements Interceptor {
        final List<String> sql=new CopyOnWriteArrayList<>();
        final Map<String,Set<Integer>> isolations=new ConcurrentHashMap<>();
        volatile Set<String> gated=Collections.emptySet();
        void gate(String... threads){gated=new HashSet<>(Arrays.asList(threads));reached=new CountDownLatch(threads.length);proceed=new CountDownLatch(1);}
        volatile String pauseThread;volatile CountDownLatch reached,proceed;
        void pause(String thread){pauseThread=thread;reached=new CountDownLatch(1);proceed=new CountDownLatch(1);}
        void release(){if(proceed!=null)proceed.countDown();}
        @Override public Object intercept(Invocation inv)throws Throwable{
            isolations.computeIfAbsent(Thread.currentThread().getName(),key->ConcurrentHashMap.newKeySet()).add(((Connection)inv.getArgs()[0]).getTransactionIsolation());
            String sqlText=((StatementHandler)inv.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");sql.add(sqlText);
            if(Thread.currentThread().getName().equals(pauseThread)&&sqlText.startsWith("insert into project_stock_batch_consumption")){pauseThread=null;reached.countDown();assertTrue(proceed.await(10,TimeUnit.SECONDS));}
            if(gated.contains(Thread.currentThread().getName())&&sqlText.startsWith("insert into project_stock_ledger")){reached.countDown();assertTrue(proceed.await(20,TimeUnit.SECONDS));}
            return inv.proceed();
        }
    }
}
