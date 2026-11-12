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
abstract class ProjectStockFifoMySqlSupport {
    static final String DATABASE="ph2_032_requisition_posting";
    static final List<String> TABLES=Arrays.asList("project_stock_batch_price_revision","project_stock_batch_consumption","project_stock_batch","project_operation_log","project_stock_ledger","project_stock_balance","project_material","project_warehouse","project_base");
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

    @BeforeEach void setup() throws Exception {
        cn.iocoder.yudao.module.project.integration.ProjectMaterialRequisitionPostingMySqlSupport.verifyIdentity();
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13345/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        jdbc=new JdbcTemplate(ds);
        try(Connection c=ds.getConnection()){assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13345/"+DATABASE+"?"));}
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
        login(1L);
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(11,'A','物料库',0,1),(12,'B','备件库',0,1),(13,'C','停用仓',1,1),(14,'D','另一租户',0,2)");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(20,'M20','测试物料','件',0,0,1),(21,'M21','另一租户物料','件',0,0,2)");
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,tenant_id) VALUES(101,'VISIBLE','本人项目',30,7,1),(102,'HIDDEN','不可见项目',99,99,1),(201,'OTHER','另一租户项目',30,7,2)");
        MybatisConfiguration config=new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        // 必须先绑定全局配置，再注册Mapper；否则MP的putIfAbsent会保留首次产生的空审计配置。
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        List<Class<?>> mappers=Arrays.asList(ProjectWarehouseMapper.class,ProjectMaterialMapper.class,ProjectStockBalanceMapper.class,ProjectStockLedgerMapper.class,ProjectStockBatchMapper.class,ProjectOperationLogMapper.class,ProjectStockInitializationMapper.class,ProjectStockFifoMapper.class,ProjectStockBatchConsumptionMapper.class,ProjectStockBatchFactsMapper.class,ProjectStockBatchPriceRevisionMapper.class);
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
        service=proxy(fifo);trace.sql.clear();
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
        volatile String pauseThread;volatile CountDownLatch reached,proceed;
        void pause(String thread){pauseThread=thread;reached=new CountDownLatch(1);proceed=new CountDownLatch(1);}
        void release(){if(proceed!=null)proceed.countDown();}
        @Override public Object intercept(Invocation inv)throws Throwable{
            String sqlText=((StatementHandler)inv.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");sql.add(sqlText);
            if(Thread.currentThread().getName().equals(pauseThread)&&sqlText.startsWith("insert into project_stock_batch_consumption")){pauseThread=null;reached.countDown();assertTrue(proceed.await(10,TimeUnit.SECONDS));}
            return inv.proceed();
        }
    }
}
