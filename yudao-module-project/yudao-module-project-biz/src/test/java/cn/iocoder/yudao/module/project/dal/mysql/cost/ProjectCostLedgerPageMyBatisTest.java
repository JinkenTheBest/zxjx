package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionAnnotationInterceptor;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerServiceImpl;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectCostLedgerPageMyBatisTest {

    private JdbcTemplate jdbc;
    private ProjectCostLedgerServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        TenantContextHolder.setTenantId(1L);
        LoginUser user = new LoginUser().setId(77L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));

        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:cost_ledger_page_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);
        createFacts();

        PermissionCommonApi permissions = mock(PermissionCommonApi.class);
        when(permissions.getDeptDataPermission(77L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(10L)).setSelf(false));
        DeptDataPermissionRule applicantScope = new DeptDataPermissionRule(permissions);
        new ProjectDataPermissionConfiguration().projectDeptDataPermissionRuleCustomizer().customize(applicantScope);

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.addMapper(ProjectCostLedgerMapper.class);
        configuration.addMapper(ProjectCostApplyMapper.class);
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new DataPermissionInterceptor(new DataPermissionRuleHandler(
                new DataPermissionRuleFactoryImpl(Arrays.asList(applicantScope, new ProjectResourceDataPermissionRule(permissions))))));
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        plugins.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setConfiguration(configuration);
        factory.setPlugins(plugins);

        ProjectCostLedgerServiceImpl target = new ProjectCostLedgerServiceImpl();
        ReflectionTestUtils.setField(target, "projectCostLedgerMapper",
                new SqlSessionTemplate(factory.getObject()).getMapper(ProjectCostLedgerMapper.class));
        ProxyFactory proxy = new ProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(new DataPermissionAnnotationInterceptor());
        service = (ProjectCostLedgerServiceImpl) proxy.getProxy();
    }

    @AfterEach
    void clear() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
        if (jdbc != null) {
            jdbc.execute("DROP ALL OBJECTS");
        }
    }

    @Test
    void confirmedFeeRowsAndOtherCostsPageInsideExistingProjectScope() {
        ProjectCostLedgerPageReqVO query = new ProjectCostLedgerPageReqVO();
        query.setPageSize(1);
        assertPage(query, 2L, 31L);
        query.setPageNo(2);
        assertPage(query, 2L, 24L);
        query.setPageNo(3);
        assertPage(query, 2L);

        query.setPageNo(1);
        query.setSourceType("cost_apply");
        assertPage(query, 1L, 24L);
    }

    @Test
    void explicitFeeSourceLookupKeepsHistoryUnderTheSameProjectAndTenantScope() {
        ProjectCostLedgerPageReqVO query = new ProjectCostLedgerPageReqVO();
        query.setSourceType("cost_apply");
        query.setSourceId(202L);
        assertPage(query, 1L, 30L);
        query.setSourceId(206L);
        assertPage(query, 0L);
        query.setSourceId(207L);
        assertPage(query, 0L);
    }

    private void assertPage(ProjectCostLedgerPageReqVO query, long total, Long... ids) {
        PageResult<ProjectCostLedgerDO> page = service.getCostLedgerPage(query);
        assertEquals(total, page.getTotal());
        assertEquals(Arrays.asList(ids),
                page.getList().stream().map(ProjectCostLedgerDO::getId).collect(Collectors.toList()));
    }

    private void createFacts() {
        jdbc.execute("CREATE TABLE project_base(id BIGINT PRIMARY KEY, owner_user_id BIGINT, owner_dept_id BIGINT,"
                + "tenant_id BIGINT, deleted BIT DEFAULT 0)");
        jdbc.update("INSERT INTO project_base VALUES(101,77,10,1,0),(102,88,20,1,0),(103,77,10,2,0)");
        jdbc.execute("CREATE TABLE project_cost_apply(id BIGINT PRIMARY KEY, project_id BIGINT, approval_status VARCHAR(32),"
                + "applicant_user_id BIGINT, applicant_dept_id BIGINT, tenant_id BIGINT, deleted BIT DEFAULT 0)");
        jdbc.update("INSERT INTO project_cost_apply VALUES "
                + "(201,101,'confirmed',88,20,1,0),(202,101,'superseded',88,20,1,0),"
                + "(203,101,'processing',88,20,1,0),(204,101,'rejected',88,20,1,0),"
                + "(205,101,'withdrawn',88,20,1,0),(206,102,'confirmed',88,20,1,0),"
                + "(207,103,'confirmed',88,20,2,0),(208,101,'confirmed',88,20,1,1),"
                + "(209,101,'confirmed',88,20,2,0),(210,102,'confirmed',88,20,1,0)");
        jdbc.execute("CREATE TABLE project_cost_ledger (id BIGINT PRIMARY KEY, project_id BIGINT, source_type VARCHAR(64),"
                + "source_id BIGINT, source_document_id BIGINT, person_id BIGINT, cost_type VARCHAR(64),"
                + "amount DECIMAL(24,8), work_hours DECIMAL(10,2), occur_date DATE, remark VARCHAR(255),"
                + "idempotency_key VARCHAR(64), reverse_flag BIT, reverse_source_id BIGINT,"
                + "creator VARCHAR(64), updater VARCHAR(64), create_time TIMESTAMP, update_time TIMESTAMP,"
                + "tenant_id BIGINT, deleted BIT DEFAULT 0)");
        insertLedger(24, 101, "cost_apply", 201, 1);
        insertLedger(30, 101, "cost_apply", 202, 1);
        insertLedger(29, 101, "cost_apply", 203, 1);
        insertLedger(28, 101, "cost_apply", 204, 1);
        insertLedger(27, 101, "cost_apply", 205, 1);
        insertLedger(26, 101, "cost_apply", 999, 1);
        insertLedger(25, 101, "cost_apply", 208, 1);
        insertLedger(34, 101, "cost_apply", 209, 1);
        insertLedger(35, 101, "cost_apply", 210, 1);
        insertLedger(33, 102, "cost_apply", 206, 1);
        insertLedger(32, 103, "cost_apply", 207, 2);
        insertLedger(31, 101, "freight_allocation", 1, 1);
    }

    private void insertLedger(long id, long project, String type, long sourceId, long tenant) {
        jdbc.update("INSERT INTO project_cost_ledger(id,project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id)"
                + " VALUES(?,?,?,?,?,100,DATE '2026-11-21',?)", id, project, type, sourceId, "test", tenant);
    }
}
