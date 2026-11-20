package cn.iocoder.yudao.module.project.framework.datapermission;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDeptDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@Import({ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class})
@MapperScan(basePackageClasses = ProjectOperationLogMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:operation_log_permission_mybatis;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {"DELETE FROM project_operation_log", "DELETE FROM project_base"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectOperationLogDataPermissionMyBatisTest extends BaseDbUnitTest {

    private static final long LOGIN_USER_ID = 9001L;
    private static final long TENANT_ID = 1L;
    private static final long VISIBLE_DEPT_ID = 100L;
    private static final long VISIBLE_PROJECT_ID = 9101L;
    private static final long HIDDEN_PROJECT_ID = 9202L;
    private static final long DELETED_PROJECT_ID = 9252L;
    private static final long OTHER_TENANT_ID = 2L;
    private static final long OTHER_TENANT_PROJECT_ID = 9303L;

    @Resource
    private ProjectOperationLogMapper operationLogMapper;
    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;
    @Resource
    private DataPermissionRuleHandler dataPermissionRuleHandler;
    @Resource
    private SqlSessionFactory sqlSessionFactory;
    @MockBean
    private PermissionCommonApi permissionApi;

    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUpFixtures() {
        TenantContextHolder.setTenantId(TENANT_ID);
        if (mybatisPlusInterceptor.getInterceptors().stream()
                .noneMatch(TenantLineInnerInterceptor.class::isInstance)) {
            MyBatisUtils.addInterceptor(mybatisPlusInterceptor, new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties())), 0);
        }
        jdbcTemplate = new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
        createSchema();
        jdbcTemplate.update("DELETE FROM project_operation_log");
        jdbcTemplate.update("DELETE FROM project_base");
        insertProject(VISIBLE_PROJECT_ID, "P-LOG-VISIBLE", VISIBLE_DEPT_ID, TENANT_ID);
        insertProject(HIDDEN_PROJECT_ID, "P-LOG-HIDDEN", 200L, TENANT_ID);
        insertProject(DELETED_PROJECT_ID, "P-LOG-DELETED", VISIBLE_DEPT_ID, TENANT_ID);
        jdbcTemplate.update("UPDATE project_base SET deleted = 1 WHERE id = ?", DELETED_PROJECT_ID);
        insertProject(OTHER_TENANT_PROJECT_ID, "P-LOG-OTHER-TENANT", VISIBLE_DEPT_ID, OTHER_TENANT_ID);

        insertLog(101L, VISIBLE_PROJECT_ID, "project_product_outbound", 501L,
                "2026-07-30 10:00:00", TENANT_ID);
        insertLog(102L, VISIBLE_PROJECT_ID, "project_product_outbound", 501L,
                "2026-07-30 11:00:00", TENANT_ID);
        insertLog(103L, VISIBLE_PROJECT_ID, "project_product_outbound", 501L,
                "2026-07-30 11:00:00", TENANT_ID);
        insertLog(104L, VISIBLE_PROJECT_ID, "project_delivery_signoff", 501L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(105L, VISIBLE_PROJECT_ID, "project_product_outbound", 502L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(201L, HIDDEN_PROJECT_ID, "project_product_outbound", 601L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(301L, OTHER_TENANT_PROJECT_ID, "project_product_outbound", 701L,
                "2026-07-30 12:00:00", OTHER_TENANT_ID);
        insertLog(401L, DELETED_PROJECT_ID, "project_cost_apply", 801L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(501L, VISIBLE_PROJECT_ID, "project_cost_apply", 801L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(502L, VISIBLE_PROJECT_ID, "project_cost_apply", 801L,
                "2026-07-30 13:00:00", TENANT_ID);
        insertLog(601L, VISIBLE_PROJECT_ID, "project_material_requisition", 901L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(602L, VISIBLE_PROJECT_ID, "project_material_requisition", 901L,
                "2026-07-30 13:00:00", TENANT_ID);
        insertLog(701L, VISIBLE_PROJECT_ID, "project_plan_approval", 1001L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(702L, VISIBLE_PROJECT_ID, "project_plan_approval", 1001L,
                "2026-07-30 13:00:00", TENANT_ID);
        insertLog(801L, VISIBLE_PROJECT_ID, "project_work_report", 1101L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(802L, VISIBLE_PROJECT_ID, "project_work_report", 1101L,
                "2026-07-30 13:00:00", TENANT_ID);
        insertLog(901L, VISIBLE_PROJECT_ID, "project_delivery_signoff", 1201L,
                "2026-07-30 12:00:00", TENANT_ID);
        insertLog(902L, VISIBLE_PROJECT_ID, "project_delivery_signoff", 1201L,
                "2026-07-30 13:00:00", TENANT_ID);

        insertScopedLog(1001L, VISIBLE_PROJECT_ID, VISIBLE_PROJECT_ID, "project", "update",
                "2026-07-30 14:00:00", TENANT_ID);
        insertScopedLog(1002L, VISIBLE_PROJECT_ID, 9999L, "project", "update",
                "2026-07-30 14:01:00", TENANT_ID);
        insertScopedLog(1003L, VISIBLE_PROJECT_ID, 2001L, "project_contract", "contract_bind",
                "2026-07-30 14:02:00", TENANT_ID);
        insertScopedLog(1004L, VISIBLE_PROJECT_ID, 2002L, "project_contract", "contract_unbind",
                "2026-07-30 14:03:00", TENANT_ID);
        insertScopedLog(1005L, VISIBLE_PROJECT_ID, 2003L, "project_contract", "contract_transfer",
                "2026-07-30 14:04:00", TENANT_ID);
        insertScopedLog(1006L, VISIBLE_PROJECT_ID, 2004L, "project_contract", "contract_void",
                "2026-07-30 14:05:00", TENANT_ID);
        insertScopedLog(1007L, VISIBLE_PROJECT_ID, 2005L, "project_contract", "update",
                "2026-07-30 14:06:00", TENANT_ID);
        insertScopedLog(1008L, HIDDEN_PROJECT_ID, 2006L, "project_contract", "contract_bind",
                "2026-07-30 14:07:00", TENANT_ID);
        insertScopedLog(1009L, DELETED_PROJECT_ID, 2007L, "project_contract", "contract_bind",
                "2026-07-30 14:08:00", TENANT_ID);
        insertScopedLog(1010L, OTHER_TENANT_PROJECT_ID, 2008L, "project_contract", "contract_bind",
                "2026-07-30 14:09:00", OTHER_TENANT_ID);

        insertScopedLog(2001L, null, 3001L, "project_contract", "contract_void",
                "2026-07-30 15:00:00", TENANT_ID);
        insertScopedLog(2002L, null, 3001L, "project_contract", "contract_void",
                "2026-07-30 15:01:00", TENANT_ID);
        insertScopedLog(2003L, 9999L, 3001L, "project_contract", "contract_void",
                "2026-07-30 15:02:00", TENANT_ID);
        insertScopedLog(2004L, null, 3001L, "project_contract", "contract_bind",
                "2026-07-30 15:03:00", TENANT_ID);
        insertScopedLog(2005L, null, 3002L, "project_contract", "contract_void",
                "2026-07-30 15:04:00", TENANT_ID);
        insertScopedLog(2006L, null, 3001L, "project", "contract_void",
                "2026-07-30 15:05:00", TENANT_ID);
        insertScopedLog(2007L, null, 3001L, "project_contract", "contract_void",
                "2026-07-30 15:06:00", OTHER_TENANT_ID);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void testRegistersTenantAndProjectDataPermissionInterceptors() {
        assertNotNull(dataPermissionRuleHandler);
        assertTrue(mybatisPlusInterceptor.getInterceptors().stream()
                .anyMatch(TenantLineInnerInterceptor.class::isInstance));
        assertTrue(mybatisPlusInterceptor.getInterceptors().stream()
                .anyMatch(DataPermissionInterceptor.class::isInstance));
    }

    @Test
    void testThreeKeyPageUsesStableDescendingOrder() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO().setAll(true)
                .setDeptIds(Collections.emptySet()).setSelf(false);
        PageResult<ProjectOperationLogDO> page = selectAs(permission,
                request(VISIBLE_PROJECT_ID, "project_product_outbound", 501L));

        assertEquals(3L, page.getTotal());
        assertEquals(Arrays.asList(103L, 102L, 101L), page.getList().stream()
                .map(ProjectOperationLogDO::getId).collect(Collectors.toList()));
    }

    @Test
    void testProjectVisibilityFiltersHiddenProject() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO().setAll(false)
                .setDeptIds(Collections.singleton(VISIBLE_DEPT_ID)).setSelf(false);

        assertEquals(3L, selectAs(permission,
                request(VISIBLE_PROJECT_ID, "project_product_outbound", 501L)).getTotal());
        assertEquals(0L, selectAs(permission,
                request(HIDDEN_PROJECT_ID, "project_product_outbound", 601L)).getTotal());
    }

    @Test
    void testTenantIsolationRejectsOtherTenantLog() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO().setAll(true)
                .setDeptIds(Collections.emptySet()).setSelf(false);

        assertEquals(0L, selectAs(permission,
                request(OTHER_TENANT_PROJECT_ID, "project_product_outbound", 701L)).getTotal());
    }

    @Test
    void testAllSupportedObjectCodesUseSqlPageAndExcludeDeletedProject() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO().setAll(true)
                .setDeptIds(Collections.emptySet()).setSelf(false);
        for (String objectCode : Arrays.asList("project_product_outbound", "project_delivery_signoff",
                "project_cost_apply", "project_material_requisition", "project_plan_approval",
                "project_work_report")) {
            ProjectOperationLogPageReqVO reqVO = request(VISIBLE_PROJECT_ID, objectCode,
                    objectCode.equals("project_product_outbound") ? 501L
                            : objectCode.equals("project_delivery_signoff") ? 1201L
                            : objectCode.equals("project_cost_apply") ? 801L
                            : objectCode.equals("project_material_requisition") ? 901L
                            : objectCode.equals("project_plan_approval") ? 1001L : 1101L);
            reqVO.setPageSize(1);
            PageResult<ProjectOperationLogDO> page = selectAs(permission, reqVO);
            assertEquals(objectCode.equals("project_product_outbound") ? 3L : 2L,
                    page.getTotal(), objectCode);
            assertEquals(1, page.getList().size(), objectCode);
        }

        DeptDataPermissionRespDTO scopedPermission = new DeptDataPermissionRespDTO().setAll(false)
                .setDeptIds(Collections.singleton(VISIBLE_DEPT_ID)).setSelf(false);
        assertEquals(0L, selectAs(scopedPermission,
                request(DELETED_PROJECT_ID, "project_cost_apply", 801L)).getTotal());
    }

    @Test
    void testProjectScopeUsesExactOrPredicateAndDatabasePagination() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO().setAll(false)
                .setDeptIds(Collections.singleton(VISIBLE_DEPT_ID)).setSelf(false);
        PageParam pageParam = new PageParam().setPageNo(1).setPageSize(2);

        PageResult<ProjectOperationLogDO> page = selectProjectAs(permission, VISIBLE_PROJECT_ID, pageParam);

        assertEquals(4L, page.getTotal());
        assertEquals(Arrays.asList(1005L, 1004L), page.getList().stream()
                .map(ProjectOperationLogDO::getId).collect(Collectors.toList()));

        pageParam.setPageNo(2);
        page = selectProjectAs(permission, VISIBLE_PROJECT_ID, pageParam);
        assertEquals(4L, page.getTotal());
        assertEquals(Arrays.asList(1003L, 1001L), page.getList().stream()
                .map(ProjectOperationLogDO::getId).collect(Collectors.toList()));
    }

    @Test
    void testProjectTimelineHidesReceiptBeforePagingAndPreservesHistoricalLog() {
        long projectId = 9404L;
        insertProject(projectId, "P-LOG-RECEIPT", VISIBLE_DEPT_ID, TENANT_ID);
        insertScopedLog(3001L, projectId, projectId, "project", "update",
                "2026-07-30 10:00:00", TENANT_ID);
        insertScopedLog(3002L, projectId, 4001L, "project_receipt_record", "receipt_record_confirm",
                "2026-07-30 11:00:00", TENANT_ID);
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO().setAll(false)
                .setDeptIds(Collections.singleton(VISIBLE_DEPT_ID)).setSelf(false);

        PageResult<ProjectOperationLogDO> page = selectProjectAs(permission, projectId,
                new PageParam().setPageNo(1).setPageSize(1));

        assertEquals(1L, page.getTotal());
        assertEquals(Collections.singletonList(3001L), page.getList().stream()
                .map(ProjectOperationLogDO::getId).collect(Collectors.toList()));
        assertEquals(1L, selectAs(permission, request(projectId, "project_receipt_record", 4001L)).getTotal());
    }

    @Test
    void testContractScopeRequiresNullProjectAndVoidActionAndKeepsTenantFilter() {
        PageParam pageParam = new PageParam().setPageNo(1).setPageSize(1);

        PageResult<ProjectOperationLogDO> page = DataPermissionUtils.executeIgnore(
                () -> operationLogMapper.selectContractPage(3001L, pageParam));

        assertEquals(2L, page.getTotal());
        assertEquals(Collections.singletonList(2002L), page.getList().stream()
                .map(ProjectOperationLogDO::getId).collect(Collectors.toList()));
    }

    private PageResult<ProjectOperationLogDO> selectAs(DeptDataPermissionRespDTO permission,
            ProjectOperationLogPageReqVO reqVO) {
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID).setUserType(UserTypeEnum.ADMIN.getValue());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);
            return operationLogMapper.selectPage(reqVO);
        }
    }

    private PageResult<ProjectOperationLogDO> selectProjectAs(DeptDataPermissionRespDTO permission,
            long projectId, PageParam pageParam) {
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID).setUserType(UserTypeEnum.ADMIN.getValue());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);
            return operationLogMapper.selectProjectPage(projectId, pageParam);
        }
    }

    private ProjectOperationLogPageReqVO request(long projectId, String objectCode, long bizId) {
        ProjectOperationLogPageReqVO reqVO = new ProjectOperationLogPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);
        reqVO.setProjectId(projectId);
        reqVO.setObjectCode(objectCode);
        reqVO.setBizId(bizId);
        return reqVO;
    }

    private void createSchema() {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_base ("
                + "id BIGINT PRIMARY KEY, project_code VARCHAR(64), project_name VARCHAR(200), "
                + "owner_user_id BIGINT, owner_dept_id BIGINT, deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_operation_log ("
                + "id BIGINT PRIMARY KEY, object_code VARCHAR(64), biz_id BIGINT, project_id BIGINT, "
                + "action_type VARCHAR(64), action_name VARCHAR(100), reason VARCHAR(500), "
                + "operator_user_id BIGINT, operator_dept_id BIGINT, operate_time DATETIME, "
                + "before_snapshot VARCHAR(4000), after_snapshot VARCHAR(4000), remark VARCHAR(500), "
                + "creator VARCHAR(64), create_time DATETIME, updater VARCHAR(64), update_time DATETIME, "
                + "deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
    }

    private void insertProject(long id, String code, long ownerDeptId, long tenantId) {
        jdbcTemplate.update("INSERT INTO project_base "
                        + "(id, project_code, project_name, owner_user_id, owner_dept_id, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                id, code, code, 8001L, ownerDeptId, tenantId);
    }

    private void insertLog(long id, long projectId, String objectCode, long bizId,
            String operateTime, long tenantId) {
        jdbcTemplate.update("INSERT INTO project_operation_log "
                        + "(id, object_code, biz_id, project_id, action_type, action_name, operate_time, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, objectCode, bizId, projectId, "test_action", "Test action", operateTime, tenantId);
    }

    private void insertScopedLog(long id, Long projectId, long bizId, String objectCode, String actionType,
            String operateTime, long tenantId) {
        jdbcTemplate.update("INSERT INTO project_operation_log "
                        + "(id, object_code, biz_id, project_id, action_type, action_name, operate_time, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, objectCode, bizId, projectId, actionType, actionType, operateTime, tenantId);
    }

}
