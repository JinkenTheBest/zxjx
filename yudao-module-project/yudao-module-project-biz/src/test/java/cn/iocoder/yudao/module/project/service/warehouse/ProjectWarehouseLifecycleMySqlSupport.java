package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.service.material.*;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.*;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.sql.SQLException;
import java.sql.Statement;
import static org.junit.jupiter.api.Assertions.*;

/** 专属MySQL夹具与真实SQL观测；无业务mock，不接触共享数据库。 */
public abstract class ProjectWarehouseLifecycleMySqlSupport extends BaseDbUnitTest {
    static final long TENANT = 993537L, OTHER = 993538L, WAREHOUSE = 99353701L, MATERIAL = 99353702L;
    static final String CODE = "PH2035_LIFECYCLE";
    static final List<String> TABLES = Arrays.asList("project_purchase_inbound_item", "project_purchase_inbound",
            "project_product_inbound_item", "project_product_inbound", "project_material_requisition_item",
            "project_material_requisition", "project_stock_ledger", "project_stock_balance", "project_material", "project_warehouse");
    @Resource ProjectWarehouseService warehouses;
    @Resource ProjectWarehouseLifecycleService lifecycle;
    @Resource ProjectStockBalanceService stock;
    @Resource ProjectStockBatchPostingService batch;
    @Resource cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper materialMapper;
    @Resource PlatformTransactionManager transactionManager;
    @Resource SqlSessionFactory sqlSessionFactory;
    @Resource SqlTrace trace;
    JdbcTemplate jdbc;
    boolean dedicatedVerified;

    @BeforeEach void setupDatabase() throws Exception {
        DataSource source = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource();
        jdbc = new JdbcTemplate(source);
        verifyDedicatedDatabase(jdbc, "ph2_035_lifecycle");
        dedicatedVerified = true;
        clean();
        TenantContextHolder.setTenantId(TENANT);
        login();
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(?,?,'生命周期仓',0,?)", WAREHOUSE,CODE,TENANT);
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(?,?,'生命周期物料','件',0,0,?)", MATERIAL,"PH2035",TENANT);
        trace.reset();
    }

    /** 旧入出库断言复用真实MySQL锁；仅可创建、清理两个明确授权的任务子库。 */
    public static DataSource legacyDocumentDataSource(String kind) throws Exception {
        String database = legacyDatabase(kind);
        JdbcTemplate admin = new JdbcTemplate(mysqlDataSource("ph2_035_lifecycle"));
        verifyDedicatedDatabase(admin, "ph2_035_lifecycle");
        admin.execute("CREATE DATABASE IF NOT EXISTS " + database + " CHARACTER SET utf8mb4");
        DataSource source = mysqlDataSource(database);
        cleanLegacyDocumentDatabase(new JdbcTemplate(source), kind);
        return source;
    }

    public static void cleanLegacyDocumentDatabase(JdbcTemplate target, String kind) throws Exception {
        verifyDedicatedDatabase(target, legacyDatabase(kind));
        for (String table : Arrays.asList("project_product_" + kind + "_item", "project_product_" + kind,
                "project_stock_ledger", "project_stock_balance", "project_material", "project_warehouse")) {
            target.execute("DROP TABLE IF EXISTS " + table);
        }
    }

    private static String legacyDatabase(String kind) {
        assertTrue("inbound".equals(kind) || "outbound".equals(kind), "只允许PH2-035指定入出库子库");
        return "ph2_035_lifecycle_" + kind;
    }

    private static DataSource mysqlDataSource(String database) {
        return new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13337/" + database
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "");
    }

    private static void verifyDedicatedDatabase(JdbcTemplate target, String database) throws Exception {
        Process inspect = new ProcessBuilder("docker", "inspect", "ph2-035-lifecycle-mysql-20261026", "--format",
                "{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}").start();
        if (!inspect.waitFor(10, TimeUnit.SECONDS)) { inspect.destroyForcibly(); fail("PH2-035专属容器核验超时"); }
        String identity;
        try (Scanner scanner=new Scanner(inspect.getInputStream(),"UTF-8").useDelimiter("\\A")) { identity=scanner.hasNext()?scanner.next().trim():""; }
        assertEquals(0, inspect.exitValue());
        String[] parts=identity.split("\\|",-1); assertEquals(4,parts.length);
        assertEquals("/ph2-035-lifecycle-mysql-20261026",parts[0]);
        assertEquals("PH2-035",new ObjectMapper().readTree(parts[1]).path("codex.task").asText());
        assertEquals("lifecycle-20261026",new ObjectMapper().readTree(parts[1]).path("codex.scope").asText());
        assertEquals("true",parts[3]);
        JsonNode ports = new ObjectMapper().readTree(parts[2]).path("3306/tcp");
        assertEquals(1, ports.size());
        assertEquals("127.0.0.1", ports.get(0).path("HostIp").asText());
        assertEquals("13337", ports.get(0).path("HostPort").asText());
        try (Connection connection = Objects.requireNonNull(target.getDataSource()).getConnection()) {
            assertTrue(connection.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13337/" + database + "?"));
        }
        assertEquals(database, target.queryForObject("SELECT DATABASE()", String.class));
        assertEquals("InnoDB", target.queryForObject("SELECT @@default_storage_engine", String.class));
    }
    @AfterEach void cleanup() {
        try { trace.reset(); if (dedicatedVerified) clean(); }
        finally { TenantContextHolder.clear(); org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
    }
    void clean() {
        jdbc.execute("DROP TRIGGER IF EXISTS ph2035_lifecycle_fail");
        for (String table : TABLES) jdbc.update("DELETE FROM " + table + " WHERE tenant_id IN (?,?)",TENANT,OTHER);
    }
    void balance(long material, long tenant, String code, Object current, Object available, Object locked, boolean deleted) {
        jdbc.update("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,current_qty,available_qty,locked_qty,tenant_id,deleted) VALUES(?,0,?,?,?,?,?,?)",
                material,code,current,available,locked,tenant,deleted);
    }
    int status() { return jdbc.queryForObject("SELECT status FROM project_warehouse WHERE id=?",Integer.class,WAREHOUSE); }
    void document(String kind, long id, String state, long headTenant, long itemTenant, long warehouse, boolean headDeleted, boolean itemDeleted) {
        String table = "project_" + kind;
        if ("purchase_inbound".equals(kind)) {
            jdbc.update("INSERT INTO " + table + "(id,inbound_no,project_id,plan_approval_id,plan_no,inbound_date,total_qty,status,tenant_id,deleted) VALUES(?, ?,0,1,'P',CURRENT_DATE,1,?,?,?)",id,"L"+id,state,headTenant,headDeleted);
            jdbc.update("INSERT INTO " + table + "_item(inbound_id,plan_item_id,material_id,warehouse_id,warehouse_code,warehouse_name,material_name,qty,unit_price,amount,tenant_id,deleted) VALUES(?,1,?,?,?,'仓','料',1,1,1,?,?)",id,MATERIAL,warehouse,CODE,itemTenant,itemDeleted);
        } else if ("product_inbound".equals(kind)) {
            jdbc.update("INSERT INTO " + table + "(id,inbound_no,project_id,inbound_date,status,warehouse_code,tenant_id,deleted) VALUES(?,?,0,CURRENT_DATE,?,'WRONG_HEAD',?,?)",id,"L"+id,state,headTenant,headDeleted);
            jdbc.update("INSERT INTO " + table + "_item(inbound_id,material_id,warehouse_id,warehouse_code,warehouse_name,product_name,qty,tenant_id,deleted) VALUES(?,?,?,?,'仓','料',1,?,?)",id,MATERIAL,warehouse,CODE,itemTenant,itemDeleted);
        } else {
            jdbc.update("INSERT INTO " + table + "(id,requisition_no,project_id,applicant_user_id,applicant_dept_id,approval_status,tenant_id,deleted) VALUES(?,?,0,1,1,?,?,?)",id,"L"+id,state,headTenant,headDeleted);
            jdbc.update("INSERT INTO " + table + "_item(requisition_id,material_id,warehouse_id,warehouse_code,warehouse_name,qty,tenant_id,deleted) VALUES(?,?,?,?,'仓',1,?,?)",id,MATERIAL,warehouse,CODE,itemTenant,itemDeleted);
        }
    }
    ProjectStockAdjustReqDTO adjust(String key) {
        return ProjectStockAdjustReqDTO.builder().materialId(MATERIAL).projectId(0L).warehouseCode(CODE)
                .unit("件").qty(BigDecimal.ONE).unitPrice(BigDecimal.ONE).amount(BigDecimal.ONE)
                .bizType("PH2035_LIFECYCLE").bizId(1L).bizItemId(1L).idempotencyKey(key).operatorUserId(993537L).build();
    }
    void batchIn(String key) {
        batch.postBatch(ProjectStockBatchPostReqDTO.builder().requestId(key).action("POST").bizType("PH2035_LIFECYCLE")
                .bizId(1L).mutations(Collections.singletonList(ProjectStockMutationDTO.builder().materialId(MATERIAL)
                        .projectId(0L).warehouseCode(CODE).unit("件").direction("in").quantity(BigDecimal.ONE)
                        .unitPrice(BigDecimal.ONE).amount(BigDecimal.ONE).idempotencyKey(key).build())).build());
    }
    void tx(Runnable action) {
        TransactionTemplate template=new TransactionTemplate(transactionManager);
        template.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
        template.execute(s -> { action.run(); return null; });
    }
    Future<?> worker(ExecutorService executor, String name, Runnable action) {
        return executor.submit(() -> { Thread.currentThread().setName(name); TenantContextHolder.setTenantId(TENANT);login();
            try { action.run(); } finally { TenantContextHolder.clear();org.springframework.security.core.context.SecurityContextHolder.clearContext(); } });
    }
    void login() {
        cn.iocoder.yudao.framework.security.core.LoginUser user=new cn.iocoder.yudao.framework.security.core.LoginUser()
                .setId(993536L).setTenantId(TENANT).setVisitTenantId(TENANT)
                .setUserType(cn.iocoder.yudao.framework.common.enums.UserTypeEnum.ADMIN.getValue());
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(user,null,Collections.emptyList()));
    }
    void await(CountDownLatch latch) {
        try { assertTrue(latch.await(8,TimeUnit.SECONDS),"并发检查点超时"); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new AssertionError(ex); }
    }
    void assertWaiting(Future<?> future) throws Exception {
        assertThrows(TimeoutException.class, () -> future.get(250,TimeUnit.MILLISECONDS),"事务应等待真实仓库锁");
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits",Integer.class) > 0,
                "必须观察到MySQL真实行锁等待，不能以线程延迟代替");
    }
    void shutdown(ExecutorService executor) throws Exception {
        executor.shutdownNow(); assertTrue(executor.awaitTermination(10,TimeUnit.SECONDS));
    }
    @TestConfiguration(proxyBeanMethods=false)
    @EnableTransactionManagement(proxyTargetClass=true)
    static class Config {
        @Bean static BeanFactoryPostProcessor tenantBeforeSession() {
            return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("lifecycleTenant");
        }
        @Bean TenantLineInnerInterceptor lifecycleTenant(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor,tenant,0);
            PermissionCommonApi permission=org.mockito.Mockito.mock(PermissionCommonApi.class);
            org.mockito.Mockito.when(permission.getDeptDataPermission(org.mockito.Mockito.anyLong())).thenReturn(
                    new DeptDataPermissionRespDTO().setAll(true).setDeptIds(Collections.emptySet()).setSelf(false));
            org.mockito.Mockito.when(permission.getDeptDataPermission(993537L)).thenReturn(new DeptDataPermissionRespDTO()
                    .setAll(false).setDeptIds(Collections.emptySet()).setSelf(false));
            DeptDataPermissionRule dept=new DeptDataPermissionRule(permission);
            dept.addDeptColumn("project_material_requisition","applicant_dept_id");
            dept.addUserColumn("project_material_requisition","applicant_user_id");
            MyBatisUtils.addInterceptor(interceptor,new DataPermissionInterceptor(new DataPermissionRuleHandler(
                    new DataPermissionRuleFactoryImpl(Arrays.asList(new ProjectResourceDataPermissionRule(permission),dept)))),0);
            return tenant;
        }
        @Bean SqlTrace sqlTrace() { return new SqlTrace(); }
    }
    @Intercepts({@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}),
            @Signature(type=StatementHandler.class,method="query",args={Statement.class,org.apache.ibatis.session.ResultHandler.class})})
    static class SqlTrace implements Interceptor {
        final List<String> sql = new CopyOnWriteArrayList<>();
        volatile String pauseThread;
        volatile CountDownLatch reached, release;
        final AtomicInteger deadlocks=new AtomicInteger();
        final List<Long> sharedWarehouseIds=new CopyOnWriteArrayList<>();
        final Set<String> firstShared=ConcurrentHashMap.newKeySet();
        volatile CountDownLatch multiReached,multiRelease;
        void reset() { pauseThread=null; if(release!=null) release.countDown(); if(multiRelease!=null)multiRelease.countDown(); reached=null; release=null; multiReached=null;multiRelease=null; firstShared.clear();sharedWarehouseIds.clear();deadlocks.set(0);sql.clear(); }
        void pauseBefore(String thread) { pauseThread=thread; reached=new CountDownLatch(1); release=new CountDownLatch(1); }
        @Override public Object intercept(Invocation invocation) throws Throwable {
            String query=((StatementHandler)invocation.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT);
            if("query".equals(invocation.getMethod().getName())) {
                Object result;
                try { result=invocation.proceed(); }
                catch(Throwable ex) {
                    for(Throwable cause=ex;cause!=null;cause=cause.getCause()) if(cause instanceof SQLException && ((SQLException)cause).getErrorCode()==1213) {
                        deadlocks.incrementAndGet(); System.out.println("PH2-035真实MySQL死锁1213："+Thread.currentThread().getName());break;
                    }
                    throw ex;
                }
                String name=Thread.currentThread().getName();
                if(query.contains("project_warehouse") && query.contains("for share") && result instanceof List) {
                    for(Object row:(List<?>)result) if(row instanceof cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO)
                        sharedWarehouseIds.add(((cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO)row).getId());
                }
                if(multiReached!=null && name.startsWith("multi-business-") && query.contains("project_warehouse") && query.contains("for share") && firstShared.add(name)) {
                    multiReached.countDown();assertTrue(multiRelease.await(10,TimeUnit.SECONDS));
                }
                return result;
            }
            sql.add(Thread.currentThread().getName()+"|"+query.replaceAll("\\s+"," "));
            if (Thread.currentThread().getName().equals(pauseThread) && query.contains("project_material") && query.contains("for update")) {
                pauseThread=null; reached.countDown(); assertTrue(release.await(8,TimeUnit.SECONDS));
            }
            if(query.contains("project_stock_balance") && query.startsWith("select count")) {
                assertEquals(Connection.TRANSACTION_READ_COMMITTED,((Connection)invocation.getArgs()[0]).getTransactionIsolation());
                assertFalse(query.contains("for update"),"启停事实读取不得反向锁库存");
            }
            return invocation.proceed();
        }
    }
}
