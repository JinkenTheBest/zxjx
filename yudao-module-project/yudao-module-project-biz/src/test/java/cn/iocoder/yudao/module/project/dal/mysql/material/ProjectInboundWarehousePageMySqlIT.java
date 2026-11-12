package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundRespVO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import cn.iocoder.yudao.module.project.service.material.ProjectInboundQueryService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import javax.validation.Validation;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 只使用带PH2-035标签容器的独立精确库；真实UNION SQL、service计数、权限和租户插件。 */
class ProjectInboundWarehousePageMySqlIT {
    private static final String DATABASE = "ph2_030_contract_union_page_20261022";
    private static final String URL = "jdbc:mysql://127.0.0.1:13335/" + DATABASE
            + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=UTF-8";
    private static final String A = "9007199254740993";
    private static final String B = "9007199254740994";
    private JdbcTemplate jdbc;
    private SqlSessionTemplate session;
    private ProjectInboundQueryService service;
    private PermissionCommonApi permissionApi;

    @BeforeEach void setUp() throws Exception {
        assertEquals(DATABASE, System.getProperty("ph2.030.union.database"), "仅允许专用宿主runner执行");
        Process process = new ProcessBuilder("docker", "inspect", "ph2-035-warehouse-mysql").start();
        JsonNode container = new ObjectMapper().readTree(process.getInputStream()).get(0);
        assertEquals(0, process.waitFor());
        assertEquals("/ph2-035-warehouse-mysql", container.path("Name").asText());
        assertEquals("PH2-035", container.path("Config").path("Labels").path("codex.task").asText());
        assertEquals("warehouse-foundation-test", container.path("Config").path("Labels").path("codex.purpose").asText());
        assertTrue(container.path("State").path("Running").asBoolean());
        JsonNode ports = container.path("HostConfig").path("PortBindings").path("3306/tcp");
        assertEquals(1, ports.size());
        assertEquals("127.0.0.1", ports.get(0).path("HostIp").asText());
        assertEquals("13335", ports.get(0).path("HostPort").asText());
        DriverManagerDataSource ds = new DriverManagerDataSource(URL, "root", "");
        jdbc = new JdbcTemplate(ds);
        assertEquals(DATABASE, jdbc.queryForObject("SELECT DATABASE()", String.class));
        resetFixture();
        login(1L);
        MybatisConfiguration config = new MybatisConfiguration();
        for (Class<?> mapper : Arrays.asList(ProjectInboundQueryMapper.class, ProjectProductInboundMapper.class,
                ProjectPurchaseInboundMapper.class, ProjectPurchaseInboundItemMapper.class,
                ProjectProductInboundItemMapper.class, ProjectBaseMapper.class)) config.addMapper(mapper);
        permissionApi = mock(PermissionCommonApi.class);
        when(permissionApi.getDeptDataPermission(77L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(10L)).setSelf(false));
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new DataPermissionInterceptor(new DataPermissionRuleHandler(
                new DataPermissionRuleFactoryImpl(Collections.singletonList(new ProjectResourceDataPermissionRule(permissionApi))))));
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        plugins.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds); factory.setConfiguration(config); factory.setPlugins(plugins);
        GlobalConfig global = new GlobalConfig(); global.setDbConfig(new GlobalConfig.DbConfig()); factory.setGlobalConfig(global);
        session = new SqlSessionTemplate(factory.getObject());
        ProjectResponseNameAssembler assembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(assembler, "projectBaseMapper", session.getMapper(ProjectBaseMapper.class));
        service = new ProjectInboundQueryService();
        ReflectionTestUtils.setField(service, "mapper", session.getMapper(ProjectInboundQueryMapper.class));
        ReflectionTestUtils.setField(service, "nameAssembler", assembler);
    }

    @AfterEach void clearContext() {
        TenantContextHolder.clear(); SecurityContextHolder.clearContext();
    }

    @Test void bothBranchesFilterActualItemsWithoutDuplicatingDocuments() {
        assertPage(service.page(request(A)), 6, "acceptance:19", "purchase:19", "acceptance:13", "purchase:13", "acceptance:11", "purchase:11");
        assertPage(service.page(request(B)), 6, "acceptance:17", "purchase:17", "acceptance:13", "purchase:13", "acceptance:12", "purchase:12");
        assertPage(service.page(request("9007199254740995")), 0);
    }

    @Test void serviceCountsCompleteUnionAndKeepsPageOrdering() {
        ProjectInboundPageReqVO req = request(A); req.setPageSize(3);
        assertPage(service.page(req), 6, "acceptance:19", "purchase:19", "acceptance:13");
        req.setPageNo(2); assertPage(service.page(req), 6, "purchase:13", "acceptance:11", "purchase:11");
        req.setPageNo(3); assertPage(service.page(req), 6);
    }

    @Test void absentWarehouseKeepsOriginalScopeAndNeverFabricatesHeaderWarehouse() {
        PageResult<ProjectInboundRespVO> page = service.page(request(null));
        assertPage(page, 12, "acceptance:19", "purchase:19", "acceptance:17", "purchase:17", "acceptance:16", "purchase:16",
                "acceptance:13", "purchase:13", "acceptance:12", "purchase:12", "acceptance:11", "purchase:11");
        for (ProjectInboundRespVO row : page.getList()) {
            assertNull(row.getWarehouseCode()); assertNull(row.getWarehouseName());
            assertEquals("项目" + row.getProjectId(), row.getProjectName());
        }
    }

    @ParameterizedTest @ValueSource(strings = {"acceptance", "purchase"})
    void everyExistingFilterStillCombinesWithWarehouse(String type) {
        ProjectInboundPageReqVO req = request(A); req.setInboundType(type); req.setProjectId(101L);
        req.setStatus("confirmed"); req.setInboundNo("13");
        assertPage(service.page(req), 1, type + ":13");
        req.setProjectId(103L); assertPage(service.page(req), 0); req.setProjectId(101L);
        req.setStatus("draft"); assertPage(service.page(req), 0); req.setStatus("confirmed");
        req.setInboundNo("不存在"); assertPage(service.page(req), 0); req.setInboundNo("13");
        req.setDeliveryUnit("甲");
        if ("acceptance".equals(type)) assertPage(service.page(req), 1, "acceptance:13");
        else assertPage(service.page(req), 0);
        req.setDeliveryUnit("不存在"); assertPage(service.page(req), 0);
    }

    @Test void tenantAndProjectScopesApplyToBothUnionBranchesAndTotal() {
        login(2L); assertPage(service.page(request(A)), 2, "acceptance:15", "purchase:15");
        login(1L);
        when(permissionApi.getDeptDataPermission(77L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.emptySet()).setSelf(false));
        assertPage(service.page(request(A)), 0);
        assertPage(service.page(request(null)), 0);
    }

    @Test void historicalMixedDocumentRetainsBothActualWarehouseRows() {
        assertEquals(6L, service.page(request(A)).getTotal());
        List<?> purchase = session.getMapper(ProjectPurchaseInboundItemMapper.class).selectByInboundId(13L);
        List<?> acceptance = session.getMapper(ProjectProductInboundItemMapper.class).selectListByInboundId(13L);
        for (List<?> rows : Arrays.asList(purchase, acceptance)) {
            assertEquals(2, rows.size());
            assertEquals(new HashSet<>(Arrays.asList(Long.valueOf(A), Long.valueOf(B))), rows.stream()
                    .map(row -> new BeanWrapperImpl(row).getPropertyValue("warehouseId")).collect(Collectors.toSet()));
        }
        for (ProjectInboundRespVO row : service.page(request(A)).getList()) {
            assertNull(row.getWarehouseCode()); assertNull(row.getWarehouseName());
        }
    }

    @Test void unifiedRequestInheritsChineseWarehouseValidation() {
        try (javax.validation.ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            ProjectInboundPageReqVO req = request(null);
            assertTrue(factory.getValidator().validate(req).isEmpty());
            req.setWarehouseId("9223372036854775807"); assertTrue(factory.getValidator().validate(req).isEmpty());
            for (String invalid : Arrays.asList("", "0", "-1", "1 OR 1=1", "9223372036854775808")) {
                req.setWarehouseId(invalid);
                assertTrue(factory.getValidator().validate(req).stream().anyMatch(v ->
                        "warehouseId".equals(v.getPropertyPath().toString()) && v.getMessage().contains("仓库")), invalid);
            }
        }
    }

    private void resetFixture() {
        assertEquals(DATABASE, jdbc.queryForObject("SELECT DATABASE()", String.class));
        for (String table : Arrays.asList("project_purchase_inbound_item", "project_product_inbound_item",
                "project_purchase_inbound", "project_product_inbound", "project_base")) jdbc.execute("DROP TABLE IF EXISTS " + table);
        jdbc.execute("CREATE TABLE project_base(id BIGINT PRIMARY KEY,project_name VARCHAR(100),project_code VARCHAR(100),project_type VARCHAR(32),owner_user_id BIGINT,owner_dept_id BIGINT,tenant_id BIGINT,deleted BIT DEFAULT 0)");
        jdbc.update("INSERT INTO project_base VALUES(101,'项目101','P101','manufacture',77,10,1,0),(102,'项目102','P102','manufacture',88,20,1,0),(103,'项目103','P103','manufacture',77,10,1,0),(201,'项目201','P201','manufacture',77,10,2,0)");
        String audit = ",creator VARCHAR(64),updater VARCHAR(64),create_time TIMESTAMP NULL,update_time TIMESTAMP NULL,tenant_id BIGINT,deleted BIT DEFAULT 0";
        for (String table : Arrays.asList("project_product_inbound", "project_purchase_inbound")) {
            String collation = table.contains("purchase") ? "utf8mb4_general_ci" : "utf8mb4_unicode_ci";
            jdbc.execute("CREATE TABLE " + table + "(id BIGINT PRIMARY KEY,inbound_no VARCHAR(64),project_id BIGINT,plan_approval_id BIGINT,plan_no VARCHAR(64),inbound_date DATE,total_qty DECIMAL(18,4),status VARCHAR(32),delivery_unit VARCHAR(200),warehouse_code VARCHAR(64),warehouse_name VARCHAR(200),confirm_user_id BIGINT,confirm_time TIMESTAMP NULL,remark VARCHAR(500)" + audit + ") CHARACTER SET utf8mb4 COLLATE " + collation);
            jdbc.execute("CREATE TABLE " + table + "_item(id BIGINT PRIMARY KEY,inbound_id BIGINT,acceptance_record_id BIGINT,plan_item_id BIGINT,material_id BIGINT,material_name VARCHAR(200),product_name VARCHAR(200),spec_model VARCHAR(200),unit VARCHAR(32),qty DECIMAL(18,4),unit_price DECIMAL(18,8),amount DECIMAL(18,8),warehouse_id BIGINT,warehouse_code VARCHAR(64),warehouse_name VARCHAR(200),remark VARCHAR(500)" + audit + ")");
            for (long id = 11; id <= 19; id++) {
                long tenant = id == 15 ? 2 : 1;
                long project = id == 14 ? 102 : id == 15 ? 201 : id == 19 ? 103 : 101;
                jdbc.update("INSERT INTO " + table + "(id,inbound_no,project_id,status,delivery_unit,warehouse_code,warehouse_name,tenant_id,deleted,create_time) VALUES(?,?,?,?,?,?,?,?,?,?)",
                        id, "REF-" + id, project, id == 12 || id == 19 ? "draft" : "confirmed", "交货甲",
                        "default", "旧头仓不能冒充明细仓", tenant, id == 18, "2026-10-22 10:00:00");
            }
            item(table, 111, 11, A, 1, false); item(table, 112, 11, A, 1, false);
            item(table, 121, 12, B, 1, false); item(table, 131, 13, A, 1, false); item(table, 132, 13, B, 1, false);
            item(table, 141, 14, A, 1, false); item(table, 151, 15, A, 2, false); item(table, 161, 16, A, 1, true);
            item(table, 171, 17, B, 1, false); item(table, 172, 17, A, 2, false);
            item(table, 181, 18, A, 1, false); item(table, 191, 19, A, 1, false);
        }
    }

    private void item(String table, long id, long parent, String warehouse, long tenant, boolean deleted) {
        jdbc.update("INSERT INTO " + table + "_item(id,inbound_id,warehouse_id,warehouse_code,warehouse_name,material_id,qty,tenant_id,deleted) VALUES(?,?,?,?,?,1,1,?,?)",
                id, parent, Long.valueOf(warehouse), warehouse.equals(A) ? "A" : "B", warehouse.equals(A) ? "甲仓" : "乙仓", tenant, deleted);
    }
    private void login(long tenant) {
        TenantContextHolder.setTenantId(tenant);
        LoginUser user = new LoginUser().setId(77L).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
    }
    private ProjectInboundPageReqVO request(String warehouse) {
        ProjectInboundPageReqVO req = new ProjectInboundPageReqVO(); req.setPageNo(1); req.setPageSize(20); req.setWarehouseId(warehouse); return req;
    }
    private void assertPage(PageResult<ProjectInboundRespVO> page, long total, String... expected) {
        assertEquals(total, page.getTotal());
        assertEquals(Arrays.asList(expected), page.getList().stream().map(row -> row.getInboundType() + ":" + row.getId()).collect(Collectors.toList()));
    }
}
