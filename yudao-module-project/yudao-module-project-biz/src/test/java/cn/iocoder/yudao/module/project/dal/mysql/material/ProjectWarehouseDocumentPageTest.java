package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundPageReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.ReflectionUtils;

import javax.validation.Validation;
import javax.validation.Validator;
import java.lang.reflect.Field;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 真实H2/Mapper/租户/项目数据权限/分页插件；仅权限API返回范围使用替身，不替代HTTP授权验收。 */
class ProjectWarehouseDocumentPageTest {
    private static final String A = "9007199254740993";
    private static final String B = "9007199254740994";
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private JdbcTemplate jdbc;
    private SqlSessionTemplate session;
    private PermissionCommonApi permissionApi;

    enum Kind {
        PURCHASE("purchase_inbound", "inbound_id", "inbound_no"),
        INBOUND("product_inbound", "inbound_id", "inbound_no"),
        OUTBOUND("product_outbound", "outbound_id", "outbound_no");
        final String table;
        final String parentKey;
        final String number;
        Kind(String table, String parentKey, String number) {
            this.table = "project_" + table;
            this.parentKey = parentKey;
            this.number = number;
        }
    }

    @BeforeEach void setUp() throws Exception {
        TenantContextHolder.setTenantId(1L);
        login();
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:warehouse_page_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE project_base(id BIGINT PRIMARY KEY,owner_user_id BIGINT,owner_dept_id BIGINT,tenant_id BIGINT,deleted BIT DEFAULT 0)");
        jdbc.update("INSERT INTO project_base VALUES(101,77,10,1,0),(102,88,20,1,0),(103,77,10,1,0),(201,77,10,2,0)");
        String audit = ",creator VARCHAR(64),updater VARCHAR(64),create_time TIMESTAMP,update_time TIMESTAMP,tenant_id BIGINT,deleted BIT DEFAULT 0";
        for (Kind kind : Kind.values()) {
            jdbc.execute("CREATE TABLE " + kind.table + "(id BIGINT PRIMARY KEY,inbound_no VARCHAR(64),outbound_no VARCHAR(64),project_id BIGINT,plan_approval_id BIGINT,plan_no VARCHAR(64),inbound_date DATE,outbound_date DATE,total_qty DECIMAL(18,4),status VARCHAR(32),delivery_unit VARCHAR(200),customer_name VARCHAR(200),vehicle_no VARCHAR(64),warehouse_code VARCHAR(64),warehouse_name VARCHAR(200),confirm_user_id BIGINT,confirm_time TIMESTAMP,reverse_user_id BIGINT,reverse_time TIMESTAMP,reversed BIT,reverse_source_id BIGINT,reverse_reason VARCHAR(500),idempotency_key VARCHAR(100),signoff_status VARCHAR(50),signoff_time TIMESTAMP,warranty_start_date DATE,warranty_end_date DATE,custom_data VARCHAR(2000),remark VARCHAR(500)" + audit + ")");
            jdbc.execute("CREATE TABLE " + kind.table + "_item(id BIGINT PRIMARY KEY,inbound_id BIGINT,outbound_id BIGINT,acceptance_record_id BIGINT,plan_item_id BIGINT,material_id BIGINT,material_name VARCHAR(200),product_name VARCHAR(200),spec_model VARCHAR(200),unit VARCHAR(32),qty DECIMAL(18,4),unit_price DECIMAL(18,2),amount DECIMAL(18,2),warehouse_id BIGINT,warehouse_code VARCHAR(64),warehouse_name VARCHAR(200),remark VARCHAR(500)" + audit + ")");
            for (long id = 11; id <= 19; id++) {
                long tenant = id == 15 ? 2 : 1;
                long project = id == 14 ? 102 : id == 15 ? 201 : id == 19 ? 103 : 101;
                jdbc.update("INSERT INTO " + kind.table + "(id," + kind.number + ",project_id,plan_approval_id,status,delivery_unit,customer_name,warehouse_code,tenant_id,deleted) VALUES(?,?,?,?,?,?,?,?,?,?)",
                        id, "REF-" + id, project, id == 19 ? 202 : 201,
                        id == 12 || id == 19 ? "draft" : "confirmed", "交货甲", "客户甲", id == 13 ? null : "旧主仓不参与筛选", tenant, id == 18);
            }
            item(kind, 111, 11, A, 1, false); item(kind, 112, 11, A, 1, false);
            item(kind, 121, 12, B, 1, false);
            item(kind, 131, 13, A, 1, false); item(kind, 132, 13, B, 1, false);
            item(kind, 141, 14, A, 1, false); item(kind, 151, 15, A, 2, false);
            item(kind, 161, 16, A, 1, true);
            item(kind, 171, 17, B, 1, false); item(kind, 172, 17, A, 2, false);
            item(kind, 181, 18, A, 1, false); item(kind, 191, 19, A, 1, false);
        }
        MybatisConfiguration config = new MybatisConfiguration();
        for (Class<?> mapper : Arrays.asList(ProjectPurchaseInboundMapper.class, ProjectProductInboundMapper.class,
                ProjectProductOutboundMapper.class, ProjectPurchaseInboundItemMapper.class,
                ProjectProductInboundItemMapper.class, ProjectProductOutboundItemMapper.class, ProjectBaseMapper.class)) {
            config.addMapper(mapper);
        }
        permissionApi = mock(PermissionCommonApi.class);
        when(permissionApi.getDeptDataPermission(77L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(10L)).setSelf(false));
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new DataPermissionInterceptor(new DataPermissionRuleHandler(
                new DataPermissionRuleFactoryImpl(Collections.singletonList(new ProjectResourceDataPermissionRule(permissionApi))))));
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        plugins.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        assertEquals(Arrays.asList(DataPermissionInterceptor.class, TenantLineInnerInterceptor.class, PaginationInnerInterceptor.class),
                plugins.getInterceptors().stream().map(Object::getClass).collect(Collectors.toList()));
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds); factory.setConfiguration(config); factory.setPlugins(plugins);
        GlobalConfig global = new GlobalConfig(); global.setDbConfig(new GlobalConfig.DbConfig()); factory.setGlobalConfig(global);
        session = new SqlSessionTemplate(factory.getObject());
    }

    @AfterEach void cleanUp() {
        TenantContextHolder.clear(); SecurityContextHolder.clearContext();
        if (jdbc != null) jdbc.execute("DROP ALL OBJECTS");
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void filtersByRealItemsAndDoesNotDuplicateMixedHistory(Kind kind) {
        assertPage(page(kind, request(kind, A)), 3, 19L, 13L, 11L);
        assertPage(page(kind, request(kind, B)), 3, 17L, 13L, 12L);
        assertPage(page(kind, request(kind, "9007199254740995")), 0);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void paginationCountAndOrderUseTheSameWarehouseFilter(Kind kind) {
        PageParam req = request(kind, A); req.setPageSize(2);
        assertPage(page(kind, req), 3, 19L, 13L);
        req.setPageNo(2); assertPage(page(kind, req), 3, 11L);
        req.setPageNo(3); assertPage(page(kind, req), 3);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void absentWarehousePreservesOriginalQueryAndDataScope(Kind kind) {
        assertPage(page(kind, request(kind, null)), 6, 19L, 17L, 16L, 13L, 12L, 11L);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void filtersStillCombineWithEveryOriginalCondition(Kind kind) {
        PageParam req = request(kind, A);
        set(req, "projectId", 101L); set(req, "status", "confirmed");
        set(req, kind == Kind.OUTBOUND ? "outboundNo" : "inboundNo", "13");
        String extra = kind == Kind.PURCHASE ? "planApprovalId" : kind == Kind.INBOUND ? "deliveryUnit" : "customerName";
        set(req, extra, kind == Kind.PURCHASE ? 201L : "甲");
        assertPage(page(kind, req), 1, 13L);
        set(req, extra, kind == Kind.PURCHASE ? 999L : "不存在");
        assertPage(page(kind, req), 0);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void tenantAndProjectPermissionsApplyToBothRowsAndCount(Kind kind) {
        assertPage(page(kind, request(kind, A)), 3, 19L, 13L, 11L);
        TenantContextHolder.setTenantId(2L); login();
        assertPage(page(kind, request(kind, A)), 1, 15L);
        TenantContextHolder.setTenantId(1L); login();
        when(permissionApi.getDeptDataPermission(77L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.emptySet()).setSelf(false));
        assertPage(page(kind, request(kind, A)), 0);
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void pageFilterDoesNotTrimTheOriginalMixedDocumentItems(Kind kind) {
        assertTrue(ids(page(kind, request(kind, A))).contains(13L));
        List<?> rows = kind == Kind.PURCHASE ? session.getMapper(ProjectPurchaseInboundItemMapper.class).selectByInboundId(13L)
                : kind == Kind.INBOUND ? session.getMapper(ProjectProductInboundItemMapper.class).selectListByInboundId(13L)
                : session.getMapper(ProjectProductOutboundItemMapper.class).selectListByOutboundId(13L);
        assertEquals(new HashSet<>(Arrays.asList(Long.valueOf(A), Long.valueOf(B))), rows.stream()
                .map(row -> new BeanWrapperImpl(row).getPropertyValue("warehouseId")).collect(Collectors.toSet()));
        assertEquals(2, rows.size());
    }

    @ParameterizedTest @EnumSource(Kind.class)
    void warehouseIdIsOptionalPositiveLongRangeStringWithChineseMessage(Kind kind) {
        PageParam req = request(kind, A);
        assertEquals(String.class, ReflectionUtils.findField(req.getClass(), "warehouseId").getType());
        assertTrue(VALIDATOR.validate(req).isEmpty());
        set(req, "warehouseId", "9223372036854775807"); assertTrue(VALIDATOR.validate(req).isEmpty());
        set(req, "warehouseId", null); assertTrue(VALIDATOR.validate(req).isEmpty());
        for (String invalid : Arrays.asList("", " ", "0", "-1", "1.1", "abc", "1 OR 1=1", "9223372036854775808")) {
            set(req, "warehouseId", invalid);
            assertTrue(VALIDATOR.validate(req).stream().anyMatch(v -> "warehouseId".equals(v.getPropertyPath().toString())
                    && v.getMessage().contains("仓库") && v.getMessage().contains("查询")), invalid);
        }
    }

    private void item(Kind kind, long id, long parent, String warehouse, long tenant, boolean deleted) {
        jdbc.update("INSERT INTO " + kind.table + "_item(id," + kind.parentKey + ",warehouse_id,warehouse_code,warehouse_name,material_id,qty,tenant_id,deleted) VALUES(?,?,?,?,?,1,1,?,?)",
                id, parent, Long.valueOf(warehouse), warehouse.equals(A) ? "A" : "B", warehouse.equals(A) ? "甲仓" : "乙仓", tenant, deleted);
    }
    private void login() {
        LoginUser user = new LoginUser().setId(77L).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(TenantContextHolder.getTenantId());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
    }
    private PageParam request(Kind kind, String warehouse) {
        PageParam req = kind == Kind.PURCHASE ? new ProjectPurchaseInboundPageReqVO()
                : kind == Kind.INBOUND ? new ProjectProductInboundPageReqVO() : new ProjectProductOutboundPageReqVO();
        req.setPageNo(1); req.setPageSize(20);
        if (warehouse != null) {
            assertNotNull(ReflectionUtils.findField(req.getClass(), "warehouseId"), "分页请求必须支持当前仓warehouseId");
            set(req, "warehouseId", warehouse);
        }
        return req;
    }
    private PageResult<?> page(Kind kind, PageParam req) {
        return kind == Kind.PURCHASE ? session.getMapper(ProjectPurchaseInboundMapper.class).selectPage((ProjectPurchaseInboundPageReqVO) req)
                : kind == Kind.INBOUND ? session.getMapper(ProjectProductInboundMapper.class).selectPage((ProjectProductInboundPageReqVO) req)
                : session.getMapper(ProjectProductOutboundMapper.class).selectPage((ProjectProductOutboundPageReqVO) req);
    }
    private void set(Object bean, String property, Object value) { new BeanWrapperImpl(bean).setPropertyValue(property, value); }
    private List<Long> ids(PageResult<?> page) {
        return page.getList().stream().map(row -> (Long) new BeanWrapperImpl(row).getPropertyValue("id")).collect(Collectors.toList());
    }
    private void assertPage(PageResult<?> page, long total, Long... expected) {
        assertEquals(total, page.getTotal()); assertEquals(Arrays.asList(expected), ids(page));
    }
}
