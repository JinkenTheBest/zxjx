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
abstract class ProjectStockInitializationMySqlSupport {
    static final String DATABASE="ph2_035_initialization_business";
    static final List<String> TABLES=Arrays.asList("project_stock_batch_price_revision","project_stock_batch_consumption","project_stock_batch","project_operation_log","project_stock_ledger","project_stock_balance","project_material","project_warehouse","project_base");
    JdbcTemplate jdbc;
    DataSourceTransactionManager tx;
    ProjectStockInitializationService service;
    ProjectStockFifoService fifo;
    ProjectStockFifoReversalService reversal;
    ProjectStockBatchTraceService batchTrace;
    ProjectStockInitializationMapper facts;
    ProjectStockLedgerMapper publicLedgers;
    ProjectOperationLogMapper publicLogs;
    final Trace trace=new Trace();
    boolean verified;

    @BeforeEach void setup() throws Exception {
        assertEquals("desktop-linux",dockerOutput("context","show"),"拒绝非本机Docker上下文");
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine",dockerOutput("--context","desktop-linux","context","inspect","desktop-linux","--format","{{.Endpoints.docker.Host}}"),"拒绝非本机Docker端点");
        String identity=dockerOutput("--context","desktop-linux","inspect","ph2-035-initialization-mysql-20261026","--format",
                "{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}");
        String[] parts=identity.split("\\|",-1); assertEquals(5,parts.length);
        ObjectMapper json=new ObjectMapper();
        assertEquals("/ph2-035-initialization-mysql-20261026",parts[0]);
        assertEquals("PH2-035",json.readTree(parts[1]).path("codex.task").asText());
        assertEquals("stock-initialization-test",json.readTree(parts[1]).path("purpose").asText());
        JsonNode ports=json.readTree(parts[2]).path("3306/tcp"); assertEquals(1,ports.size());
        assertEquals("127.0.0.1",ports.get(0).path("HostIp").asText()); assertEquals("13338",ports.get(0).path("HostPort").asText());
        assertEquals("true",parts[3]);
        for(JsonNode mount:json.readTree(parts[4])) assertNotEquals("bind",mount.path("Type").asText());
        DriverManagerDataSource admin=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13338/?useSSL=false&allowPublicKeyRetrieval=true", "root", "");
        new JdbcTemplate(admin).execute("CREATE DATABASE IF NOT EXISTS "+DATABASE+" CHARACTER SET utf8mb4");
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13338/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        jdbc=new JdbcTemplate(ds);
        try(Connection c=ds.getConnection()){assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13338/"+DATABASE+"?"));}
        assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class)); verified=true;
        for(String table:TABLES) jdbc.execute("DROP TABLE IF EXISTS "+table);
        String schema=new String(Files.readAllBytes(Paths.get("db/schema.sql")),StandardCharsets.UTF_8);
        for(String table:TABLES) {
            if(table.equals("project_warehouse")) continue;
            Matcher m=Pattern.compile("CREATE TABLE IF NOT EXISTS "+table+"\\s*\\([\\s\\S]+?\\) ENGINE[^;]*;").matcher(schema);
            assertTrue(m.find(),"缺少真实表结构："+table); jdbc.execute(m.group());
        }
        jdbc.execute("CREATE TABLE project_warehouse(id BIGINT PRIMARY KEY,code VARCHAR(64),name VARCHAR(200),status INT,initial_price_required BIT DEFAULT 1,creator VARCHAR(64),updater VARCHAR(64),create_time DATETIME,update_time DATETIME,deleted BIT DEFAULT 0,tenant_id BIGINT DEFAULT 1)");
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
        List<Class<?>> mappers=Arrays.asList(ProjectWarehouseMapper.class,ProjectMaterialMapper.class,ProjectStockBalanceMapper.class,ProjectStockLedgerMapper.class,ProjectStockBatchMapper.class,ProjectOperationLogMapper.class,ProjectStockInitializationMapper.class,ProjectInitializationMaterialMapper.class,ProjectStockFifoMapper.class,ProjectStockBatchConsumptionMapper.class,ProjectStockBatchFactsMapper.class,ProjectStockBatchPriceRevisionMapper.class);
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
        ProjectInitializationMaterialService resolver = new ProjectInitializationMaterialService();
        set(resolver,"identityMapper",session.getMapper(ProjectInitializationMaterialMapper.class));set(resolver,"unifiedStockService",proxy(unified));
        set(target,"initializationMaterialService",proxy(resolver));
        set(stock,"applicationEventPublisher",mock(org.springframework.context.ApplicationEventPublisher.class));
        ProjectStockFifoService fifoTarget = new ProjectStockFifoService();
        set(fifoTarget,"warehouseService",warehouse);set(fifoTarget,"unifiedStockService",proxy(unified));set(fifoTarget,"stockBalanceService",proxy(stock));
        set(fifoTarget,"fifoMapper",session.getMapper(ProjectStockFifoMapper.class));set(fifoTarget,"consumptionMapper",session.getMapper(ProjectStockBatchConsumptionMapper.class));fifo=proxy(fifoTarget);
        ProjectStockFifoReversalService reverseTarget = new ProjectStockFifoReversalService();
        set(reverseTarget,"warehouseService",warehouse);set(reverseTarget,"unifiedStockService",proxy(unified));set(reverseTarget,"stockBalanceService",proxy(stock));
        set(reverseTarget,"fifoMapper",session.getMapper(ProjectStockFifoMapper.class));set(reverseTarget,"factsMapper",session.getMapper(ProjectStockBatchFactsMapper.class));reversal=proxy(reverseTarget);
        ProjectStockBatchTraceService traceTarget = new ProjectStockBatchTraceService();
        set(traceTarget,"batchMapper",session.getMapper(ProjectStockBatchMapper.class));set(traceTarget,"consumptionMapper",session.getMapper(ProjectStockBatchConsumptionMapper.class));
        set(traceTarget,"priceRevisionMapper",session.getMapper(ProjectStockBatchPriceRevisionMapper.class));set(traceTarget,"factsMapper",session.getMapper(ProjectStockBatchFactsMapper.class));
        set(traceTarget,"warehouseMapper",session.getMapper(ProjectWarehouseMapper.class));batchTrace=proxy(traceTarget);
        service=proxy(target);trace.sql.clear();
    }
    private String dockerOutput(String...args)throws Exception{
        List<String> command=new ArrayList<>();command.add("docker");command.addAll(Arrays.asList(args));
        Process process=new ProcessBuilder(command).redirectErrorStream(true).start();
        if(!process.waitFor(10,TimeUnit.SECONDS)){process.destroyForcibly();fail("PH2-035本机Docker身份核验超时，拒绝数据库操作");}
        String output;try(Scanner scanner=new Scanner(process.getInputStream(),"UTF-8").useDelimiter("\\A")){output=scanner.hasNext()?scanner.next().trim():"";}
        assertEquals(0,process.exitValue(),"PH2-035本机Docker身份核验失败："+output);return output;
    }
    @AfterEach void cleanup(){try{trace.release();if(verified)jdbc.execute("DROP TRIGGER IF EXISTS ph2035_init_fail");}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}}
    void login(long tenant){login(tenant,30L);}
    void login(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));}
    <T>T read(Supplier<T> action){TransactionTemplate template=new TransactionTemplate(tx);template.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);return template.execute(status->action.get());}
    ProjectStockInitializationReqVO req(String qty,String price){ProjectStockInitializationReqVO req=new ProjectStockInitializationReqVO();req.setWarehouseId("11");req.setMaterialId("20");req.setQuantity(qty==null?null:new BigDecimal(qty));req.setUnitPrice(price==null?null:new BigDecimal(price));return req;}
    int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
    void assertEmpty(){assertEquals(0,count("project_operation_log"));assertEquals(0,count("project_stock_batch"));assertEquals(0,count("project_stock_ledger"));assertEquals(0,count("project_stock_balance"));assertDecimal("0",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));assertDecimal("0",jdbc.queryForObject("SELECT available_stock FROM project_material WHERE id=20",BigDecimal.class));}
    void assertDecimal(String expected,BigDecimal actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(actual));}
    void set(Object obj,String field,Object value){ReflectionTestUtils.setField(obj,field,value);}
    @SuppressWarnings("unchecked") <T>T proxy(T target){ProxyFactory factory=new ProxyFactory(target);factory.setProxyTargetClass(true);factory.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));return(T)factory.getProxy();}
    Future<ProjectStockInitializationRespVO> worker(ExecutorService pool,String name,ProjectStockInitializationReqVO req){return pool.submit(()->{Thread.currentThread().setName(name);login(1L);try{return service.confirm(req);}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}});}
    @Intercepts(@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}))
    static class Trace implements Interceptor {
        final List<String> sql=new CopyOnWriteArrayList<>();
        volatile String pauseThread;volatile CountDownLatch reached,proceed;
        void pause(String thread){pauseThread=thread;reached=new CountDownLatch(1);proceed=new CountDownLatch(1);}
        void release(){if(proceed!=null)proceed.countDown();}
        @Override public Object intercept(Invocation inv)throws Throwable{
            String sqlText=((StatementHandler)inv.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");sql.add(sqlText);
            if(Thread.currentThread().getName().equals(pauseThread)&&sqlText.startsWith("insert into project_operation_log")){pauseThread=null;reached.countDown();assertTrue(proceed.await(10,TimeUnit.SECONDS));}
            if(sqlText.contains("project_stock_ledger")&&sqlText.startsWith("select"))assertEquals(Connection.TRANSACTION_READ_COMMITTED,((Connection)inv.getArgs()[0]).getTransactionIsolation());
            return inv.proceed();
        }
    }
}
