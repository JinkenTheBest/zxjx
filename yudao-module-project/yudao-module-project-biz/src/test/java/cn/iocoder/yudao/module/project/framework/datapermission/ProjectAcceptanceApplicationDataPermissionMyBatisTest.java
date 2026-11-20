package cn.iocoder.yudao.module.project.framework.datapermission;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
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
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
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
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@Import({ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class})
@MapperScan(basePackageClasses = ProjectAcceptanceApplicationMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:acceptance_application_permission;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {"DELETE FROM project_acceptance_application", "DELETE FROM project_base"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectAcceptanceApplicationDataPermissionMyBatisTest extends BaseDbUnitTest {

    private static final long TENANT_ID = 1L;
    private static final long USER_ID = 9001L;
    private static final long VISIBLE_PROJECT_ID = 9101L;
    private static final long HIDDEN_PROJECT_ID = 9202L;
    private static final long VISIBLE_APPLICATION_ID = 101L;
    private static final long HIDDEN_APPLICATION_ID = 102L;

    @Resource
    private ProjectAcceptanceApplicationMapper applicationMapper;
    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;
    @Resource
    private DataPermissionRuleHandler dataPermissionRuleHandler;
    @Resource
    private org.apache.ibatis.session.SqlSessionFactory sqlSessionFactory;
    @MockBean
    private PermissionCommonApi permissionApi;

    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUpFixtures() {
        TenantContextHolder.setTenantId(TENANT_ID);
        if (mybatisPlusInterceptor.getInterceptors().stream()
                .noneMatch(TenantLineInnerInterceptor.class::isInstance)) {
            MyBatisUtils.addInterceptor(mybatisPlusInterceptor,
                    new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())), 0);
        }
        jdbcTemplate = new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_base ("
                + "id BIGINT PRIMARY KEY, owner_user_id BIGINT, owner_dept_id BIGINT, "
                + "deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_acceptance_application ("
                + "id BIGINT PRIMARY KEY, request_id VARCHAR(100), acceptance_no VARCHAR(64), round_no INT, "
                + "project_id BIGINT, process_task_id BIGINT, acceptance_type VARCHAR(32), "
                + "source_acceptance_id BIGINT, rework_id BIGINT, acceptance_record_id BIGINT, "
                + "applicant_user_id BIGINT, apply_time TIMESTAMP, inspector_user_id BIGINT, "
                + "inspect_time TIMESTAMP, status VARCHAR(50), result VARCHAR(50), batch_qty DECIMAL(18,4), "
                + "qualified_qty DECIMAL(18,4), unqualified_qty DECIMAL(18,4), problem_desc VARCHAR(1000), "
                + "full_rework BOOLEAN, attachment_urls VARCHAR(4000), custom_data VARCHAR(4000), "
                + "remark VARCHAR(500), creator VARCHAR(64), create_time TIMESTAMP, updater VARCHAR(64), "
                + "update_time TIMESTAMP, deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        jdbcTemplate.update("DELETE FROM project_acceptance_application");
        jdbcTemplate.update("DELETE FROM project_base");
        jdbcTemplate.update("INSERT INTO project_base(id, owner_user_id, owner_dept_id, tenant_id) VALUES (?, ?, ?, ?), (?, ?, ?, ?)",
                VISIBLE_PROJECT_ID, 8001L, 10L, TENANT_ID, HIDDEN_PROJECT_ID, 8002L, 20L, TENANT_ID);
        insertApplication(VISIBLE_APPLICATION_ID, VISIBLE_PROJECT_ID);
        insertApplication(HIDDEN_APPLICATION_ID, HIDDEN_PROJECT_ID);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void pageGetAndRowLockCannotReadOrProcessApplicationOutsideProjectScope() {
        assertNotNull(dataPermissionRuleHandler);
        when(permissionApi.getDeptDataPermission(eq(USER_ID)))
                .thenReturn(new DeptDataPermissionRespDTO().setAll(false)
                        .setDeptIds(Collections.singleton(10L)).setSelf(false));
        LoginUser loginUser = new LoginUser().setId(USER_ID).setUserType(UserTypeEnum.ADMIN.getValue());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            ProjectAcceptanceApplicationPageReqVO pageReqVO = new ProjectAcceptanceApplicationPageReqVO();
            pageReqVO.setPageNo(1);
            pageReqVO.setPageSize(20);
            assertEquals(1L, applicationMapper.selectPage(pageReqVO).getTotal());
            assertNotNull(applicationMapper.selectById(VISIBLE_APPLICATION_ID));
            assertNull(applicationMapper.selectById(HIDDEN_APPLICATION_ID));
            assertNull(applicationMapper.selectByIdForUpdate(HIDDEN_APPLICATION_ID));
        }
    }

    @Test
    void sharedPagePutsProcessableApplicationsFirstBeforePagination() {
        updateApplication(VISIBLE_APPLICATION_ID, "completed", "2026-11-12 12:00:00");
        updateApplication(HIDDEN_APPLICATION_ID, "submitted", "2026-11-13 12:00:00");
        insertApplication(103L, VISIBLE_PROJECT_ID);
        updateApplication(103L, "submitted", "2026-11-10 12:00:00");
        insertApplication(104L, VISIBLE_PROJECT_ID);
        updateApplication(104L, "processing", "2026-11-11 12:00:00");
        insertApplication(105L, VISIBLE_PROJECT_ID);
        updateApplication(105L, "submitted", "2026-11-11 12:00:00");
        insertApplication(106L, VISIBLE_PROJECT_ID);
        updateApplication(106L, "draft", "2026-11-09 12:00:00");
        when(permissionApi.getDeptDataPermission(eq(USER_ID)))
                .thenReturn(new DeptDataPermissionRespDTO().setAll(false)
                        .setDeptIds(Collections.singleton(10L)).setSelf(false));
        LoginUser loginUser = new LoginUser().setId(USER_ID).setUserType(UserTypeEnum.ADMIN.getValue());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            ProjectAcceptanceApplicationPageReqVO pageReqVO = new ProjectAcceptanceApplicationPageReqVO();
            pageReqVO.setPageSize(3);
            assertEquals(Arrays.asList(105L, 104L, 103L), applicationMapper.selectPage(pageReqVO).getList()
                    .stream().map(ProjectAcceptanceApplicationDO::getId).collect(Collectors.toList()));
            assertEquals(5L, applicationMapper.selectPage(pageReqVO).getTotal());
            assertEquals(VISIBLE_APPLICATION_ID, applicationMapper.selectPage(pageReqVO, 30L).getList().get(0).getId());

            pageReqVO.setPageNo(2);
            assertEquals(Arrays.asList(VISIBLE_APPLICATION_ID, 106L), applicationMapper.selectPage(pageReqVO).getList()
                    .stream().map(ProjectAcceptanceApplicationDO::getId).collect(Collectors.toList()));

            pageReqVO.setPageNo(1);
            pageReqVO.setStatus("submitted");
            assertEquals(Arrays.asList(105L, 103L), applicationMapper.selectPage(pageReqVO).getList()
                    .stream().map(ProjectAcceptanceApplicationDO::getId).collect(Collectors.toList()));
        }
    }

    private void updateApplication(long id, String status, String applyTime) {
        jdbcTemplate.update("UPDATE project_acceptance_application SET status = ?, apply_time = ? WHERE id = ?",
                status, Timestamp.valueOf(applyTime), id);
    }

    @Test
    void reinspectionLockChecksOnlyThePendingApplicationForTheSameSourceAndTenant() {
        long projectId = VISIBLE_PROJECT_ID;
        long reworkId = 701L;
        long sourceId = 801L;
        String insert = "INSERT INTO project_acceptance_application "
                + "(id, project_id, rework_id, source_acceptance_id, acceptance_type, status, deleted, tenant_id) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        jdbcTemplate.update(insert, 201L, projectId, reworkId, sourceId, "reinspection", "completed", 0, TENANT_ID);
        jdbcTemplate.update(insert, 202L, projectId, reworkId, sourceId, "reinspection", "submitted", 1, TENANT_ID);
        jdbcTemplate.update(insert, 203L, projectId, reworkId, sourceId, "reinspection", "submitted", 0, TENANT_ID + 1);
        jdbcTemplate.update(insert, 204L, projectId, reworkId, sourceId + 1, "reinspection", "submitted", 0, TENANT_ID);
        jdbcTemplate.update(insert, 205L, projectId, reworkId + 1, sourceId, "reinspection", "submitted", 0, TENANT_ID);
        jdbcTemplate.update(insert, 206L, HIDDEN_PROJECT_ID, reworkId, sourceId, "reinspection", "submitted", 0, TENANT_ID);
        jdbcTemplate.update(insert, 207L, projectId, reworkId, sourceId, "initial", "submitted", 0, TENANT_ID);

        assertFalse(applicationMapper.existsPendingReinspectionForUpdate(projectId, reworkId, sourceId));
        updateApplication(201L, "submitted", "2026-11-16 15:00:00");
        assertTrue(applicationMapper.existsPendingReinspectionForUpdate(projectId, reworkId, sourceId));
        updateApplication(201L, "processing", "2026-11-16 15:05:00");
        assertTrue(applicationMapper.existsPendingReinspectionForUpdate(projectId, reworkId, sourceId));
    }

    private void insertApplication(long id, long projectId) {
        jdbcTemplate.update("INSERT INTO project_acceptance_application "
                        + "(id, acceptance_no, round_no, project_id, process_task_id, acceptance_type, "
                        + "applicant_user_id, apply_time, status, batch_qty, qualified_qty, unqualified_qty, "
                        + "full_rework, deleted, tenant_id) VALUES (?, ?, 1, ?, 200, 'initial', 30, "
                        + "CURRENT_TIMESTAMP, 'draft', 1, 0, 0, FALSE, FALSE, ?)",
                id, "YA-" + id, projectId, TENANT_ID);
    }
}
