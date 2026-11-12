package cn.iocoder.yudao.module.project.service.process;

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

@Import({YudaoDataPermissionAutoConfiguration.class, ProjectTemplatePlanMySqlIT.Configuration.class, ProjectProcessTemplateServiceImpl.class})
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:13320/ph2_013_template?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
    "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {"DELETE FROM project_process_template_item WHERE tenant_id=991301",
    "DELETE FROM project_process_template WHERE tenant_id=991301"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectTemplatePlanMySqlIT extends BaseDbUnitTest {
    @Resource private ProjectProcessTemplateService service;
    @Resource private SqlSessionFactory sessions;
    @MockBean private PermissionCommonApi permissionApi;
    @MockBean private cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService operationLog;
    private JdbcTemplate jdbc;
    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_013_template", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TenantContextHolder.setTenantId(991301L);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }
    @Test void fourFieldsPersistAndUpdateWithoutMultiplyingAmount() {
        cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO req = request();
        Long id = service.createProcessTemplate(req);
        cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO first = service.getProcessTemplateItemList(id).get(0);
        assertEquals(new java.math.BigDecimal("300.00"), first.getInitialLaborAmount());
        assertEquals(new java.math.BigDecimal("10.0000"), first.getTargetQty());
        assertEquals(java.time.LocalDate.of(2026,9,23), first.getPlanStartDate());
        assertEquals(java.time.LocalDate.of(2026,9,25), first.getPlanFinishDate());
        cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateRespVO.Item response =
                cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean(first, cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateRespVO.Item.class);
        String json = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(response);
        assertTrue(json.contains("\"initialLaborAmount\":\"300.00\""));
        assertTrue(json.contains("\"planStartDate\":\"2026-09-23\""));
        req.setId(id); req.getItems().get(0).setInitialLaborAmount(java.math.BigDecimal.ZERO);
        service.updateProcessTemplate(req);
        assertEquals(1, service.getProcessTemplateItemList(id).size());
        assertEquals(new java.math.BigDecimal("0.00"), service.getProcessTemplateItemList(id).get(0).getInitialLaborAmount());
        assertEquals(new java.math.BigDecimal("300.00"), jdbc.queryForObject("SELECT initial_labor_amount FROM project_process_template_item WHERE id=?", java.math.BigDecimal.class, first.getId()));
    }
    @Test void invalidPlanWritesNeitherTemplateNorItems() {
        cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO req = request();
        req.getItems().get(0).setPlanFinishDate(java.time.LocalDate.of(2026,9,22));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.createProcessTemplate(req));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM project_process_template WHERE tenant_id=991301", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM project_process_template_item WHERE tenant_id=991301", Integer.class));
    }
    private cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO request() {
        cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO req = new cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO();
        req.setTemplateCode("PH2-013-"+UUID.randomUUID()); req.setTemplateName("工序计划测试"); req.setEnabled(true);
        cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO.Item item = new cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO.Item();
        item.setProcessCode("TEST"); item.setProcessName("工序一"); item.setSortNo(1); item.setWeightPercent(new java.math.BigDecimal("100"));
        item.setInitialLaborAmount(new java.math.BigDecimal("300.00")); item.setTargetQty(new java.math.BigDecimal("10"));
        item.setPlanStartDate(java.time.LocalDate.of(2026,9,23)); item.setPlanFinishDate(java.time.LocalDate.of(2026,9,25));
        req.setItems(Collections.singletonList(item)); return req;
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession() { return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("repairInterceptors"); }
        @Bean DeptDataPermissionRule deptRule(PermissionCommonApi api) {
            DeptDataPermissionRule rule = new DeptDataPermissionRule(api);
            rule.addUserColumn("project_base", "owner_user_id"); rule.addDeptColumn("project_base", "owner_dept_id");
            rule.addUserColumn("project_process_task", "owner_user_id"); rule.addDeptColumn("project_process_task", "owner_dept_id"); return rule;
        }
        @Bean TenantLineInnerInterceptor repairInterceptors(MybatisPlusInterceptor interceptors, DataPermissionRuleHandler handler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors, tenant, 0);
            MyBatisUtils.addInterceptor(interceptors, new DataPermissionInterceptor(handler), 1); return tenant;
        }
    }
}
