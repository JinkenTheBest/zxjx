package cn.iocoder.yudao.module.project.dal.mysql.warranty;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDeptDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.builder.MapperBuilderAssistant;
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
import javax.sql.DataSource;

import java.time.LocalDate;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@Import({ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class})
@MapperScan(basePackageClasses = ProjectWarrantyMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:project_warranty_mapper_behavior;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "DROP TABLE IF EXISTS project_warranty_case",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectWarrantyMapperTest extends BaseDbUnitTest {

    private static final long TENANT_ID = 1L;

    @Resource
    private ProjectWarrantyMapper projectWarrantyMapper;
    @Resource
    private DataSource dataSource;
    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;
    @Resource
    private DataPermissionRuleHandler dataPermissionRuleHandler;
    @MockBean
    private PermissionCommonApi permissionApi;

    @BeforeEach
    void setUpDatabaseAndTenantInterceptor() {
        TenantContextHolder.setTenantId(TENANT_ID);
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        if (mybatisPlusInterceptor.getInterceptors().stream()
                .noneMatch(TenantLineInnerInterceptor.class::isInstance)) {
            MyBatisUtils.addInterceptor(mybatisPlusInterceptor,
                    new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())), 0);
        }
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_base ("
                + "id BIGINT PRIMARY KEY, owner_user_id BIGINT, owner_dept_id BIGINT, "
                + "deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_warranty_case ("
                + "id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL, signoff_id BIGINT, project_id BIGINT, "
                + "warranty_start_date DATE, warranty_end_date DATE, warranty_status VARCHAR(32), "
                + "after_sale_status VARCHAR(32), responsible_user_id BIGINT, problem VARCHAR(1000), "
                + "attachment_refs VARCHAR(4096), handling_records VARCHAR(4096), history VARCHAR(4096), "
                + "version INT, creator VARCHAR(64), create_time TIMESTAMP, updater VARCHAR(64), "
                + "update_time TIMESTAMP, deleted TINYINT DEFAULT 0)");
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ProjectWarrantyDO.class);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void insertsNewWarrantyInExistingTableWithoutAutoIncrement() throws NoSuchFieldException {
        assertEquals(IdType.ASSIGN_ID, ProjectWarrantyDO.class.getDeclaredField("id").getAnnotation(TableId.class).type());
        ProjectWarrantyDO warranty = ProjectWarrantyDO.builder()
                .projectId(100L).signoffId(200L)
                .warrantyStartDate(LocalDate.of(2026, 11, 20))
                .warrantyEndDate(LocalDate.of(2027, 11, 20))
                .warrantyStatus("ACTIVE").afterSaleStatus("NONE")
                .build();

        assertEquals(1, projectWarrantyMapper.insert(warranty));
        assertNotNull(warranty.getId());
        assertEquals(200L, new JdbcTemplate(dataSource).queryForObject(
                "SELECT signoff_id FROM project_warranty_case WHERE id = ? AND tenant_id = ?",
                Long.class, warranty.getId(), TENANT_ID));
    }

    @Test
    void pageAndPointReadsRespectTenantAndProjectDataPermission() {
        assertNotNull(dataPermissionRuleHandler);
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.update("DELETE FROM project_warranty_case");
        jdbcTemplate.update("DELETE FROM project_base");
        jdbcTemplate.update("INSERT INTO project_base(id, owner_user_id, owner_dept_id, tenant_id) VALUES "
                + "(100, 30, 40, 1), (101, 31, 41, 1), (102, 30, 40, 2)");
        insert(jdbcTemplate, 1L, TENANT_ID, 100L, 200L, "ACTIVE", "NONE", false);
        insert(jdbcTemplate, 2L, TENANT_ID, 101L, 201L, "ACTIVE", "NONE", false);
        insert(jdbcTemplate, 3L, 2L, 100L, 202L, "ACTIVE", "NONE", false);
        insert(jdbcTemplate, 4L, TENANT_ID, 100L, 203L, "ACTIVE", "NONE", true);

        LoginUser loginUser = new LoginUser().setId(30L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.getDeptDataPermission(eq(30L)))
                .thenReturn(new DeptDataPermissionRespDTO().setAll(false)
                        .setDeptIds(Collections.singleton(40L)).setSelf(false));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            ProjectWarrantyPageReqVO request = new ProjectWarrantyPageReqVO();
            request.setPageNo(1);
            request.setPageSize(20);
            PageResult<ProjectWarrantyDO> page = projectWarrantyMapper.selectPage(request);

            assertEquals(1L, page.getTotal());
            assertEquals(1L, page.getList().get(0).getId());
            assertNotNull(projectWarrantyMapper.selectById(1L));
            assertNull(projectWarrantyMapper.selectById(2L));
            assertNull(projectWarrantyMapper.selectById(3L));
            assertNull(projectWarrantyMapper.selectById(4L));
            assertNull(projectWarrantyMapper.selectByIdForUpdate(2L));
        }
    }

    @Test
    void readsReturnNoRowsWithoutAnyProjectScope() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.update("DELETE FROM project_warranty_case");
        jdbcTemplate.update("DELETE FROM project_base");
        jdbcTemplate.update("INSERT INTO project_base(id, owner_user_id, owner_dept_id, tenant_id) "
                + "VALUES (100, 30, 40, 1)");
        insert(jdbcTemplate, 1L, TENANT_ID, 100L, 200L, "ACTIVE", "NONE", false);

        LoginUser loginUser = new LoginUser().setId(31L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.getDeptDataPermission(eq(31L)))
                .thenReturn(new DeptDataPermissionRespDTO().setAll(false)
                        .setDeptIds(Collections.emptySet()).setSelf(false));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            ProjectWarrantyPageReqVO request = new ProjectWarrantyPageReqVO();
            request.setPageNo(1);
            request.setPageSize(20);
            assertEquals(0L, projectWarrantyMapper.selectPage(request).getTotal());
            assertNull(projectWarrantyMapper.selectById(1L));
        }
    }

    @Test
    void pageFiltersAllFieldsAndExcludesDeletedOrOtherTenantRows() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        insert(jdbcTemplate, 1L, TENANT_ID, 100L, 200L, "ACTIVE", "NONE", false);
        insert(jdbcTemplate, 2L, TENANT_ID, 100L, 200L, "ACTIVE", "NONE", true);
        insert(jdbcTemplate, 3L, 2L, 100L, 200L, "ACTIVE", "NONE", false);
        insert(jdbcTemplate, 4L, TENANT_ID, 101L, 200L, "ACTIVE", "NONE", false);
        insert(jdbcTemplate, 5L, TENANT_ID, 100L, 201L, "ACTIVE", "NONE", false);
        insert(jdbcTemplate, 6L, TENANT_ID, 100L, 200L, "EXPIRED", "NONE", false);
        insert(jdbcTemplate, 7L, TENANT_ID, 100L, 200L, "ACTIVE", "OPEN", false);

        ProjectWarrantyPageReqVO request = new ProjectWarrantyPageReqVO();
        request.setProjectId(100L);
        request.setSignoffId(200L);
        request.setWarrantyStatus("ACTIVE");
        request.setAfterSaleStatus("NONE");
        request.setPageNo(1);
        request.setPageSize(20);

        PageResult<ProjectWarrantyDO> page = projectWarrantyMapper.selectPage(request);

        assertEquals(1L, page.getTotal());
        assertEquals(1L, page.getList().get(0).getId());
        assertEquals(TENANT_ID, page.getList().get(0).getTenantId());
    }

    private void insert(JdbcTemplate jdbcTemplate, long id, long tenantId, long projectId, long signoffId,
            String warrantyStatus, String afterSaleStatus, boolean deleted) {
        jdbcTemplate.update("INSERT INTO project_warranty_case "
                        + "(id, tenant_id, project_id, signoff_id, warranty_status, after_sale_status, "
                        + "attachment_refs, handling_records, history, deleted) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, tenantId, projectId, signoffId, warrantyStatus, afterSaleStatus, "[]", "[]", "[]",
                deleted ? 1 : 0);
    }
}
