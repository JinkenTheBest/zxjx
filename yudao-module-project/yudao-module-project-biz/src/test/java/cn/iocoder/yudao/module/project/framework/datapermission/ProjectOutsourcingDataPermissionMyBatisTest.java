package cn.iocoder.yudao.module.project.framework.datapermission;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDeptDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVendorMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy.DRAFTABLE_ORDER_STATUSES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@Import({ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class})
@MapperScan(basePackageClasses = {ProjectOutsourcingOrderMapper.class, ProjectBaseMapper.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:outsourcing_permission_mybatis;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(scripts = "ProjectOutsourcingDataPermissionMyBatisTest-clean.sql",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectOutsourcingDataPermissionMyBatisTest extends BaseDbUnitTest {

    private static final long LOGIN_USER_ID = 9001L;
    private static final long TENANT_ID = 1L;
    private static final long VISIBLE_DEPT_ID = 100L;
    private static final long VISIBLE_PROJECT_ID = 9101L;
    private static final long HIDDEN_PROJECT_ID = 9202L;
    private static final long OTHER_TENANT_ID = 2L;
    private static final long OTHER_TENANT_PROJECT_ID = 9303L;
    private static final long OTHER_TENANT_ORDER_ID = 1103L;
    private static final long OTHER_TENANT_ISSUE_ID = 1203L;
    private static final long OTHER_TENANT_RECEIPT_ID = 1303L;
    private static final long OTHER_TENANT_RECONCILIATION_ID = 1403L;

    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;
    @Resource
    private DataPermissionRuleHandler dataPermissionRuleHandler;
    @Resource
    private ProjectOutsourcingOrderMapper orderMapper;
    @Resource
    private ProjectOutsourcingIssueMapper issueMapper;
    @Resource
    private ProjectOutsourcingReceiptMapper receiptMapper;
    @Resource
    private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Resource
    private ProjectOutsourcingReconciliationMapper reconciliationMapper;
    @Resource
    private ProjectOutsourcingVendorMapper vendorMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private SqlSessionFactory sqlSessionFactory;

    private JdbcTemplate jdbcTemplate;

    @MockBean
    private PermissionCommonApi permissionApi;

    @BeforeEach
    void setUpFixtures() {
        TenantContextHolder.setTenantId(TENANT_ID);
        jdbcTemplate = new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
        createSchema();
        jdbcTemplate.update("DELETE FROM project_outsourcing_vendor");
        jdbcTemplate.update("DELETE FROM project_outsourcing_receipt_item");
        jdbcTemplate.update("INSERT INTO project_base "
                        + "(id, project_code, project_name, owner_user_id, owner_dept_id, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                VISIBLE_PROJECT_ID, "P-DP-VISIBLE", "Visible project", 8001L, VISIBLE_DEPT_ID, TENANT_ID);
        jdbcTemplate.update("INSERT INTO project_base "
                        + "(id, project_code, project_name, owner_user_id, owner_dept_id, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                HIDDEN_PROJECT_ID, "P-DP-HIDDEN", "Hidden project", 8002L, 200L, TENANT_ID);

        insertOrder(1101L, VISIBLE_PROJECT_ID, "OUT-DP-VISIBLE");
        insertOrder(1102L, HIDDEN_PROJECT_ID, "OUT-DP-HIDDEN");
        insertHeader("project_outsourcing_issue", "issue_no", 1201L, VISIBLE_PROJECT_ID, "ISS-DP-VISIBLE");
        insertHeader("project_outsourcing_issue", "issue_no", 1202L, HIDDEN_PROJECT_ID, "ISS-DP-HIDDEN");
        insertHeader("project_outsourcing_receipt", "receipt_no", 1301L, VISIBLE_PROJECT_ID, "REC-DP-VISIBLE");
        insertHeader("project_outsourcing_receipt", "receipt_no", 1302L, HIDDEN_PROJECT_ID, "REC-DP-HIDDEN");
        insertReconciliation(1401L, VISIBLE_PROJECT_ID, "RCN-DP-VISIBLE");
        insertReconciliation(1402L, HIDDEN_PROJECT_ID, "RCN-DP-HIDDEN");
        jdbcTemplate.update("INSERT INTO project_outsourcing_vendor "
                        + "(id, vendor_code, vendor_name, status, tenant_id) VALUES (?, ?, ?, ?, ?)",
                1501L, "V-DP-TENANT", "Tenant vendor", "ENABLED", TENANT_ID);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void testApplicationAssociationCanUseTenantProjectWithoutChangingNormalDataScope() {
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(VISIBLE_DEPT_ID)).setSelf(false));
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID).setUserType(UserTypeEnum.ADMIN.getValue());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            assertNull(projectBaseMapper.selectOne(new LambdaQueryWrapperX<ProjectBaseDO>()
                    .select(ProjectBaseDO::getId).eq(ProjectBaseDO::getId, HIDDEN_PROJECT_ID)));
            assertEquals(Long.valueOf(HIDDEN_PROJECT_ID),
                    projectBaseMapper.selectByIdForApplication(HIDDEN_PROJECT_ID).getId());
            assertEquals(Long.valueOf(HIDDEN_PROJECT_ID),
                    projectBaseMapper.selectByIdForApplicationForUpdate(HIDDEN_PROJECT_ID).getId());
            assertNull(projectBaseMapper.selectOne(new LambdaQueryWrapperX<ProjectBaseDO>()
                    .select(ProjectBaseDO::getId).eq(ProjectBaseDO::getId, HIDDEN_PROJECT_ID)));
            assertNull(orderMapper.selectById(1102L));
        }
    }

    @Test
    void testApplicationAssociationRejectsOtherTenantDeletedAndMissingProjects() {
        jdbcTemplate.update("INSERT INTO project_base (id, project_name, tenant_id) VALUES (?, ?, ?)",
                OTHER_TENANT_PROJECT_ID, "Other tenant project", OTHER_TENANT_ID);
        jdbcTemplate.update("UPDATE project_base SET deleted = 1 WHERE id = ?", HIDDEN_PROJECT_ID);
        for (Long id : new Long[] {OTHER_TENANT_PROJECT_ID, HIDDEN_PROJECT_ID, 9999L}) {
            assertNull(projectBaseMapper.selectByIdForApplication(id));
            assertNull(projectBaseMapper.selectByIdForApplicationForUpdate(id));
        }
    }

    @Test
    void testApplicationAssociationRequiresTenantContext() {
        TenantContextHolder.clear();
        assertThrows(NullPointerException.class,
                () -> projectBaseMapper.selectByIdForApplication(VISIBLE_PROJECT_ID));
        assertThrows(NullPointerException.class,
                () -> projectBaseMapper.selectByIdForApplicationForUpdate(VISIBLE_PROJECT_ID));
    }

    private void createSchema() {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_base ("
                + "id BIGINT PRIMARY KEY, project_code VARCHAR(64), project_name VARCHAR(200), "
                + "status VARCHAR(32), acceptance_status VARCHAR(32), product_qty DECIMAL(18,4), project_type VARCHAR(32), "
                + "owner_user_id BIGINT, owner_dept_id BIGINT, deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_outsourcing_vendor ("
                + "id BIGINT PRIMARY KEY, vendor_code VARCHAR(64), vendor_name VARCHAR(200), "
                + "status VARCHAR(32), contact_name VARCHAR(100), contact_phone VARCHAR(32), "
                + "tax_number VARCHAR(100), default_tax_rate DECIMAL(8,4), remark VARCHAR(500), "
                + "creator VARCHAR(64), create_time DATETIME, updater VARCHAR(64), update_time DATETIME, "
                + "deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_outsourcing_order ("
                + "id BIGINT PRIMARY KEY, order_no VARCHAR(64), project_id BIGINT, plan_approval_id BIGINT, "
                + "vendor_id BIGINT, vendor_code_snapshot VARCHAR(64), vendor_name_snapshot VARCHAR(200), "
                + "virtual_flow BOOLEAN, product_name_snapshot VARCHAR(200), product_qty_snapshot DECIMAL(18,4), "
                + "product_unit_snapshot VARCHAR(32), "
                + "order_type VARCHAR(32), currency VARCHAR(8), planned_start_date DATE, planned_end_date DATE, "
                + "status VARCHAR(32), released_by BIGINT, released_at DATETIME, reconciliation_time DATETIME, "
                + "cancel_reason VARCHAR(500), remark VARCHAR(500), creator VARCHAR(64), create_time DATETIME, "
                + "updater VARCHAR(64), update_time DATETIME, deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        createSimpleHeaderTable("project_outsourcing_issue", "issue_no");
        createSimpleHeaderTable("project_outsourcing_receipt", "receipt_no");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_outsourcing_receipt_item ("
                + "id BIGINT PRIMARY KEY, receipt_id BIGINT, order_item_id BIGINT, item_type VARCHAR(32), "
                + "quantity DECIMAL(18,4), unit_snapshot VARCHAR(32), deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_outsourcing_reconciliation ("
                + "id BIGINT PRIMARY KEY, reconciliation_no VARCHAR(64), order_id BIGINT, project_id BIGINT, "
                + "status VARCHAR(32), active_slot TINYINT, service_gross_amount DECIMAL(18,2), "
                + "service_net_amount DECIMAL(18,2), service_tax_amount DECIMAL(18,2), "
                + "company_loss_cost DECIMAL(18,2), vendor_loss_deduction DECIMAL(18,2), "
                + "adjustment_amount DECIMAL(18,2), payable_amount DECIMAL(18,2), request_id VARCHAR(100), "
                + "final_payable_amount DECIMAL(18,2), final_tax_rate DECIMAL(11,8), final_net_payable_amount DECIMAL(24,8), receipt_snapshot_json JSON, "
                + "confirmed_by BIGINT, confirmed_at DATETIME, reverse_request_id VARCHAR(100), "
                + "reversed_by BIGINT, reversed_at DATETIME, reverse_reason VARCHAR(500), remark VARCHAR(500), "
                + "creator VARCHAR(64), create_time DATETIME, updater VARCHAR(64), update_time DATETIME, "
                + "deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
    }

    private void createSimpleHeaderTable(String tableName, String numberColumn) {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS " + tableName + " ("
                + "id BIGINT PRIMARY KEY, " + numberColumn + " VARCHAR(64), order_id BIGINT, project_id BIGINT, "
                + "status VARCHAR(32), request_id VARCHAR(100), confirmed_by BIGINT, confirmed_at DATETIME, "
                + "reverse_request_id VARCHAR(100), reversed_by BIGINT, reversed_at DATETIME, "
                + "reverse_reason VARCHAR(500), remark VARCHAR(500), creator VARCHAR(64), create_time DATETIME, "
                + "updater VARCHAR(64), update_time DATETIME, deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
    }

    @Test
    void testReconciliationCandidatesAndReceiptsPreserveProjectAndTenantScope() {
        insertOrder(1103L, VISIBLE_PROJECT_ID, "OUT-DP-OTHER-TENANT");
        jdbcTemplate.update("UPDATE project_outsourcing_order SET order_type = 'REPAIR', "
                + "virtual_flow = TRUE, status = 'PARTIALLY_RECEIVED'");
        jdbcTemplate.update("UPDATE project_outsourcing_order SET tenant_id = ? WHERE id = ?",
                OTHER_TENANT_ID, 1103L);
        jdbcTemplate.update("UPDATE project_outsourcing_receipt SET status = 'CONFIRMED'");
        insertHeader("project_outsourcing_receipt", "receipt_no", 1303L, VISIBLE_PROJECT_ID, "REC-DP-DRAFT");
        insertHeader("project_outsourcing_receipt", "receipt_no", 1304L, VISIBLE_PROJECT_ID, "REC-DP-OTHER-TENANT");
        jdbcTemplate.update("UPDATE project_outsourcing_receipt SET tenant_id = ?, status = 'CONFIRMED' WHERE id = ?",
                OTHER_TENANT_ID, 1304L);
        jdbcTemplate.update("INSERT INTO project_outsourcing_receipt_item "
                        + "(id, receipt_id, order_item_id, item_type, quantity, unit_snapshot, tenant_id) "
                        + "VALUES (2001, 1301, 3001, 'REPAIRED_RETURN', 2.5000, '件', 1), "
                        + "(2002, 1301, 3001, 'REPAIRED_RETURN', 9.0000, '件', 2)");
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO().setAll(false)
                .setDeptIds(Collections.singleton(VISIBLE_DEPT_ID)).setSelf(false);
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID).setUserType(UserTypeEnum.ADMIN.getValue());
        PageParam page = new PageParam().setPageNo(1).setPageSize(10);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);
            assertEquals(1L, orderMapper.selectReconciliationOrderOptions(
                    VISIBLE_PROJECT_ID, "OUT-DP", page, DRAFTABLE_ORDER_STATUSES).getTotal());
            assertEquals(0L, orderMapper.selectReconciliationOrderOptions(
                    HIDDEN_PROJECT_ID, "OUT-DP", page, DRAFTABLE_ORDER_STATUSES).getTotal());
            assertNull(orderMapper.selectVisibleReconciliationOrder(1102L));
            assertNull(orderMapper.selectVisibleReconciliationOrder(1103L));

            assertEquals(1301L, receiptMapper.selectVisibleConfirmedForReconciliation(
                    VISIBLE_PROJECT_ID, 1101L).get(0).getId());
            assertTrue(receiptMapper.selectVisibleConfirmedForReconciliation(HIDDEN_PROJECT_ID, 1101L).isEmpty());
            assertEquals(1, receiptMapper.selectConfirmedForReconciliationForUpdate(VISIBLE_PROJECT_ID, 1101L).size());
            assertEquals(new BigDecimal("2.5000"), receiptItemMapper.selectReconciliationTraceItems(
                    Collections.singletonList(1301L), true).get(0).getQuantity());
            assertEquals(1, receiptItemMapper.selectReconciliationTraceItems(
                    Collections.singletonList(1301L), false).size());
        }
    }

    @Test
    void testRegistersRealMyBatisDataPermissionInterceptor() {
        assertNotNull(dataPermissionRuleHandler);
        assertTrue(mybatisPlusInterceptor.getInterceptors().stream()
                        .anyMatch(DataPermissionInterceptor.class::isInstance),
                "the Spring test context must register the real MyBatis data-permission interceptor");
    }

    @Test
    void testFourRealHeaderMappersApplyProjectVisibility() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false)
                .setDeptIds(Collections.singleton(VISIBLE_DEPT_ID))
                .setSelf(false);
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue());

        assertEquals(1L, countFixture("project_outsourcing_order", 1102L));
        assertEquals(1L, countFixture("project_outsourcing_issue", 1202L));
        assertEquals(1L, countFixture("project_outsourcing_receipt", 1302L));
        assertEquals(1L, countFixture("project_outsourcing_reconciliation", 1402L));

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            assertNotNull(orderMapper.selectById(1101L));
            assertNull(orderMapper.selectById(1102L));
            assertNotNull(issueMapper.selectVisibleById(1201L));
            assertNull(issueMapper.selectVisibleById(1202L));
            assertNotNull(receiptMapper.selectVisibleById(1301L));
            assertNull(receiptMapper.selectVisibleById(1302L));
            assertNotNull(reconciliationMapper.selectVisibleById(1401L));
            assertNull(reconciliationMapper.selectVisibleById(1402L));
        }
    }

    @Test
    void testVendorIsNotIncorrectlyFilteredByProjectVisibility() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false)
                .setDeptIds(Collections.emptySet())
                .setSelf(false);
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            assertNotNull(vendorMapper.selectById(1501L));
        }
    }

    @Test
    void testNoProjectPermissionRejectsAllProjectScopedHeaders() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false)
                .setDeptIds(Collections.emptySet())
                .setSelf(false);
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            assertNull(orderMapper.selectById(1101L));
            assertNull(issueMapper.selectVisibleById(1201L));
            assertNull(receiptMapper.selectVisibleById(1301L));
            assertNull(reconciliationMapper.selectVisibleById(1401L));
        }
    }

    @Test
    void testIncludingDeletedMappersReadDeletedRowsForVisibleProjectInCurrentTenant() {
        markCurrentTenantVisibleHeadersDeleted();
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false)
                .setDeptIds(Collections.singleton(VISIBLE_DEPT_ID))
                .setSelf(false);
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            assertNull(issueMapper.selectVisibleById(1201L));
            assertNull(receiptMapper.selectVisibleById(1301L));
            assertNull(reconciliationMapper.selectVisibleById(1401L));
            assertNotNull(issueMapper.selectVisibleByIdIncludingDeleted(1201L));
            assertNotNull(receiptMapper.selectVisibleByIdIncludingDeleted(1301L));
            assertNotNull(reconciliationMapper.selectVisibleByIdIncludingDeleted(1401L));
        }
    }

    @Test
    void testIncludingDeletedMappersRejectDeletedRowsWithoutProjectPermissionInCurrentTenant() {
        markCurrentTenantVisibleHeadersDeleted();
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false)
                .setDeptIds(Collections.emptySet())
                .setSelf(false);
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            assertNull(issueMapper.selectVisibleByIdIncludingDeleted(1201L));
            assertNull(receiptMapper.selectVisibleByIdIncludingDeleted(1301L));
            assertNull(reconciliationMapper.selectVisibleByIdIncludingDeleted(1401L));
        }
    }

    @Test
    void testIncludingDeletedMappersRejectDeletedRowsFromOtherTenant() {
        insertOtherTenantDeletedFixtures();
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(true)
                .setDeptIds(Collections.emptySet())
                .setSelf(false);
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            assertNull(issueMapper.selectVisibleByIdIncludingDeleted(OTHER_TENANT_ISSUE_ID));
            assertNull(receiptMapper.selectVisibleByIdIncludingDeleted(OTHER_TENANT_RECEIPT_ID));
            assertNull(reconciliationMapper.selectVisibleByIdIncludingDeleted(OTHER_TENANT_RECONCILIATION_ID));
        }
    }

    private void insertOrder(long id, long projectId, String orderNo) {
        jdbcTemplate.update("INSERT INTO project_outsourcing_order "
                        + "(id, order_no, project_id, plan_approval_id, vendor_id, vendor_code_snapshot, "
                        + "vendor_name_snapshot, order_type, status, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, orderNo, projectId, 1L, 1L, "V-DP", "Permission vendor", "PROCESSING",
                "RELEASED", TENANT_ID);
    }

    private void insertHeader(String tableName, String numberColumn, long id, long projectId, String number) {
        jdbcTemplate.update("INSERT INTO " + tableName + " "
                        + "(id, " + numberColumn + ", order_id, project_id, status, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                id, number, 1101L, projectId, "DRAFT", TENANT_ID);
    }

    private void insertReconciliation(long id, long projectId, String reconciliationNo) {
        jdbcTemplate.update("INSERT INTO project_outsourcing_reconciliation "
                        + "(id, reconciliation_no, order_id, project_id, status, service_gross_amount, "
                        + "service_net_amount, service_tax_amount, company_loss_cost, vendor_loss_deduction, "
                        + "adjustment_amount, payable_amount, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, reconciliationNo, 1101L, projectId, "DRAFT", 0, 0, 0, 0, 0, 0, 0, TENANT_ID);
    }

    private void markCurrentTenantVisibleHeadersDeleted() {
        jdbcTemplate.update("UPDATE project_outsourcing_issue SET deleted = 1 WHERE id = ?", 1201L);
        jdbcTemplate.update("UPDATE project_outsourcing_receipt SET deleted = 1 WHERE id = ?", 1301L);
        jdbcTemplate.update("UPDATE project_outsourcing_reconciliation SET deleted = 1 WHERE id = ?", 1401L);
    }

    private void insertOtherTenantDeletedFixtures() {
        jdbcTemplate.update("INSERT INTO project_base "
                        + "(id, project_code, project_name, owner_user_id, owner_dept_id, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                OTHER_TENANT_PROJECT_ID, "P-DP-OTHER-TENANT", "Other tenant project",
                8003L, VISIBLE_DEPT_ID, OTHER_TENANT_ID);
        jdbcTemplate.update("INSERT INTO project_outsourcing_order "
                        + "(id, order_no, project_id, plan_approval_id, vendor_id, vendor_code_snapshot, "
                        + "vendor_name_snapshot, order_type, status, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                OTHER_TENANT_ORDER_ID, "OUT-DP-OTHER-TENANT", OTHER_TENANT_PROJECT_ID, 1L, 1L,
                "V-DP", "Other tenant vendor", "PROCESSING", "RELEASED", OTHER_TENANT_ID);
        insertDeletedHeader("project_outsourcing_issue", "issue_no", OTHER_TENANT_ISSUE_ID,
                OTHER_TENANT_PROJECT_ID, "ISS-DP-OTHER-TENANT");
        insertDeletedHeader("project_outsourcing_receipt", "receipt_no", OTHER_TENANT_RECEIPT_ID,
                OTHER_TENANT_PROJECT_ID, "REC-DP-OTHER-TENANT");
        jdbcTemplate.update("INSERT INTO project_outsourcing_reconciliation "
                        + "(id, reconciliation_no, order_id, project_id, status, service_gross_amount, "
                        + "service_net_amount, service_tax_amount, company_loss_cost, vendor_loss_deduction, "
                        + "adjustment_amount, payable_amount, deleted, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                OTHER_TENANT_RECONCILIATION_ID, "RCN-DP-OTHER-TENANT", OTHER_TENANT_ORDER_ID,
                OTHER_TENANT_PROJECT_ID, "DRAFT", 0, 0, 0, 0, 0, 0, 0, 1, OTHER_TENANT_ID);
    }

    private void insertDeletedHeader(String tableName, String numberColumn, long id,
                                     long projectId, String number) {
        jdbcTemplate.update("INSERT INTO " + tableName + " "
                        + "(id, " + numberColumn + ", order_id, project_id, status, deleted, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, number, OTHER_TENANT_ORDER_ID, projectId, "DRAFT", 1, OTHER_TENANT_ID);
    }

    private long countFixture(String tableName, long id) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + tableName + " WHERE id = ?", Long.class, id);
        return count == null ? 0L : count;
    }

}
