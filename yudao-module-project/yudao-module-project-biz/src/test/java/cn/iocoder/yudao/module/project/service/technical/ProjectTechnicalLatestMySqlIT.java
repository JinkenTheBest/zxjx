package cn.iocoder.yudao.module.project.service.technical;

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

/** PH2-012：真实MySQL查询最新资料与项目/租户权限，不连接共享业务库。 */
@Import({YudaoDataPermissionAutoConfiguration.class, ProjectTechnicalLatestMySqlIT.Configuration.class, ProjectTechnicalPrepareServiceImpl.class})
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:13319/ph2_012_technical?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
    "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {"DELETE FROM project_technical_prepare WHERE tenant_id IN (991201,991202)",
    "DELETE FROM project_base WHERE tenant_id IN (991201,991202)"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectTechnicalLatestMySqlIT extends BaseDbUnitTest {
    @Resource private ProjectTechnicalPrepareService service;
    @Resource private ProjectBaseMapper mapper;
    @Resource private SqlSessionFactory sessions;
    @MockBean private PermissionCommonApi permissionApi;
    @MockBean private cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService customIndex;
    @MockBean private cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService lifecycle;
    @MockBean private cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService operationLog;
    private JdbcTemplate jdbc;
    private Long visible, hidden, foreign, absent;
    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_012_technical", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TenantContextHolder.setTenantId(991201L);
        LoginUser user = new LoginUser().setId(808L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        visible = insert(808L); hidden = insert(809L); absent = insert(808L);
        seed(visible, 991201L, "V1"); seed(hidden, 991201L, "HIDDEN");
        TenantContextHolder.setTenantId(991202L); foreign = insert(808L); seed(foreign, 991202L, "FOREIGN");
        TenantContextHolder.setTenantId(991201L);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }
    @Test void readUpdatedFilesWithoutSnapshotAndKeepCurrentProject() {
        assertEquals("V1", service.getLatestByProject(visible).getDrawingUrl());
        jdbc.update("UPDATE project_technical_prepare SET drawing_url='V2' WHERE project_id=?", visible);
        assertEquals("V2", service.getLatestByProject(visible).getDrawingUrl());
        assertEquals(visible, service.getLatestByProject(visible).getProjectId());
        assertNull(service.getLatestByProject(absent));
        assertEquals("producing", mapper.selectById(visible).getStatus());
    }
    @Test void otherOwnerTenantAndDeletedProjectCannotReadFiles() {
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.getLatestByProject(hidden));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.getLatestByProject(foreign));
        jdbc.update("UPDATE project_base SET deleted=1 WHERE id=?", visible);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.getLatestByProject(visible));
    }
    @Test void voidedOrDeletedPreparationDoesNotAppear() {
        jdbc.update("UPDATE project_technical_prepare SET status='voided' WHERE project_id=?", visible);
        assertNull(service.getLatestByProject(visible));
        jdbc.update("UPDATE project_technical_prepare SET status='confirmed',deleted=1 WHERE project_id=?", visible);
        assertNull(service.getLatestByProject(visible));
    }
    private Long insert(Long owner) {
        ProjectBaseDO row = ProjectBaseDO.builder().projectCode("PH2-012-" + UUID.randomUUID())
                .projectName("技术资料测试").projectType("REPAIR").status("producing").ownerUserId(owner).build();
        assertEquals(1, mapper.insert(row)); return row.getId();
    }
    private void seed(Long projectId, Long tenant, String url) {
        jdbc.update("INSERT INTO project_technical_prepare(prepare_no,project_id,status,drawing_url,tenant_id) VALUES(?,?,'confirmed',?,?)", "PH2-012-" + projectId, projectId, url, tenant);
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
