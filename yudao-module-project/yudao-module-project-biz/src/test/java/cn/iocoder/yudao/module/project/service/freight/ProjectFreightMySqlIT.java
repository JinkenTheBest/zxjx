package cn.iocoder.yudao.module.project.service.freight;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.*;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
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
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({ProjectFreightServiceImpl.class, ProjectCostLedgerPostingServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
        YudaoDataPermissionAutoConfiguration.class, ProjectFreightMySqlIT.Configuration.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13322/ph2_049_freight?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "SELECT 1")
class ProjectFreightMySqlIT extends BaseDbUnitTest {
    private static final long TENANT=994901L, A=99490101L, B=99490102L, USER=949L;
    @Resource private ProjectFreightService service;
    @Resource private SqlSessionFactory sessions;
    @MockBean private PermissionCommonApi permissionApi;
    @MockBean private AdminUserApi adminUserApi;
    @SpyBean private ProjectStatsServiceImpl stats;
    @SpyBean private ProjectOperationLogServiceImpl audit;
    private JdbcTemplate jdbc;
    @BeforeEach void setup() {
        jdbc=new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_049_freight",jdbc.queryForObject("SELECT DATABASE()",String.class));
        cleanup();
        context(TENANT,USER);
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        when(adminUserApi.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        seed(A, USER, "completed"); seed(B, USER, "producing");
    }
    @AfterEach void clear() {
        cleanup(); TenantContextHolder.clear(); SecurityContextHolder.clearContext();
    }
    private void cleanup() {
        if(jdbc==null) return;
        assertEquals("ph2_049_freight",jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:Arrays.asList("project_operation_log","project_cost_ledger","project_freight_allocation","project_freight","project_base"))
            jdbc.update("DELETE FROM "+table+" WHERE tenant_id=?",TENANT);
    }
    @Test void multiProjectIncludingCompletedPostsExactCostsAndReadOnlySource() {
        Long id=service.create(request("direct","40","60"),USER,null);
        assertNotNull(id); assertEquals(1,count("project_freight")); assertEquals(2,count("project_cost_ledger"));
        money("40",cost(A)); money("60",cost(B));
        ProjectFreightRespVO detail=service.get(id);
        assertEquals(LocalDate.of(2026,9,1),detail.getOccurDate());
        assertEquals(2,detail.getAllocations().size()); money("100",detail.getTotalAmount());
        assertEquals(2,count("project_operation_log"));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_ledger WHERE tenant_id=? AND source_type='freight_allocation' AND source_document_id=?",Integer.class,TENANT,id));
        assertEquals(1L,service.page(new ProjectFreightPageReqVO()).getTotal());
    }
    @Test void mismatchProducesNoFactOrCostAndMissingAttachmentIsAccepted() {
        assertThrows(ServiceException.class,()->service.create(request("bad","40","50"),USER,null));
        assertEquals(0,count("project_freight")); assertEquals(0,count("project_cost_ledger"));
        ProjectFreightCreateReqVO req=request("missing","40","60"); req.setAttachmentUrls(null);
        Long id=service.create(req,USER,null);
        assertNotNull(id); assertEquals(1,count("project_freight")); assertEquals(2,count("project_cost_ledger"));
        assertEquals(Collections.emptyList(),service.get(id).getAttachmentUrls());
        req.setAttachmentUrls(Collections.emptyList());
        assertEquals(id,service.create(req,USER,null));
        assertEquals(1,count("project_freight")); assertEquals(2,count("project_cost_ledger"));
        money("40",cost(A)); money("60",cost(B));
    }
    @Test void repeatedPayloadCreatesOnceAndChangedPayloadIsRejected() {
        Long id=service.create(request("retry","40","60"),USER,null);
        assertEquals(id,service.create(request("retry","40.00","60.00"),USER,null));
        assertThrows(ServiceException.class,()->service.create(request("retry","30","70"),USER,null));
        assertEquals(1,count("project_freight")); assertEquals(2,count("project_cost_ledger")); money("40",cost(A));
    }
    @Test void concurrentRetryAndOppositeInputOrderCreateOnlyOneDocument() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch start=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger sequence = new java.util.concurrent.atomic.AtomicInteger();
        Callable<Long> call=()->{context(TENANT,USER); try {
            ProjectFreightCreateReqVO req = request("parallel","40","60");
            if (sequence.incrementAndGet() == 2) Collections.reverse(req.getAllocations());
            start.await(10,TimeUnit.SECONDS); return service.create(req,USER,null);}
            finally {TenantContextHolder.clear(); SecurityContextHolder.clearContext();}};
        try {Future<Long> a=pool.submit(call),b=pool.submit(call); start.countDown(); assertEquals(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));}
        finally {pool.shutdownNow();}
        assertEquals(1,count("project_freight")); assertEquals(2,count("project_cost_ledger"));
    }
    @Test void hiddenProjectRejectsWholeSubmissionAndHidesWholeDocument() {
        Long id=service.create(request("visible","40","60"),USER,null);
        jdbc.update("UPDATE project_base SET owner_user_id=? WHERE id=?",USER+1,B);
        assertThrows(ServiceException.class,()->service.create(request("hidden","40","60"),USER,null));
        assertThrows(ServiceException.class,()->service.get(id));
        assertEquals(0L,service.page(new ProjectFreightPageReqVO()).getTotal());
        assertEquals(1,count("project_freight")); money("40",cost(A));
        context(TENANT+1,USER);
        assertThrows(ServiceException.class,()->service.get(id));
        assertThrows(ServiceException.class,()->service.create(request("foreign","40","60"),USER,null));
        assertEquals(0L,service.page(new ProjectFreightPageReqVO()).getTotal());
    }
    @Test void secondProjectStatisticsFailureRollsBackBothProjects() {
        doThrow(new IllegalStateException("测试注入：第二个项目汇总失败")).when(stats).recalculateProjectCost(B);
        assertThrows(ServiceException.class,()->service.create(request("stats-fail","40","60"),USER,null));
        assertEquals(0,count("project_freight")); assertEquals(0,count("project_freight_allocation"));
        assertEquals(0,count("project_cost_ledger")); assertEquals(0,count("project_operation_log"));
        money("0",cost(A)); money("0",cost(B));
    }
    @Test void auditFailureRollsBackBothCosts() {
        doThrow(new IllegalStateException("测试注入：运费审计失败")).when(audit).createOperationLog(any());
        assertThrows(ServiceException.class,()->service.create(request("audit-fail","40","60"),USER,null));
        assertEquals(0,count("project_freight")); assertEquals(0,count("project_cost_ledger"));
        money("0",cost(A)); money("0",cost(B));
    }
    @Test void pageFiltersByProjectDirectionAndDate() {
        service.create(request("filter","40","60"),USER,null);
        ProjectFreightPageReqVO query=new ProjectFreightPageReqVO(); query.setProjectId(A);
        assertEquals(1L,service.page(query).getTotal());
        query.setDirection("OUTBOUND"); assertEquals(0L,service.page(query).getTotal());
        query.setDirection(null); query.setStartDate(LocalDate.of(2026,9,2)); assertEquals(0L,service.page(query).getTotal());
    }
    private ProjectFreightCreateReqVO request(String key,String first,String second) {
        ProjectFreightCreateReqVO req=new ProjectFreightCreateReqVO();
        req.setRequestId(key); req.setOccurDate(LocalDate.of(2026,9,1)); req.setDirection("INBOUND");
        req.setTotalAmount(new BigDecimal("100")); req.setAttachmentUrls(Arrays.asList("/file/freight.pdf"));
        ProjectFreightCreateReqVO.Allocation a=new ProjectFreightCreateReqVO.Allocation(); a.setProjectId(A); a.setAllocatedAmount(new BigDecimal(first));
        ProjectFreightCreateReqVO.Allocation b=new ProjectFreightCreateReqVO.Allocation(); b.setProjectId(B); b.setAllocatedAmount(new BigDecimal(second));
        req.setAllocations(Arrays.asList(b,a)); return req;
    }
    private void seed(long id,long owner,String status) {
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,product_qty,tenant_id) VALUES(?,?,'运费测试','PROCESS',?,?,10,?)",id,"PH2-049-"+id,status,owner,TENANT);
    }
    private int count(String table) {return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=?",Integer.class,TENANT);}
    private BigDecimal cost(long id) {return jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?",BigDecimal.class,id);}
    private void money(String expected,BigDecimal actual) {assertEquals(0,new BigDecimal(expected).compareTo(actual));}
    private void context(long tenant,long user) {
        TenantContextHolder.setTenantId(tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession() { return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("freightInterceptors"); }
        @Bean DeptDataPermissionRule deptRule(PermissionCommonApi api) {
            DeptDataPermissionRule rule = new DeptDataPermissionRule(api); rule.addUserColumn("project_base", "owner_user_id"); rule.addDeptColumn("project_base", "owner_dept_id"); return rule;
        }
        @Bean TenantLineInnerInterceptor freightInterceptors(MybatisPlusInterceptor interceptors, DataPermissionRuleHandler handler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors, tenant, 0); MyBatisUtils.addInterceptor(interceptors, new DataPermissionInterceptor(handler), 1); return tenant;
        }
    }
}
