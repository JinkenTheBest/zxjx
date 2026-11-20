package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.plan.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.material.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundSourceService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundCompanySourceService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.*;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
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
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.apache.ibatis.session.ResultHandler;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** PH2-029：真实MySQL/来源/项目/入库/库存/批次Mapper、租户与Spring事务；权限来源、操作日志、预警事件为替身。 */
abstract class ProjectPurchaseInboundCompanyMySqlSupport {
    static final String DATABASE = "ph2_029_purchase_inbound";
    static final String CONTAINER = "ph2-029-purchase-inbound-mysql-20261027";
    static final String MIGRATION = "db/project_purchase_inbound_company_migration_20261027.sql";
    static final String ROLLBACK = "db/project_purchase_inbound_company_rollback_20261027.sql";
    static final List<String> TABLES = Arrays.asList("project_purchase_inbound_item", "project_purchase_inbound",
            "project_stock_ledger", "project_stock_balance", "project_plan_purchase_item", "project_plan_approval",
            "project_cost_ledger", "project_company_cost", "project_material", "project_warehouse", "project_base",
            "project_stock_batch", "project_stock_batch_consumption", "project_stock_batch_price_revision");
    JdbcTemplate jdbc;
    DataSourceTransactionManager tx;
    ProjectPurchaseInboundService service;
    ProjectPurchaseInboundMapper inbounds;
    ProjectPlanPurchaseItemMapper sources;
    ProjectStockInboundBatchService inboundBatches;
    ProjectStockFifoService fifo;
    ProjectStockBatchTraceService batchTrace;
    final Trace trace = new Trace();
    boolean verified;

    @BeforeEach void setup() throws Exception {
        assertEquals("desktop-linux", dockerOutput("context", "show"));
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine", dockerOutput("--context", "desktop-linux", "context", "inspect", "desktop-linux", "--format", "{{.Endpoints.docker.Host}}"));
        String identity = dockerOutput("--context", "desktop-linux", "inspect", CONTAINER, "--format",
                "{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}");
        String[] parts = identity.split("\\|", -1); assertEquals(5, parts.length);
        ObjectMapper json = new ObjectMapper();
        assertEquals("/" + CONTAINER, parts[0]);
        assertEquals("PH2-029", json.readTree(parts[1]).path("codex.task").asText());
        assertEquals("purchase-inbound-test", json.readTree(parts[1]).path("purpose").asText());
        JsonNode ports = json.readTree(parts[2]).path("3306/tcp"); assertEquals(1, ports.size());
        assertEquals("127.0.0.1", ports.get(0).path("HostIp").asText());
        assertEquals("13342", ports.get(0).path("HostPort").asText()); assertEquals("true", parts[3]);
        for (JsonNode mount : json.readTree(parts[4])) assertNotEquals("bind", mount.path("Type").asText());
        DriverManagerDataSource admin = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13342/?useSSL=false&allowPublicKeyRetrieval=true", "root", "");
        new JdbcTemplate(admin).execute("CREATE DATABASE IF NOT EXISTS " + DATABASE + " CHARACTER SET utf8mb4");
        DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13342/" + DATABASE
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "");
        jdbc = new JdbcTemplate(ds);
        try (Connection c = ds.getConnection()) { assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13342/" + DATABASE + "?")); }
        assertEquals(DATABASE, jdbc.queryForObject("SELECT DATABASE()", String.class)); verified = true;
        jdbc.execute("DROP TRIGGER IF EXISTS ph2029_fail_second_ledger");
        jdbc.execute("DROP TRIGGER IF EXISTS ph2029_fail_second_batch");
        for (String table : TABLES) jdbc.execute("DROP TABLE IF EXISTS " + table);
        String schema = read("db/schema.sql").replace("`", "");
        for (String table : TABLES) {
            if (table.equals("project_warehouse") || table.equals("project_company_cost")) continue;
            jdbc.execute(tableDdl(schema, table));
        }
        jdbc.execute(tableDdl(read("db/project_phase2_company_cost_migration_20260924.sql"), "project_company_cost"));
        jdbc.execute("CREATE TABLE project_warehouse(id BIGINT PRIMARY KEY,code VARCHAR(64),name VARCHAR(200),initial_price_required BIT(1) NOT NULL DEFAULT b'1',status INT,creator VARCHAR(64),updater VARCHAR(64),create_time DATETIME,update_time DATETIME,deleted BIT DEFAULT 0,tenant_id BIGINT DEFAULT 1)");
        // 在测试基线补齐采购来源字段，存量明细的手填标记仍为空。
        jdbc.execute("ALTER TABLE project_plan_approval ADD manual_material_purchase BIT(1) NULL DEFAULT NULL");
        jdbc.execute("ALTER TABLE project_plan_purchase_item ADD owner_type VARCHAR(16) NULL, MODIFY unit_price DECIMAL(18,2) NULL, "
                + "ADD manual_material BIT(1) NULL DEFAULT NULL, ADD spec_model VARCHAR(200) NULL DEFAULT NULL, MODIFY material_id BIGINT NULL DEFAULT NULL");
        jdbc.execute("ALTER TABLE project_purchase_inbound_item ADD spec_model VARCHAR(200) NULL DEFAULT NULL, MODIFY material_id BIGINT NULL DEFAULT NULL");
        jdbc.execute("ALTER TABLE project_base ADD customer_id BIGINT NULL");
        login(1L);
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,tenant_id) VALUES(200,'P200','项目甲',7,7,1),(300,'P300','其他租户',7,7,2)");
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(11,'A','甲仓',0,1),(12,'B','乙仓',0,1),(13,'C','其他租户',0,2)");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(20,'M20','物料甲','件',0,0,1),(21,'M21','物料乙','件',0,0,1)");
        jdbc.update("INSERT INTO project_plan_approval(id,plan_no,plan_type,status,applicant_user_id,tenant_id) VALUES(100,'CG-100','purchase','approved',7,1),(900,'OTHER','purchase','approved',7,2)");
        jdbc.update("INSERT INTO project_plan_purchase_item(id,plan_approval_id,material_id,owner_type,project_id,material_name,unit,qty,unit_price,tenant_id) VALUES(101,100,20,'PROJECT',200,'物料甲','件',2,1.23,1),(102,100,20,'COMPANY',NULL,'物料甲','件',3,2.35,1),(103,100,21,'COMPANY',NULL,'物料乙','件',4,3.45,1),(901,900,20,'COMPANY',NULL,'物料甲','件',9,1.11,2)");
        jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(200,'existing',1,'材料',12.34,'2026-10-01',1)");
        jdbc.update("INSERT INTO project_company_cost(occur_date,cost_type,amount,source_type,operator_user_id,tenant_id) VALUES('2026-10-01','已有费用',56.78,'MANUAL',7,1)");
        MybatisConfiguration config = new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global = new GlobalConfig(); global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config, global);
        for (Class<?> mapper : Arrays.asList(ProjectWarehouseMapper.class, ProjectMaterialMapper.class,
                ProjectStockBalanceMapper.class, ProjectStockLedgerMapper.class, ProjectPlanApprovalMapper.class,
                ProjectPlanPurchaseItemMapper.class, ProjectBaseMapper.class, ProjectPurchaseInboundMapper.class,
                ProjectPurchaseInboundItemMapper.class, ProjectPurchaseInboundCompanySourceMapper.class,
                ProjectStockInboundBatchMapper.class, ProjectStockBatchMapper.class, ProjectStockFifoMapper.class,
                ProjectStockBatchConsumptionMapper.class, ProjectStockBatchPriceRevisionMapper.class,
                ProjectStockBatchFactsMapper.class)) config.addMapper(mapper);
        MybatisPlusInterceptor plugin = new MybatisPlusInterceptor();
        plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        PermissionCommonApi permissions = mock(PermissionCommonApi.class);
        when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(true).setSelf(false).setDeptIds(Collections.emptySet()));
        ProjectDataPermissionConfiguration permissionConfig = new ProjectDataPermissionConfiguration();
        DeptDataPermissionRule departments = new DeptDataPermissionRule(permissions);
        permissionConfig.projectDeptDataPermissionRuleCustomizer().customize(departments);
        new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugin, new DataPermissionRuleFactoryImpl(
                Arrays.asList(permissionConfig.projectResourceDataPermissionRule(permissions), departments)));
        plugin.addInnerInterceptor(new PaginationInnerInterceptor());
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds); factory.setConfiguration(config); factory.setPlugins(plugin, trace); factory.setGlobalConfig(global);
        SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject()); tx = new DataSourceTransactionManager(ds);
        ProjectWarehouseServiceImpl warehouse = new ProjectWarehouseServiceImpl(); set(warehouse, "warehouseMapper", session.getMapper(ProjectWarehouseMapper.class));
        ProjectUnifiedStockService unified = new ProjectUnifiedStockService(); set(unified, "warehouseService", warehouse);
        set(unified, "materialMapper", session.getMapper(ProjectMaterialMapper.class)); set(unified, "balanceMapper", session.getMapper(ProjectStockBalanceMapper.class));
        ProjectStockBalanceServiceImpl stock = new ProjectStockBalanceServiceImpl(); set(stock, "warehouseService", warehouse); set(stock, "unifiedStockService", proxy(unified));
        set(stock, "projectStockBalanceMapper", session.getMapper(ProjectStockBalanceMapper.class)); set(stock, "projectStockLedgerMapper", session.getMapper(ProjectStockLedgerMapper.class));
        set(stock, "applicationEventPublisher", mock(org.springframework.context.ApplicationEventPublisher.class));
        ProjectStockInboundBatchService batchTarget = new ProjectStockInboundBatchService();
        set(batchTarget, "sourceMapper", session.getMapper(ProjectStockInboundBatchMapper.class));
        set(batchTarget, "batchMapper", session.getMapper(ProjectStockBatchMapper.class));
        set(batchTarget, "fifoMapper", session.getMapper(ProjectStockFifoMapper.class));
        set(batchTarget, "warehouseService", warehouse); set(batchTarget, "unifiedStockService", proxy(unified));
        inboundBatches = proxy(batchTarget);
        ProjectStockFifoService fifoTarget = new ProjectStockFifoService();
        set(fifoTarget, "warehouseService", warehouse); set(fifoTarget, "unifiedStockService", proxy(unified));
        set(fifoTarget, "stockBalanceService", proxy(stock)); set(fifoTarget, "fifoMapper", session.getMapper(ProjectStockFifoMapper.class));
        set(fifoTarget, "consumptionMapper", session.getMapper(ProjectStockBatchConsumptionMapper.class)); fifo = proxy(fifoTarget);
        ProjectStockBatchTraceService traceTarget = new ProjectStockBatchTraceService();
        set(traceTarget, "batchMapper", session.getMapper(ProjectStockBatchMapper.class));
        set(traceTarget, "consumptionMapper", session.getMapper(ProjectStockBatchConsumptionMapper.class));
        set(traceTarget, "priceRevisionMapper", session.getMapper(ProjectStockBatchPriceRevisionMapper.class));
        set(traceTarget, "factsMapper", session.getMapper(ProjectStockBatchFactsMapper.class));
        set(traceTarget, "warehouseMapper", session.getMapper(ProjectWarehouseMapper.class)); batchTrace = proxy(traceTarget);
        inbounds = session.getMapper(ProjectPurchaseInboundMapper.class); sources = session.getMapper(ProjectPlanPurchaseItemMapper.class);
        ProjectPurchaseInboundService target = new ProjectPurchaseInboundService();
        set(target, "inboundMapper", inbounds); set(target, "itemMapper", session.getMapper(ProjectPurchaseInboundItemMapper.class));
        set(target, "planMapper", session.getMapper(ProjectPlanApprovalMapper.class));
        set(target, "materialMapper", session.getMapper(ProjectMaterialMapper.class)); set(target, "projectMapper", session.getMapper(ProjectBaseMapper.class));
        set(target, "warehouseService", warehouse); set(target, "stockService", proxy(stock));
        set(target, "inboundBatchService", inboundBatches);
        set(target, "operationLogService", mock(ProjectOperationLogService.class));
        set(target, "planItemMapper", sources);
        ProjectPurchaseInboundSourceService sourceService = new ProjectPurchaseInboundSourceService();
        set(sourceService, "planItemMapper", sources); set(sourceService, "inboundMapper", inbounds);
        set(sourceService, "itemMapper", session.getMapper(ProjectPurchaseInboundItemMapper.class));
        set(sourceService, "projectMapper", session.getMapper(ProjectBaseMapper.class)); set(target, "sourceService", sourceService);
        ProjectPurchaseInboundCompanySourceService companyTarget = new ProjectPurchaseInboundCompanySourceService();
        set(companyTarget, "mapper", session.getMapper(ProjectPurchaseInboundCompanySourceMapper.class));
        ProjectPurchaseInboundCompanySourceService company = proxy(companyTarget);
        ((org.springframework.aop.framework.Advised) company).addAdvisor(new cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionAnnotationAdvisor());
        set(target, "companySourceService", company);
        service = proxy(target); configureAccess(session, target, permissions); trace.sql.clear();
    }

    void configureAccess(SqlSessionTemplate session, ProjectPurchaseInboundService target, PermissionCommonApi permissions) throws Exception { }

    @AfterEach void cleanup() {
        trace.release(); if (verified) jdbc.execute("DROP TRIGGER IF EXISTS ph2029_fail_second_ledger");
        if (verified) jdbc.execute("DROP TRIGGER IF EXISTS ph2029_fail_second_batch");
        TenantContextHolder.clear(); SecurityContextHolder.clearContext();
    }
    void login(long tenant) {
        TenantContextHolder.setTenantId(tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser()
                .setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant), null, Collections.emptyList()));
    }
    ProjectPurchaseInboundSaveReqVO request(String owner, Long project, long warehouse, long... sourceIds) {
        ProjectPurchaseInboundSaveReqVO req = new ProjectPurchaseInboundSaveReqVO(); setOwner(req, owner);
        req.setProjectId(project); req.setWarehouseId(String.valueOf(warehouse)); req.setPlanApprovalId(100L);
        req.setInboundNo("RK-" + UUID.randomUUID()); req.setInboundDate(LocalDate.of(2026, 10, 27));
        List<ProjectPurchaseInboundSaveReqVO.Item> items = new ArrayList<>();
        for (long id : sourceIds) {
            ProjectPurchaseInboundSaveReqVO.Item item = new ProjectPurchaseInboundSaveReqVO.Item();
            item.setPlanItemId(id); item.setWarehouseId(warehouse);
            item.setQty(jdbc.queryForObject("SELECT qty FROM project_plan_purchase_item WHERE id=?", BigDecimal.class, id)); items.add(item);
        }
        req.setItems(items); return req;
    }
    void setOwner(ProjectPurchaseInboundSaveReqVO req, String owner) { req.setOwnerType(owner); }
    String owner(cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundRespVO bean) { return bean.getOwnerType(); }
    int count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class); }
    Map<String, List<Map<String, Object>>> snapshot(String... tables) {
        Map<String, List<Map<String, Object>>> result = new LinkedHashMap<>();
        for (String table : tables) result.put(table, jdbc.queryForList("SELECT * FROM " + table + " ORDER BY id")); return result;
    }
    void assertDecimal(String expected, BigDecimal actual) { assertNotNull(actual); assertEquals(0, new BigDecimal(expected).compareTo(actual)); }
    static String read(String path) throws Exception { return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8); }
    static String tableDdl(String schema, String table) {
        Matcher matcher = Pattern.compile("CREATE TABLE IF NOT EXISTS " + table + "\\s*\\([\\s\\S]+?\\) ENGINE[^;]*;").matcher(schema);
        assertTrue(matcher.find(), "真实表结构缺失：" + table); return matcher.group();
    }
    void script(String path) throws Exception {
        assertTrue(verified); assertEquals(DATABASE, jdbc.queryForObject("SELECT DATABASE()", String.class));
        String delimiter = ";"; StringBuilder sql = new StringBuilder();
        for (String line : read(path).split("\\r?\\n")) {
            String trimmed = line.trim(); if (trimmed.startsWith("--") || trimmed.isEmpty()) continue;
            if (trimmed.startsWith("DELIMITER ")) { delimiter = trimmed.substring(10).trim(); continue; }
            sql.append(line).append('\n');
            if (trimmed.endsWith(delimiter)) {
                String statement = sql.toString().trim(); jdbc.execute(statement.substring(0, statement.length() - delimiter.length())); sql.setLength(0);
            }
        }
        assertEquals("", sql.toString().trim(), "迁移语句未完整执行");
    }
    static void set(Object obj, String field, Object value) { ReflectionTestUtils.setField(obj, field, value); }
    @SuppressWarnings("unchecked") <T> T proxy(T target) {
        ProxyFactory factory = new ProxyFactory(target); factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(tx, new AnnotationTransactionAttributeSource())); return (T) factory.getProxy();
    }
    static String dockerOutput(String... args) throws Exception {
        List<String> command = new ArrayList<>(); command.add("docker"); command.addAll(Arrays.asList(args));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        if (!process.waitFor(10, TimeUnit.SECONDS)) { process.destroyForcibly(); fail("PH2-029 Docker核验超时，拒绝清表"); }
        String output; try (Scanner scanner = new Scanner(process.getInputStream(), "UTF-8").useDelimiter("\\A")) { output = scanner.hasNext() ? scanner.next().trim() : ""; }
        assertEquals(0, process.exitValue(), output); return output;
    }
    @Intercepts({@Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}),
            @Signature(type = StatementHandler.class, method = "query", args = {Statement.class, ResultHandler.class}),
            @Signature(type = StatementHandler.class, method = "update", args = {Statement.class})})
    static class Trace implements Interceptor {
        final List<String> sql = new CopyOnWriteArrayList<>();
        final List<String> sqlFailures = new CopyOnWriteArrayList<>();
        volatile CountDownLatch firstPosting, continuePosting, secondPlanLock;
        volatile CountDownLatch confirmUpdates, continueConfirms;
        void pauseConfirmUpdates() { confirmUpdates = new CountDownLatch(2); continueConfirms = new CountDownLatch(1); }
        void pauseFirstPosting() { firstPosting = new CountDownLatch(1); continuePosting = new CountDownLatch(1); secondPlanLock = new CountDownLatch(1); }
        void release() { if (continuePosting != null) continuePosting.countDown(); if (continueConfirms != null) continueConfirms.countDown(); }
        @Override public Object intercept(Invocation invocation) throws Throwable {
            String statement = ((StatementHandler) invocation.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "); sql.add(statement);
            boolean preparing = "prepare".equals(invocation.getMethod().getName());
            String thread = Thread.currentThread().getName();
            if (preparing && thread.equals("ph2-029-winner") && statement.startsWith("insert into project_stock_ledger") && firstPosting.getCount() > 0) {
                firstPosting.countDown(); assertTrue(continuePosting.await(10, TimeUnit.SECONDS));
            }
            if (preparing && thread.equals("ph2-029-contender") && statement.contains("from project_plan_approval") && statement.contains("for update")) secondPlanLock.countDown();
            if (preparing && (thread.equals("ph2-029-batch-first") || thread.equals("ph2-029-batch-second"))
                    && confirmUpdates != null && statement.startsWith("update project_purchase_inbound set")) {
                assertEquals(Connection.TRANSACTION_REPEATABLE_READ, ((Connection) invocation.getArgs()[0]).getTransactionIsolation());
                confirmUpdates.countDown(); assertTrue(continueConfirms.await(15, TimeUnit.SECONDS), "真实确认UPDATE栅栏超时");
            }
            try { return invocation.proceed(); }
            catch (Throwable failure) {
                for (Throwable cause = failure; cause != null; cause = cause.getCause()) if (cause instanceof SQLException) {
                    SQLException error = (SQLException) cause;
                    String detail = thread + " SQLSTATE=" + error.getSQLState() + " code=" + error.getErrorCode() + " sql=" + statement;
                    sqlFailures.add(detail); System.out.println("PH2-029真实SQL异常：" + detail); break;
                }
                throw failure;
            }
        }
    }
}
