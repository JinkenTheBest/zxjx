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
abstract class ProjectProductInboundDetailMySqlSupport {
    static final String DATABASE="ph2_033_product_detail";
    static final List<String> TABLES=Arrays.asList("project_acceptance_record", "project_purchase_inbound_item","project_purchase_inbound","project_product_inbound_item","project_product_inbound","project_stock_batch_price_revision","project_stock_batch_consumption","project_stock_batch","project_operation_log","project_stock_ledger","project_stock_balance","project_material","project_warehouse","project_base");
    final ObjectMapper json = new ObjectMapper().registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
    cn.iocoder.yudao.module.project.controller.admin.material.ProjectProductInboundController controller;
    ProjectProductInboundService inbound;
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
        assertEquals("desktop-linux",dockerOutput("context","show"),"拒绝非本机Docker上下文");
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine",dockerOutput("--context","desktop-linux","context","inspect","desktop-linux","--format","{{.Endpoints.docker.Host}}"),"拒绝非本机Docker端点");
        String identity=dockerOutput("--context","desktop-linux","inspect","ph2-033-product-detail-mysql-20261029","--format",
                "{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}");
        String[] parts=identity.split("\\|",-1); assertEquals(5,parts.length);
        ObjectMapper json=new ObjectMapper();
        assertEquals("/ph2-033-product-detail-mysql-20261029",parts[0]);
        assertEquals("PH2-033",json.readTree(parts[1]).path("codex.task").asText());
        assertEquals("product-inbound-detail-test",json.readTree(parts[1]).path("purpose").asText());
        JsonNode ports=json.readTree(parts[2]).path("3306/tcp"); assertEquals(1,ports.size());
        assertEquals("127.0.0.1",ports.get(0).path("HostIp").asText()); assertEquals("13349",ports.get(0).path("HostPort").asText());
        assertEquals("true",parts[3]);
        for(JsonNode mount:json.readTree(parts[4])) assertNotEquals("bind",mount.path("Type").asText());
        DriverManagerDataSource admin=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13349/?useSSL=false&allowPublicKeyRetrieval=true", "root", "");
        new JdbcTemplate(admin).execute("CREATE DATABASE IF NOT EXISTS "+DATABASE+" CHARACTER SET utf8mb4");
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13349/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        jdbc=new JdbcTemplate(ds);
        try(Connection c=ds.getConnection()){assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13349/"+DATABASE+"?"));}
        assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class)); verified=true;
        for(String table:TABLES) jdbc.execute("DROP TABLE IF EXISTS "+table);
        String schema=new String(Files.readAllBytes(Paths.get("db/schema.sql")),StandardCharsets.UTF_8).replace("`", "");
        for(String table:TABLES) {
            if(table.equals("project_warehouse")) continue;
            Matcher m=Pattern.compile("CREATE TABLE IF NOT EXISTS "+table+"\\s*\\([\\s\\S]+?\\) ENGINE[^;]*;").matcher(schema);
            assertTrue(m.find(),"缺少真实表结构："+table); jdbc.execute(m.group());
        }
        jdbc.execute("CREATE TABLE project_warehouse(id BIGINT PRIMARY KEY,code VARCHAR(64),name VARCHAR(200),status INT,creator VARCHAR(64),updater VARCHAR(64),create_time DATETIME,update_time DATETIME,deleted BIT DEFAULT 0,tenant_id BIGINT DEFAULT 1)");
        jdbc.execute("ALTER TABLE project_stock_ledger MODIFY unit_price DECIMAL(24,8),MODIFY amount DECIMAL(42,12)");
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
        config.addMapper(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class);
        config.addMapper(cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper.class);
        Class<?> detailMapper = optional("dal.mysql.material.ProjectProductInboundDetailQueryMapper");
        if (detailMapper != null) config.addMapper(detailMapper);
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
        service=proxy(target);
        ProjectProductInboundServiceImpl inboundTarget = new ProjectProductInboundServiceImpl();
        set(inboundTarget,"projectProductInboundMapper",session.getMapper(ProjectProductInboundMapper.class));
        set(inboundTarget,"projectProductInboundItemMapper",session.getMapper(ProjectProductInboundItemMapper.class));
        set(inboundTarget,"projectMaterialMapper",session.getMapper(ProjectMaterialMapper.class));
        set(inboundTarget,"warehouseService",warehouse);set(inboundTarget,"projectStockBalanceService",stockService);
        set(inboundTarget,"projectFulfillmentProgressService",mock(ProjectFulfillmentProgressService.class));
        set(inboundTarget,"projectCustomIndexService",mock(cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService.class));
        set(inboundTarget,"projectOperationLogService",mock(cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService.class));
        inbound=proxy(inboundTarget);
        ProjectWarehouseResponseAssembler assembler=new ProjectWarehouseResponseAssembler();
        cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler names=new cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler();
        set(names,"projectBaseMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class));
        set(assembler,"projectResponseNameAssembler",names);set(assembler,"materialMapper",session.getMapper(ProjectMaterialMapper.class));
        set(assembler,"acceptanceRecordMapper",session.getMapper(cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper.class));
        cn.iocoder.yudao.module.system.api.user.AdminUserApi users=mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
        when(users.getUserList(anyCollection())).thenReturn(Collections.emptyList());set(assembler,"adminUserApi",users);
        controller=new cn.iocoder.yudao.module.project.controller.admin.material.ProjectProductInboundController();
        set(controller,"projectProductInboundService",inbound);set(controller,"warehouseResponseAssembler",assembler);
        Class<?> queryClass=optional("service.material.ProjectProductInboundDetailQueryService");
        if(queryClass!=null){Object query=queryClass.newInstance();set(query,"inboundService",inbound);set(query,"mapper",session.getMapper(detailMapper));set(query,"warehouseResponseAssembler",assembler);set(controller,"detailQueryService",proxy(query));}
        jdbc.update("INSERT INTO project_acceptance_record(id,acceptance_no,project_id,status,qualified_qty,tenant_id) VALUES(301,'YS-301',101,'approved',1000,1)");
        trace.sql.clear();
    }
    private String dockerOutput(String...args)throws Exception{
        List<String> command=new ArrayList<>();command.add("docker");command.addAll(Arrays.asList(args));
        Process process=new ProcessBuilder(command).redirectErrorStream(true).start();
        if(!process.waitFor(10,TimeUnit.SECONDS)){process.destroyForcibly();fail("PH2-033本机Docker身份核验超时，拒绝数据库操作");}
        String output;try(Scanner scanner=new Scanner(process.getInputStream(),"UTF-8").useDelimiter("\\A")){output=scanner.hasNext()?scanner.next().trim():"";}
        assertEquals(0,process.exitValue(),"PH2-033本机Docker身份核验失败："+output);return output;
    }
    @AfterEach void cleanup(){try{trace.release();if(verified)jdbc.execute("DROP TRIGGER IF EXISTS ph2036_batch_fail");}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}}
    void login(long tenant){login(tenant,30L);}
    void login(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));}
    <T>T read(Supplier<T> action){TransactionTemplate template=new TransactionTemplate(tx);template.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);return template.execute(status->action.get());}
    int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
    void assertDecimal(String expected,BigDecimal actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(actual));}
    void set(Object obj,String field,Object value){ReflectionTestUtils.setField(obj,field,value);}
    @SuppressWarnings("unchecked") <T>T proxy(T target){ProxyFactory factory=new ProxyFactory(target);factory.setProxyTargetClass(true);factory.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));return(T)factory.getProxy();}
    static Class<?> optional(String name){try{return Class.forName("cn.iocoder.yudao.module.project."+name);}catch(ClassNotFoundException absent){return null;}}
    String snapshot() throws Exception {Map<String,Object> rows=new LinkedHashMap<>();for(String table:TABLES)rows.put(table,jdbc.queryForList("SELECT * FROM "+table+" ORDER BY id"));return json.writeValueAsString(rows);}
    void assertReadOnly(){for(String sql:trace.sql){assertFalse(sql.matches("(?s).*(for update|for share|lock in share).*"),sql);assertFalse(sql.matches("^(insert|update|delete|replace).*"),sql);assertFalse(sql.contains("project_stock_batch_consumption")||sql.contains("project_stock_batch_price_revision")||sql.contains("project_cost"),sql);}}
    @Intercepts({@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}),@Signature(type=StatementHandler.class,method="query",args={java.sql.Statement.class,org.apache.ibatis.session.ResultHandler.class})})
    static class Trace implements Interceptor {
        final List<String> sql=new CopyOnWriteArrayList<>();
        volatile String pauseThread;volatile CountDownLatch reached,proceed;
        void pause(String thread){pauseThread=thread;reached=new CountDownLatch(1);proceed=new CountDownLatch(1);}
        void release(){if(proceed!=null)proceed.countDown();}
        @Override public Object intercept(Invocation inv)throws Throwable{
            String text=((StatementHandler)inv.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
            if(inv.getMethod().getName().equals("prepare"))sql.add(text);
            Object result=inv.proceed();
            if(inv.getMethod().getName().equals("query")&&Thread.currentThread().getName().equals(pauseThread)&&text.contains(" from project_product_inbound ")){pauseThread=null;reached.countDown();assertTrue(proceed.await(15,TimeUnit.SECONDS));}
            return result;
        }
    }
}
