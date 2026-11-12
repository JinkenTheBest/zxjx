package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseSaveReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.plugin.*;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/** 仅PH2-035余额专库的fixture、安全门禁与真实SQL观测；不改变生产SQL或事务。 */
abstract class ProjectStockMySqlTestSupport extends BaseDbUnitTest {
    protected static final long TENANT = 993511L;
    protected static final long OTHER = 993512L;
    protected static final long MATERIAL = 99351101L;
    protected static final long SECOND_MATERIAL = 99351102L;
    protected static final long OTHER_MATERIAL = 99351201L;
    @Resource protected ProjectWarehouseService warehouses;
    @Resource protected ProjectStockBalanceService stock;
    @Resource protected ProjectStockBatchPostingService batch;
    @Resource protected ProjectUnifiedStockService unified;
    @Resource protected ProjectMaterialMapper materials;
    @Resource protected ProjectStockLedgerMapper ledgers;
    @Resource protected LockTrace lockTrace;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @Resource private ObjectMapper objectMapper;
    protected JdbcTemplate jdbc;
    protected String warehouseA;
    protected String warehouseB;
    private DataSource dataSource;

    @BeforeEach void setUpDatabase() throws Exception {
        dataSource = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource();
        jdbc = new JdbcTemplate(dataSource);
        requireDedicatedDatabase();
        cleanOwnData();
        login(TENANT);
        warehouseA = createWarehouse("MySQL仓库A");
        warehouseB = createWarehouse("MySQL仓库B");
        seedMaterial(MATERIAL, TENANT, "30");
        seedBalance(MATERIAL, TENANT, warehouseA, "10");
        seedBalance(MATERIAL, TENANT, warehouseB, "20");
        lockTrace.clear();
    }

    @AfterEach void tearDownDatabase() throws Exception {
        try {
            lockTrace.clear();
            if (jdbc != null) {
                requireDedicatedDatabase();
                cleanOwnData();
            }
        } finally {
            logout();
        }
    }

    protected void login(long tenant) {
        TenantContextHolder.setTenantId(tenant);
        LoginUser user = new LoginUser();
        user.setId(993507L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
    }

    protected void logout() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    protected String createWarehouse(String name) {
        ProjectWarehouseSaveReqVO request = new ProjectWarehouseSaveReqVO();
        request.setName(name);
        return warehouses.getWarehouse(warehouses.createWarehouse(request)).getCode();
    }

    protected void seedMaterial(long material, long tenant, String quantity) {
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(?,?,?,'件',?,?,?)",
                material, "M" + material, "MySQL材料" + material, quantity, quantity, tenant);
    }

    protected void seedBalance(long material, long tenant, String warehouse, String quantity) {
        jdbc.update("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,locked_qty,unit,version,tenant_id) VALUES(?,0,?,'初始名称',?,?,0,'件',1,?)",
                material, warehouse, quantity, quantity, tenant);
    }

    protected void assertBalance(long material, long tenant, String warehouse, String quantity) {
        Map<String, Object> row = jdbc.queryForMap("SELECT current_qty,available_qty FROM project_stock_balance WHERE material_id=? AND tenant_id=? AND warehouse_code=? AND project_id=0",
                material, tenant, warehouse);
        assertDecimal(quantity, (BigDecimal) row.get("current_qty"));
        assertDecimal(quantity, (BigDecimal) row.get("available_qty"));
    }

    protected void assertTotal(long material, long tenant, String quantity) {
        Map<String, Object> row = jdbc.queryForMap("SELECT current_stock,available_stock FROM project_material WHERE id=? AND tenant_id=?", material, tenant);
        assertDecimal(quantity, (BigDecimal) row.get("current_stock"));
        assertDecimal(quantity, (BigDecimal) row.get("available_stock"));
        assertDecimal(quantity, jdbc.queryForObject("SELECT SUM(current_qty) FROM project_stock_balance WHERE material_id=? AND tenant_id=?", BigDecimal.class, material, tenant));
        assertDecimal(quantity, jdbc.queryForObject("SELECT SUM(available_qty) FROM project_stock_balance WHERE material_id=? AND tenant_id=?", BigDecimal.class, material, tenant));
    }

    protected int ledgerCount(long tenant) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE tenant_id=?", Integer.class, tenant);
    }

    protected void assertInitialState() {
        assertBalance(MATERIAL, TENANT, warehouseA, "10");
        assertBalance(MATERIAL, TENANT, warehouseB, "20");
        assertTotal(MATERIAL, TENANT, "30");
        assertEquals(0, ledgerCount(TENANT));
    }

    protected void assertDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), expected + " != " + actual);
    }

    private void cleanOwnData() {
        jdbc.execute("DROP TRIGGER IF EXISTS ph2035_test_ledger_failure");
        for (String table : Arrays.asList("project_stock_ledger", "project_stock_balance", "project_material", "project_warehouse")) {
            jdbc.update("DELETE FROM " + table + " WHERE tenant_id IN (?,?)", TENANT, OTHER);
        }
    }

    private void requireDedicatedDatabase() throws Exception {
        Process inspection = new ProcessBuilder("docker", "inspect", "ph2-035-warehouse-mysql", "--format",
                "{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}")
                .redirectErrorStream(true).start();
        if (!inspection.waitFor(10, TimeUnit.SECONDS)) {
            inspection.destroyForcibly();
            fail("PH2-035专属容器核验超时，禁止写入");
        }
        String identity;
        try (Scanner scanner = new Scanner(inspection.getInputStream(), "UTF-8").useDelimiter("\\A")) {
            identity = scanner.hasNext() ? scanner.next().trim() : "";
        }
        assertEquals(0, inspection.exitValue(), identity);
        String[] parts = identity.split("\\|", -1);
        assertEquals(4, parts.length, identity);
        assertEquals("/ph2-035-warehouse-mysql", parts[0]);
        assertEquals("PH2-035", objectMapper.readTree(parts[1]).path("codex.task").asText());
        JsonNode ports = objectMapper.readTree(parts[2]).path("3306/tcp");
        assertEquals(1, ports.size());
        assertEquals("127.0.0.1", ports.get(0).path("HostIp").asText());
        assertEquals("13335", ports.get(0).path("HostPort").asText());
        assertEquals("true", parts[3]);
        try (Connection connection = dataSource.getConnection()) {
            assertTrue(connection.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13335/ph2_035_balance?"));
        }
        assertEquals("ph2_035_balance", jdbc.queryForObject("SELECT DATABASE()", String.class));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor tenantBeforeSession() {
            return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("stockTenantInterceptor");
        }
        @Bean TenantLineInnerInterceptor stockTenantInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0);
            return tenant;
        }
        @Bean LockTrace lockTrace() { return new LockTrace(); }
    }

    @Intercepts(@Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}))
    static class LockTrace implements Interceptor {
        private final Map<String, List<String>> requests = new ConcurrentHashMap<>();
        private volatile CyclicBarrier firstMaterialBarrier;

        void startConcurrentCapture() { requests.clear(); firstMaterialBarrier = new CyclicBarrier(2); }
        void clear() { firstMaterialBarrier = null; requests.clear(); }
        Map<String, List<String>> snapshot() { return new TreeMap<>(requests); }

        @Override public Object intercept(Invocation invocation) throws Throwable {
            String thread = Thread.currentThread().getName();
            StatementHandler statement = (StatementHandler) invocation.getTarget();
            BoundSql bound = statement.getBoundSql();
            String sql = bound.getSql().toLowerCase(Locale.ROOT);
            if (thread.startsWith("ph2035-lock-") && sql.contains("for update")) {
                List<Object> values = new ArrayList<>();
                for (ParameterMapping mapping : bound.getParameterMappings()) {
                    String property = mapping.getProperty();
                    values.add(bound.hasAdditionalParameter(property) ? bound.getAdditionalParameter(property)
                            : SystemMetaObject.forObject(bound.getParameterObject()).getValue(property));
                }
                String table = sql.contains("project_material") ? "material" : "balance";
                List<String> trace = requests.computeIfAbsent(thread, ignored -> new ArrayList<>());
                trace.add(table + values);
                if (trace.size() == 1 && "material".equals(table) && firstMaterialBarrier != null) {
                    firstMaterialBarrier.await(10, TimeUnit.SECONDS);
                }
            }
            return invocation.proceed();
        }
    }
}
