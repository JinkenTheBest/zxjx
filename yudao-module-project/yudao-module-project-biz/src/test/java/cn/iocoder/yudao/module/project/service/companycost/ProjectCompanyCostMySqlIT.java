package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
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

@Import({ProjectCompanyCostServiceImpl.class, ProjectCompanyCostSourceAssembler.class, ProjectOperationLogServiceImpl.class, ProjectCompanyCostMySqlIT.Configuration.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13323/ph2_046_company?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "SELECT 1")
class ProjectCompanyCostMySqlIT extends BaseDbUnitTest {
    private static final long TENANT=994601L, USER=946L, PROJECT=99460101L, CUSTOMER=99460102L;
    @Resource private ProjectCompanyCostService service;
    @Resource private SqlSessionFactory sessions;
    @MockBean private AdminUserApi users;
    @SpyBean private ProjectOperationLogServiceImpl audit;
    private JdbcTemplate jdbc;
    @BeforeEach void setup() {
        jdbc=new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        cleanup(); context(TENANT, USER);
        when(users.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        jdbc.update("INSERT INTO project_customer(id,customer_name,customer_date,tenant_id) VALUES(?,'公司费用隔离客户','2026-01-01',?)", CUSTOMER,TENANT);
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,product_qty,tenant_id,total_cost_amount,customer_id) VALUES(?,'PH2-046','公司成本隔离项目','PROCESS','completed',?,1,?,37,?)",PROJECT,USER,TENANT,CUSTOMER);
    }
    @AfterEach void clear() { cleanup(); TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }
    private void cleanup() {
        if(jdbc==null) return;
        assertEquals("ph2_046_company", jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:Arrays.asList("project_operation_log","project_company_cost","project_cost_ledger","project_base","project_customer"))
            jdbc.update("DELETE FROM "+table+" WHERE tenant_id IN (?,?)",TENANT,TENANT+1);
    }
    @Test void pastDateCustomTypeCreatesCompanyOnlyAndAuditsWithoutProject() {
        List<Map<String,Object>> beforeProject=jdbc.queryForList("SELECT * FROM project_base WHERE id=?",PROJECT);
        List<Map<String,Object>> beforeCustomer=jdbc.queryForList("SELECT * FROM project_customer WHERE id=?",CUSTOMER);
        Long id=service.create(request("manual","100.25"),USER,7L); assertNotNull(id);
        ProjectCompanyCostRespVO detail=service.get(id);
        assertEquals(LocalDate.of(2020,1,1),detail.getOccurDate()); assertEquals("临时会务",detail.getCostType());
        assertEquals("MANUAL",detail.getSourceType()); money("100.25",detail.getAmount());
        assertNull(detail.getSourceId()); assertNull(detail.getSourceDocumentId()); assertEquals(USER,detail.getOperatorUserId());
        assertEquals(1,count("project_company_cost")); assertEquals(0,count("project_cost_ledger"));
        assertEquals(beforeProject,jdbc.queryForList("SELECT * FROM project_base WHERE id=?",PROJECT));
        assertEquals(beforeCustomer,jdbc.queryForList("SELECT * FROM project_customer WHERE id=?",CUSTOMER));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? AND project_id IS NULL AND biz_id=? AND object_code='project_company_cost'",Integer.class,TENANT,id));
    }
    @Test void repeatedRequestIsIdempotentChangedPayloadRejectedButDifferentKeyAllowed() {
        Long id=service.create(request("retry","100"),USER,null); assertNotNull(id);
        assertEquals(id,service.create(request("retry","100.00"),USER,null));
        assertThrows(ServiceException.class,()->service.create(request("retry","101"),USER,null));
        ProjectCompanyCostCreateReqVO changed=request("retry","100"); changed.setPurpose("变更用途");
        assertThrows(ServiceException.class,()->service.create(changed,USER,null));
        Long second=service.create(request("other-key","100"),USER,null); assertNotEquals(id,second);
        assertEquals(2,count("project_company_cost")); assertEquals(2,count("project_operation_log"));
    }
    @Test void concurrentRetryWaitsForWinnerAndCreatesOneAudit() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch start=new CountDownLatch(1);
        Callable<Long> call=()->{context(TENANT,USER);try {start.await(10,TimeUnit.SECONDS);return service.create(request("concurrent","7.30"),USER,null);}
            finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}};
        try {
            Future<Long> a=pool.submit(call),b=pool.submit(call);start.countDown();
            Long id=a.get(30,TimeUnit.SECONDS);assertNotNull(id);assertEquals(id,b.get(30,TimeUnit.SECONDS));
            Future<Long> c=pool.submit(call),d=pool.submit(call);
            assertEquals(id,c.get(30,TimeUnit.SECONDS));assertEquals(id,d.get(30,TimeUnit.SECONDS));
        }
        finally{pool.shutdownNow();}
        assertEquals(1,count("project_company_cost"));assertEquals(1,count("project_operation_log"));
    }
    @Test void tenantIsolationAppliesToDetailPageSummaryAndRequestKey() {
        Long own=service.create(request("same-key","10"),USER,null); assertNotNull(own);
        context(TENANT+1,USER);
        assertThrows(ServiceException.class,()->service.get(own));
        assertEquals(0L,service.page(new ProjectCompanyCostPageReqVO()).getTotal());
        money("0",service.summary(new ProjectCompanyCostPageReqVO()).getTotalAmount());
        Long other=service.create(request("same-key","20"),USER,null);assertNotEquals(own,other);
        money("20",service.summary(new ProjectCompanyCostPageReqVO()).getTotalAmount());
        context(TENANT,USER+1);
        assertEquals(own,service.get(own).getId()); // 公司权限可查看同租户他人登记，不增加本人规则。
        service.create(request("same-key","30"),USER+1,null);
        money("40",service.summary(new ProjectCompanyCostPageReqVO()).getTotalAmount());
    }
    @Test void auditFailureRollsBackCompanyRecordAndAllowsRetry() {
        doThrow(new IllegalStateException("测试注入：审计不可用")).when(audit).createOperationLog(any());
        ServiceException failure=assertThrows(ServiceException.class,()->service.create(request("audit-fail","100"),USER,null));
        assertTrue(failure.getMessage().startsWith("公司成本提交失败"));
        assertEquals(0,count("project_company_cost")); assertEquals(0,count("project_operation_log")); assertEquals(0,count("project_cost_ledger"));
        reset(audit); assertNotNull(service.create(request("audit-fail","100"),USER,null));
    }
    @Test void filtersAndSummaryUseSameScopeWithoutPagination() {
        service.create(request("a","10"),USER,null);
        ProjectCompanyCostCreateReqVO b=request("b","20"); b.setCostType("水电"); b.setOccurDate(LocalDate.of(2020,2,1)); service.create(b,USER,null);
        service.create(request("c","30"),USER,null);
        ProjectCompanyCostPageReqVO query=new ProjectCompanyCostPageReqVO(); query.setPageSize(1);
        assertEquals(3L,service.page(query).getTotal()); assertEquals(1,service.page(query).getList().size());
        money("60",service.summary(query).getTotalAmount()); assertEquals(3L,service.summary(query).getTotalCount());
        query.setCostType("临时会务"); assertEquals(2L,service.page(query).getTotal()); money("40",service.summary(query).getTotalAmount());
        query.setCostType(null); query.setStartDate(LocalDate.of(2020,2,1)); query.setEndDate(LocalDate.of(2020,2,1));
        assertEquals(1L,service.page(query).getTotal()); money("20",service.summary(query).getTotalAmount());
        query.setSourceType("MATERIAL_REQUISITION");assertEquals(0L,service.page(query).getTotal());money("0",service.summary(query).getTotalAmount());
        query.setSourceType("MONTHLY_EXPENSE"); assertEquals(0L,service.summary(query).getTotalCount());
        query.setSourceType("MANUAL"); money("20",service.summary(query).getTotalAmount());
    }
    @Test void invalidInputAndQueryFailWithoutWriting() {
        ProjectCompanyCostCreateReqVO req=request("bad","-1");
        assertThrows(ServiceException.class,()->service.create(req,USER,null));
        assertThrows(ServiceException.class,()->service.create(request("bad-user","1"),null,null));
        ProjectCompanyCostPageReqVO query=new ProjectCompanyCostPageReqVO(); query.setSourceType("unknown");
        assertThrows(ServiceException.class,()->service.page(query));assertThrows(ServiceException.class,()->service.summary(query));
        query.setSourceType(null);query.setStartDate(LocalDate.of(2021,1,1));query.setEndDate(LocalDate.of(2020,1,1));
        assertThrows(ServiceException.class,()->service.page(query));assertThrows(ServiceException.class,()->service.summary(query));
        assertEquals(0,count("project_company_cost"));
    }
    private ProjectCompanyCostCreateReqVO request(String key,String amount) {
        ProjectCompanyCostCreateReqVO req=new ProjectCompanyCostCreateReqVO();req.setRequestId(key);req.setOccurDate(LocalDate.of(2020,1,1));
        req.setCostType("临时会务");req.setAmount(new BigDecimal(amount));return req;
    }
    private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=?",Integer.class,TENANT);}
    private void money(String expected,BigDecimal actual){assertEquals(0,new BigDecimal(expected).compareTo(actual));}
    private void context(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));}
    @TestConfiguration(proxyBeanMethods=false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession(){return factory->factory.getBeanDefinition("sqlSessionFactory").setDependsOn("companyInterceptors");}
        @Bean TenantLineInnerInterceptor companyInterceptors(MybatisPlusInterceptor interceptors){
            TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors,tenant,0);return tenant;
        }
    }
}
