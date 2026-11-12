package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/** PH2-008宿主专用MySQL验收；固定测试租户，禁止连接共享业务库。 */
@Import({YudaoDataPermissionAutoConfiguration.class, ProjectRepairOptionMySqlIT.Configuration.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13317/ph2_004_customer?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "DELETE FROM project_base WHERE tenant_id IN (990801,990802)", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectRepairOptionMySqlIT extends BaseDbUnitTest {
    @Resource private ProjectBaseMapper mapper;
    @Resource private SqlSessionFactory sessions;
    @MockBean private PermissionCommonApi permissionApi;
    private JdbcTemplate jdbc;
    private static final long TENANT = 990801L;
    private Long process, repair, hidden, foreign, deleted;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_004_customer", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TenantContextHolder.setTenantId(TENANT);
        LoginUser user = new LoginUser().setId(808L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        process = insert("PROCESS", 808L); repair = insert("REPAIR", 808L); hidden = insert("PROCESS", 809L);
        deleted = insert("PROCESS", 808L); jdbc.update("UPDATE project_base SET deleted=1 WHERE id=?", deleted);
        TenantContextHolder.setTenantId(TENANT + 1); foreign = insert("PROCESS", 808L);
        TenantContextHolder.setTenantId(TENANT);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void projectPageFiltersTypeWithoutLosingSelfTenantOrDeletedScope() {
        ProjectBasePageReqVO request = request();
        assertEquals(Collections.singletonList(process), ids(mapper.selectPage(request).getList()));
        request.setId(repair);
        assertTrue(mapper.selectPage(request).getList().isEmpty());
        request.setId(null); request.setProjectType(null);
        assertEquals(new HashSet<>(Arrays.asList(process, repair)), new HashSet<>(ids(mapper.selectPage(request).getList())));
    }

    @Test void tenantOptionsReturnTypeAndCannotHydrateARepairAsProcess() {
        ProjectBasePageReqVO request = request();
        List<ProjectBaseDO> rows = mapper.selectOptionPage(request, TENANT).getList();
        assertEquals(Collections.singletonList(process), ids(rows));
        assertEquals("PROCESS", rows.get(0).getProjectType());
        request.setId(repair); assertTrue(mapper.selectOptionPage(request, TENANT).getList().isEmpty());
    }

    @Test void authorizedOptionsAndNameAssemblyKeepTenantIsolationAndProjectType() {
        List<Long> authorized = Arrays.asList(process, repair, hidden, foreign, deleted);
        List<ProjectBaseDO> rows = mapper.selectOptionsByAuthorizedIds(request(), authorized).getList();
        assertEquals(new HashSet<>(Arrays.asList(process, hidden)), new HashSet<>(ids(rows)));
        assertTrue(rows.stream().allMatch(row -> "PROCESS".equals(row.getProjectType())));
        List<ProjectBaseDO> names = mapper.selectNamesByAuthorizedIds(authorized);
        assertEquals(new HashSet<>(Arrays.asList(process, repair, hidden)), new HashSet<>(ids(names)));
        assertEquals("REPAIR", names.stream().filter(row -> row.getId().equals(repair)).findFirst().get().getProjectType());
    }

    @Test void acceptanceApplicationProjectionKeepsRepairTypeAndTenantBoundary() {
        assertEquals("REPAIR", mapper.selectByIdForApplication(repair).getProjectType());
        assertEquals("REPAIR", mapper.selectByIdForApplicationForUpdate(repair).getProjectType());
        assertNull(mapper.selectByIdForApplication(foreign));
        assertNull(mapper.selectByIdForApplicationForUpdate(deleted));
    }

    private ProjectBasePageReqVO request() { ProjectBasePageReqVO req = new ProjectBasePageReqVO(); req.setProjectType("PROCESS"); return req; }
    private List<Long> ids(List<ProjectBaseDO> rows) { return rows.stream().map(ProjectBaseDO::getId).collect(Collectors.toList()); }
    private Long insert(String type, Long owner) {
        ProjectBaseDO row = ProjectBaseDO.builder().projectCode("PH2-008-" + UUID.randomUUID())
                .projectName("类型筛选测试").projectType(type).status("producing").ownerUserId(owner).build();
        assertEquals(1, mapper.insert(row)); return row.getId();
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession() { return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("repairInterceptors"); }
        @Bean DeptDataPermissionRule deptRule(PermissionCommonApi api) {
            DeptDataPermissionRule rule = new DeptDataPermissionRule(api);
            rule.addUserColumn("project_base", "owner_user_id"); rule.addDeptColumn("project_base", "owner_dept_id"); return rule;
        }
        @Bean TenantLineInnerInterceptor repairInterceptors(MybatisPlusInterceptor interceptors, DataPermissionRuleHandler handler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors, tenant, 0);
            MyBatisUtils.addInterceptor(interceptors, new DataPermissionInterceptor(handler), 1); return tenant;
        }
    }
}
