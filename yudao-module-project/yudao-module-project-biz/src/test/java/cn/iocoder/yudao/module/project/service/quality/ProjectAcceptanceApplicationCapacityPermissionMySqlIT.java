package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.*;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Import({ProjectAcceptanceApplicationCapacityService.class, ProjectDataPermissionConfiguration.class,
        YudaoDataPermissionAutoConfiguration.class, YudaoDeptDataPermissionAutoConfiguration.class,
        ProjectAcceptanceApplicationCapacityPermissionMySqlIT.TenantConfiguration.class})
@org.springframework.test.context.TestPropertySource(properties = "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.stdout.StdOutImpl")
class ProjectAcceptanceApplicationCapacityPermissionMySqlIT extends BaseDbUnitTest {
    @Resource private ProjectAcceptanceApplicationCapacityService capacity;
    @Resource private ProjectBaseMapper projects;
    @Resource private ProjectAcceptanceApplicationMapper applications;
    @Resource private TenantLineInnerInterceptor tenantInterceptor;
    @Resource private MybatisPlusInterceptor interceptor;
    @Resource private javax.sql.DataSource dataSource;
    @MockBean private PermissionCommonApi permissionApi;
    private Long projectId;
    @BeforeAll static void isolated() {
        assertEquals("true", System.getenv("PH2_ACCEPTANCE_ISOLATED_DB"));
        assertEquals("zxjx-ph2-020-mysql-20260924", System.getenv("PH2_ACCEPTANCE_CONTAINER"));
    }
    @BeforeEach void fixture() {
        TenantContextHolder.setTenantId(920024L);
        assertSame(tenantInterceptor, interceptor.getInterceptors().get(0));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource); jdbc.execute("DELETE FROM project_acceptance_application");
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("permission").projectName("申请权限项目")
                .ownerUserId(30L).ownerDeptId(40L).projectType("REPAIR").productQty(new BigDecimal("100"))
                .status("producing").acceptanceStatus("pending").build();
        projects.insert(project); projectId = project.getId();
        applications.insert(ProjectAcceptanceApplicationDO.builder().projectId(projectId).acceptanceNo("permission-batch")
                .roundNo(1).acceptanceType("initial").applicantUserId(30L).applyTime(LocalDateTime.now())
                .status("submitted").batchQty(new BigDecimal("40")).build());
        when(permissionApi.getDeptDataPermission(9001L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setSelf(true).setDeptIds(Collections.emptySet()));
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void applicantCanQueryCapacityWithoutProjectOwnerScopeAndWholeProjectOccupancyIsVisible() {
        LoginUser user = new LoginUser().setId(9001L).setUserType(UserTypeEnum.ADMIN.getValue());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);
            assertNull(projects.selectById(projectId), "项目档案范围必须确实拒绝非负责人");
            assertNotNull(projects.selectByIdForApplication(projectId), "既有申请关联权限仍允许当前租户项目");
            assertEquals("40.0000", capacity.getCapacity(projectId).getAppliedQty());
            assertEquals("60.0000", capacity.getCapacity(projectId).getRemainingQty());
        }
    }

    @Test void applicationCapacityStillRejectsOtherTenant() {
        TenantContextHolder.setTenantId(920025L);
        assertNull(projects.selectByIdForApplication(projectId));
        assertThrows(ServiceException.class, () -> capacity.getCapacity(projectId));
    }

    @TestConfiguration(proxyBeanMethods=false) static class TenantConfiguration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor,
                                                                   DataPermissionRuleHandler permissionHandler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0); return tenant;
        }
    }
}
