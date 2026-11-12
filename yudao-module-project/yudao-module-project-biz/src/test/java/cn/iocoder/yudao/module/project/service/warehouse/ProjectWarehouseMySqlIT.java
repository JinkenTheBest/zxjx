package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehousePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** PH2-035 宿主专用 MySQL；每次写入前核对容器身份和数据库，禁止连接共享业务库。 */
@Import({ProjectWarehouseServiceImpl.class, ProjectWarehouseMySqlIT.TenantConfiguration.class,
        JacksonAutoConfiguration.class})
@MapperScan(basePackageClasses = ProjectWarehouseMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13335/ph2_035_warehouse?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "SELECT 1", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectWarehouseMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 993501L;
    private static final long OTHER_TENANT = 993502L;
    @Resource private ProjectWarehouseService service;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @Resource private ObjectMapper objectMapper;
    private JdbcTemplate jdbc;
    private DataSource dataSource;

    @BeforeEach void setup() throws Exception {
        dataSource = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource();
        jdbc = new JdbcTemplate(dataSource);
        requireDedicatedDatabase();
        migrate();
        cleanOwnRows();
        TenantContextHolder.setTenantId(TENANT);
    }

    @AfterEach void clear() throws Exception {
        try {
            if (jdbc != null) {
                requireDedicatedDatabase();
                cleanOwnRows();
            }
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test void createPersistsTenantAndDistinctStableCodesForSameName() {
        Long first = service.createWarehouse(request(null, "同名仓库"));
        Long second = service.createWarehouse(request(null, "同名仓库"));
        ProjectWarehouseDO firstWarehouse = service.getWarehouse(first);
        ProjectWarehouseDO secondWarehouse = service.getWarehouse(second);
        assertNotEquals(first, second);
        assertNotNull(firstWarehouse.getCode());
        assertFalse(firstWarehouse.getCode().trim().isEmpty());
        assertNotEquals(firstWarehouse.getCode(), secondWarehouse.getCode());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), firstWarehouse.getStatus());
        assertEquals(TENANT, firstWarehouse.getTenantId().longValue());
        assertEquals(TENANT, jdbc.queryForObject("SELECT tenant_id FROM project_warehouse WHERE id=?",
                Long.class, first).longValue());
        assertEquals(first, service.requireAvailableByCode(firstWarehouse.getCode(), "入库选仓").getId());
        assertEquals(second, service.requireAvailable(second, "领料选仓").getId());
    }

    @Test void renamePreservesCodeStatusAndCreationTime() {
        Long id = service.createWarehouse(request(null, "原仓库名称"));
        ProjectWarehouseDO before = service.getWarehouse(id);
        service.updateWarehouse(request(id, "更新后的仓库"));
        ProjectWarehouseDO after = service.getWarehouse(id);
        assertEquals("更新后的仓库", after.getName());
        assertEquals(before.getCode(), after.getCode());
        assertEquals(before.getStatus(), after.getStatus());
        assertEquals(before.getCreateTime(), after.getCreateTime());
        assertEquals(id, service.getWarehouseByCode(before.getCode()).getId());
    }

    @Test void otherTenantCannotReadUpdateOrSelectWarehouse() {
        Long first = service.createWarehouse(request(null, "租户甲仓库"));
        String code = service.getWarehouse(first).getCode();
        TenantContextHolder.setTenantId(OTHER_TENANT);
        Long second = service.createWarehouse(request(null, "租户乙仓库"));
        assertNodeFailure("仓库查询", () -> service.getWarehouse(first));
        assertNodeFailure("仓库查询", () -> service.getWarehouseByCode(code));
        assertNodeFailure("仓库编辑", () -> service.updateWarehouse(request(first, "越权改名")));
        assertNodeFailure("入库选仓", () -> service.requireAvailableByCode(code, "入库选仓"));
        assertNodeFailure("领料选仓", () -> service.requireAvailable(first, "领料选仓"));
        assertEquals(1L, service.getWarehousePage(new ProjectWarehousePageReqVO()).getTotal());
        List<ProjectWarehouseDO> options = service.getWarehouseSimpleList();
        assertEquals(1, options.size());
        assertEquals(second, options.get(0).getId());
        TenantContextHolder.setTenantId(TENANT);
        assertEquals("租户甲仓库", service.getWarehouse(first).getName());
        assertEquals(code, service.getWarehouse(first).getCode());
    }

    @Test void disabledWarehouseRemainsReadableButIsExcludedFromSelection() {
        Long active = service.createWarehouse(request(null, "可用仓库"));
        Long disabled = service.createWarehouse(request(null, "历史停用仓库"));
        String disabledCode = service.getWarehouse(disabled).getCode();
        // 仅测试历史状态读取；本轮不新增或模拟停用业务办理接口。
        assertEquals(1, jdbc.update("UPDATE project_warehouse SET status=? WHERE id=? AND tenant_id=?",
                CommonStatusEnum.DISABLE.getStatus(), disabled, TENANT));
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), service.getWarehouse(disabled).getStatus());
        assertEquals(disabled, service.getWarehouseByCode(disabledCode).getId());
        assertNodeFailure("入库选仓", () -> service.requireAvailableByCode(disabledCode, "入库选仓"));
        assertNodeFailure("领料选仓", () -> service.requireAvailable(disabled, "领料选仓"));
        List<ProjectWarehouseDO> options = service.getWarehouseSimpleList();
        assertEquals(1, options.size());
        assertEquals(active, options.get(0).getId());
        ProjectWarehousePageReqVO query = new ProjectWarehousePageReqVO();
        query.setStatus(CommonStatusEnum.DISABLE.getStatus());
        assertEquals(1L, service.getWarehousePage(query).getTotal());
        assertEquals(disabled, service.getWarehousePage(query).getList().get(0).getId());
    }

    @Test void jsonRequestCannotReplaceCodeStatusOrTenantOfExistingWarehouse() throws Exception {
        Long id = service.createWarehouse(request(null, "原始仓库"));
        String code = service.getWarehouse(id).getCode();
        assertEquals(1, jdbc.update("UPDATE project_warehouse SET status=? WHERE id=? AND tenant_id=?",
                CommonStatusEnum.DISABLE.getStatus(), id, TENANT));
        ProjectWarehouseSaveReqVO hostileRequest = objectMapper.readValue("{\"id\":" + id
                + ",\"name\":\"改名仓库\",\"code\":\"forged-code\",\"status\":0,\"tenantId\":"
                + OTHER_TENANT + "}", ProjectWarehouseSaveReqVO.class);
        service.updateWarehouse(hostileRequest);
        ProjectWarehouseDO after = service.getWarehouse(id);
        assertEquals("改名仓库", after.getName());
        assertEquals(code, after.getCode());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), after.getStatus());
        assertEquals(TENANT, after.getTenantId().longValue());
    }

    @Test void migrationCanRunTwiceWithoutChangingExistingWarehouse() throws Exception {
        Long id = service.createWarehouse(request(null, "迁移保留仓库"));
        String code = service.getWarehouse(id).getCode();
        migrate();
        migrate();
        ProjectWarehouseDO after = service.getWarehouse(id);
        assertEquals("迁移保留仓库", after.getName());
        assertEquals(code, after.getCode());
        assertEquals(TENANT, after.getTenantId().longValue());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_warehouse WHERE tenant_id=?",
                Integer.class, TENANT));
    }

    @Test void databaseRejectsDuplicateStableWarehouseCodeWithinTenant() {
        Long id = service.createWarehouse(request(null, "唯一标识仓库"));
        String code = service.getWarehouse(id).getCode();
        assertThrows(DuplicateKeyException.class, () -> jdbc.update(
                "INSERT INTO project_warehouse(code,name,status,tenant_id) VALUES(?,?,?,?)",
                code, "重复标识仓库", CommonStatusEnum.ENABLE.getStatus(), TENANT));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_warehouse WHERE tenant_id=?",
                Integer.class, TENANT));
    }

    private void requireDedicatedDatabase() throws Exception {
        Process inspection = new ProcessBuilder("docker", "inspect", "ph2-035-warehouse-mysql", "--format",
                "{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}")
                .redirectErrorStream(true).start();
        if (!inspection.waitFor(10, TimeUnit.SECONDS)) {
            inspection.destroyForcibly();
            fail("任务专属容器身份检查超时，禁止数据库写入");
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
            assertTrue(connection.getMetaData().getURL().startsWith(
                    "jdbc:mysql://127.0.0.1:13335/ph2_035_warehouse?"));
        }
        assertEquals("ph2_035_warehouse", jdbc.queryForObject("SELECT DATABASE()", String.class));
    }

    private void migrate() throws Exception {
        requireDedicatedDatabase();
        Process migration = new ProcessBuilder("docker", "exec", "-i", "ph2-035-warehouse-mysql",
                "mysql", "--default-character-set=utf8mb4", "-uroot", "-D", "ph2_035_warehouse")
                .redirectErrorStream(true).start();
        try (java.io.OutputStream input = migration.getOutputStream()) {
            input.write(Files.readAllBytes(Paths.get("db/project_phase2_warehouse_migration_20261022.sql")));
        }
        if (!migration.waitFor(20, TimeUnit.SECONDS)) {
            migration.destroyForcibly();
            fail("仓库档案迁移超时");
        }
        try (Scanner output = new Scanner(migration.getInputStream(), "UTF-8").useDelimiter("\\A")) {
            assertEquals(0, migration.exitValue(), output.hasNext() ? output.next() : "迁移无输出");
        }
    }

    private void cleanOwnRows() {
        jdbc.update("DELETE FROM project_warehouse WHERE tenant_id IN (?, ?)", TENANT, OTHER_TENANT);
    }

    private ProjectWarehouseSaveReqVO request(Long id, String name) {
        ProjectWarehouseSaveReqVO req = new ProjectWarehouseSaveReqVO();
        req.setId(id);
        req.setName(name);
        return req;
    }

    private void assertNodeFailure(String node, org.junit.jupiter.api.function.Executable action) {
        ServiceException error = assertThrows(ServiceException.class, action);
        assertTrue(error.getMessage().contains(node), error.getMessage());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean static BeanFactoryPostProcessor tenantBeforeSession() {
            return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("warehouseTenantInterceptor");
        }
        @Bean TenantLineInnerInterceptor warehouseTenantInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0);
            return tenant;
        }
    }
}
