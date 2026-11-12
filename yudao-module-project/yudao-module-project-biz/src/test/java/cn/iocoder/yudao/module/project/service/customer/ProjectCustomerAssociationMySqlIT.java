package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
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
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectReferenceGuardService;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 固定 PH2 专用库，清理仅本包两测试租户。 */
@Import({ProjectBaseServiceImpl.class, ProjectCustomerAssociationService.class,
        ProjectCustomerServiceImpl.class, ProjectOperationLogServiceImpl.class,
        YudaoDataPermissionAutoConfiguration.class, ProjectCustomerAssociationMySqlIT.Configuration.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13317/ph2_004_customer?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {"DELETE FROM project_operation_log WHERE tenant_id IN (990601,990602)",
        "DELETE FROM project_base WHERE tenant_id IN (990601,990602)",
        "DELETE FROM project_customer WHERE tenant_id IN (990601,990602)"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectCustomerAssociationMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 990601L;
    @Resource private ProjectBaseService projectService;
    @Resource private ProjectCustomerService customerService;
    @Resource private ProjectCustomerAssociationService association;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @MockBean private ProjectCustomIndexService customIndexService;
    @MockBean private ProjectLifecycleService lifecycleService;
    @MockBean private ProjectReferenceGuardService referenceGuardService;
    @MockBean private PermissionCommonApi permissionApi;
    private JdbcTemplate jdbc;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_004_customer", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TenantContextHolder.setTenantId(TENANT);
        login(606L);
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void createRequiresEffectiveSameTenantCustomerAndDoesNotCopyLongName() {
        assertThrows(ServiceException.class, () -> projectService.createProject(request(null, null)));
        assertThrows(ServiceException.class, () -> projectService.createProject(request(null, 999999999L)));
        Long customer = customer(String.join("", Collections.nCopies(255, "客")));
        Long id = projectService.createProject(request(null, customer));
        assertEquals(customer, projectMapper.selectById(id).getCustomerId());
        assertNull(projectMapper.selectById(id).getCustomerName());
        assertEquals(255, response(id).getCustomerName().length());
        TenantContextHolder.setTenantId(TENANT + 1);
        assertThrows(ServiceException.class, () -> projectService.createProject(request(null, customer)));
        TenantContextHolder.setTenantId(TENANT);
        jdbc.update("UPDATE project_customer SET deleted=1 WHERE id=?", customer);
        assertThrows(ServiceException.class, () -> projectService.createProject(request(null, customer)));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_base WHERE tenant_id=?", Integer.class, TENANT));
    }

    @Test void renameChangesDisplayAndNameFilterWithoutBreakingId() {
        Long customer = customer("旧档案名称");
        Long project = projectService.createProject(request(null, customer));
        ProjectCustomerSaveReqVO edit = new ProjectCustomerSaveReqVO();
        edit.setId(customer); edit.setCustomerName("新档案名称"); edit.setCustomerDate(LocalDate.now());
        customerService.updateCustomer(edit);
        assertEquals(customer, response(project).getCustomerId());
        assertEquals("新档案名称", response(project).getCustomerName());
        ProjectBasePageReqVO query = new ProjectBasePageReqVO();
        query.setCustomerName("旧档案"); assertEquals(0L, projectService.getProjectPage(query).getTotal());
        query.setCustomerName("新档案"); assertEquals(1L, projectService.getProjectPage(query).getTotal());
        query.setCustomerId(customer + 100); assertEquals(0L, projectService.getProjectPage(query).getTotal());
        query.setCustomerId(customer); assertEquals(1L, projectService.getProjectPage(query).getTotal());
        query.setCustomerName("' OR 1=1 --"); assertEquals(0L, projectService.getProjectPage(query).getTotal());
        assertEquals(1L, projectMapper.selectPageForQualityTrace(new cn.iocoder.yudao.framework.common.pojo.PageParam(), null, "新档案").getTotal());
    }

    @Test void reassignmentKeepsAmountsAndWritesBeforeAfterOnce() {
        Long first = customer("客户甲"); Long second = customer("客户乙");
        Long id = projectService.createProject(request(null, first));
        jdbc.update("UPDATE project_base SET received_amount=500,total_cost_amount=120 WHERE id=?", id);
        projectService.updateProject(request(id, second));
        ProjectBaseDO row = projectMapper.selectById(id);
        assertEquals(second, row.getCustomerId());
        assertEquals(0, new BigDecimal("120").compareTo(row.getTotalCostAmount()));
        assertEquals(0, new BigDecimal("380").compareTo(row.getProfitAmount()));
        assertEquals(first.toString(), jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(before_snapshot,'$.customerId')) FROM project_operation_log WHERE project_id=? AND action_type='project_customer_change'", String.class, id));
        assertEquals(second.toString(), jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(after_snapshot,'$.customerId')) FROM project_operation_log WHERE project_id=? AND action_type='project_customer_change'", String.class, id));
        assertEquals("客户乙", jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(after_snapshot,'$.customerName')) FROM project_operation_log WHERE project_id=? AND action_type='project_customer_change'", String.class, id));
        projectService.updateProject(request(id, second));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE project_id=? AND action_type='project_customer_change'", Integer.class, id));
    }

    @Test void oldUnassociatedProjectCanBeLinkedWithoutChangingStoredLegacyName() {
        Long customer = customer("正式客户");
        Long id = projectService.createProject(request(null, customer));
        jdbc.update("UPDATE project_base SET customer_id=NULL,customer_name='旧自由文本' WHERE id=?", id);
        assertNull(response(id).getCustomerName());
        projectService.updateProject(request(id, customer));
        assertEquals("正式客户", response(id).getCustomerName());
        assertEquals("旧自由文本", jdbc.queryForObject("SELECT customer_name FROM project_base WHERE id=?", String.class, id));
        assertNull(jdbc.queryForObject("SELECT JSON_EXTRACT(before_snapshot,'$.customerId') FROM project_operation_log WHERE project_id=? AND action_type='project_customer_change'", String.class, id));
    }

    @Test void reassignmentAndAuditRollbackTogetherWhenLaterBusinessStepFails() {
        Long first = customer("回滚甲"); Long second = customer("回滚乙");
        Long id = projectService.createProject(request(null, first));
        doThrow(new IllegalStateException("索引写入模拟失败")).when(customIndexService).refreshIndex(any(), any(), any());
        assertThrows(IllegalStateException.class, () -> projectService.updateProject(request(id, second)));
        assertEquals(first, projectMapper.selectById(id).getCustomerId());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE project_id=? AND action_type='project_customer_change'", Integer.class, id));
    }

    @Test void forbiddenProjectAndForeignTenantCannotBeReassigned() {
        Long first = customer("权限甲"); Long second = customer("权限乙");
        Long id = projectService.createProject(request(null, first));
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        login(607L);
        assertThrows(ServiceException.class, () -> projectService.updateProject(request(id, second)));
        assertEquals(0L, projectService.getProjectPage(new ProjectBasePageReqVO()).getTotal());
        TenantContextHolder.setTenantId(TENANT + 1);
        login(606L);
        assertThrows(ServiceException.class, () -> projectService.updateProject(request(id, second)));
        assertEquals(first, jdbc.queryForObject("SELECT customer_id FROM project_base WHERE id=?", Long.class, id));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE project_id=? AND action_type='project_customer_change'", Integer.class, id));
    }

    private void login(Long id) {
        LoginUser user = new LoginUser().setId(id).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
    }
    private Long customer(String name) {
        ProjectCustomerSaveReqVO req = new ProjectCustomerSaveReqVO();
        req.setCustomerName(name); req.setCustomerDate(LocalDate.now()); return customerService.createCustomer(req);
    }
    private ProjectBaseSaveReqVO request(Long id, Long customerId) {
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO(); req.setId(id); req.setCustomerId(customerId);
        req.setProjectName("项目客户关联测试"); req.setProjectType("REPAIR"); req.setProductQty(BigDecimal.ONE);
        req.setStatus("opened"); req.setOwnerUserId(606L); return req;
    }
    private ProjectBaseRespVO response(Long id) {
        ProjectBaseDO project = projectService.validateProject(id);
        ProjectBaseRespVO response = new ProjectBaseRespVO(); response.setId(id);
        response.setCustomerId(project.getCustomerId()); response.setCustomerName(project.getCustomerName());
        association.fillNames(Collections.singletonList(response)); return response;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession() {
            return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("associationInterceptors");
        }
        @Bean DeptDataPermissionRule deptRule(PermissionCommonApi permissionApi) {
            DeptDataPermissionRule rule = new DeptDataPermissionRule(permissionApi);
            rule.addUserColumn("project_base", "owner_user_id");
            rule.addDeptColumn("project_base", "owner_dept_id"); return rule;
        }
        @Bean TenantLineInnerInterceptor associationInterceptors(MybatisPlusInterceptor interceptor, DataPermissionRuleHandler handler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0);
            MyBatisUtils.addInterceptor(interceptor, new DataPermissionInterceptor(handler), 1);
            return tenant;
        }
    }
}
