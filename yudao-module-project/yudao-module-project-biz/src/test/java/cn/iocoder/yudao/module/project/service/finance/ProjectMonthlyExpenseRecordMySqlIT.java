package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.project.service.companycost.ProjectMonthlyExpenseCompanyCostService;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({ProjectMonthlyExpenseService.class, ProjectMonthlyExpenseQueryService.class, ProjectMonthlyExpensePreviewService.class,
        ProjectMonthlyExpenseLockService.class, ProjectOperationLogServiceImpl.class,
        ProjectMonthlyExpenseResultService.class, ProjectMonthlyExpenseAllocationService.class,
        ProjectMonthlyLaborBasisService.class, ProjectMonthlyExpenseAllocationCalculator.class,
        ProjectMonthlyExpenseCompanyCostService.class, ProjectCostLedgerPostingServiceImpl.class,
        ProjectCostRevisionServiceImpl.class, ProjectStatsServiceImpl.class,
        ProjectMonthlyExpenseRecordMySqlIT.Configuration.class})
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13332/ph2_041_monthly_expense?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements="SELECT 1")
class ProjectMonthlyExpenseRecordMySqlIT extends BaseDbUnitTest {
    private static final long TENANT=994101L, USER=941L;
    @Resource private ProjectMonthlyExpenseService service;
    @Resource private ProjectMonthlyExpenseQueryService query;
    @Resource private SqlSessionFactory sessions;
    @Resource private PlatformTransactionManager transactionManager;
    @MockBean private AdminUserApi users;
    @SpyBean private ProjectOperationLogServiceImpl audit;
    private JdbcTemplate jdbc;

    @BeforeEach void setup() {
        assertEquals("ph2-041-monthly-expense-mysql",System.getenv("PH2_041_CONTAINER"),"必须由精确容器门禁脚本运行");
        jdbc=new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        cleanup(); context(TENANT,USER);
        when(users.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
    }
    @AfterEach void clear() {cleanup();TenantContextHolder.clear();SecurityContextHolder.clearContext();}
    private void cleanup() {
        if(jdbc==null)return;
        assertEquals("ph2_041_monthly_expense",jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:Arrays.asList("project_monthly_expense_command","project_operation_log",
                "project_monthly_expense","project_monthly_expense_group","project_monthly_expense_month_guard"))
            jdbc.update("DELETE FROM "+table+" WHERE tenant_id IN (?,?)",TENANT,TENANT+1);
    }

    @Test void sameMonthAllowsMultiplePendingRecordsWithoutAnyConfirmedAggregate() {
        Long a=service.create(create("a","1000"),USER,7L);
        Long b=service.create(create("b","500"),USER,7L);
        assertNotEquals(a,b);
        ProjectMonthlyExpenseDetailRespVO detail=query.get(a);
        assertEquals("1000.00",detail.getRecord().getTotalAmount());
        assertEquals("pending",detail.getRecord().getStatus());
        assertEquals("0.00",detail.getRecord().getMonthlyTotalAmount());
        assertEquals("0",detail.getRecord().getAllocationVersion());assertNull(detail.getMonthly());
        assertEquals(detail.getRecord().getGroupId(),query.get(b).getRecord().getGroupId());
        assertEquals(2,count("project_monthly_expense"));assertEquals(1,count("project_monthly_expense_group"));
        assertEquals(2,count("project_monthly_expense_command"));assertEquals(2,count("project_operation_log"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? AND project_id IS NOT NULL",Integer.class,TENANT));
    }
    @Test void retriesUseOriginalPayloadAndNeverRestoreAmountAfterLaterUpdate() {
        Long id=service.create(create("create","100"),USER,null);
        assertEquals(id,service.create(create("create","100.00"),USER,null));
        service.update(update(id,"100","120","u1"),USER,null);
        service.update(update(id,"120","130","u2"),USER,null);
        assertEquals(id,service.create(create("create","100"),USER,null));
        service.update(update(id,"100","120","u1"),USER,null);
        assertEquals("130.00",query.get(id).getRecord().getTotalAmount());
        assertEquals(1,count("project_monthly_expense"));assertEquals(3,count("project_operation_log"));
        assertEquals(3,count("project_monthly_expense_command"));
    }
    @Test void updateChangesOnlySelectedRecordAndRejectsStaleOrReusedPayload() {
        Long a=service.create(create("a","1000"),USER,null),b=service.create(create("b","500"),USER,null);
        service.update(update(a,"1000","1200","u1"),USER,null);
        assertEquals("1200.00",query.get(a).getRecord().getTotalAmount());
        assertEquals("500.00",query.get(b).getRecord().getTotalAmount());
        ServiceException stale=assertThrows(ServiceException.class,()->service.update(update(a,"1000","1400","u2"),USER,null));
        assertTrue(stale.getMessage().contains("已被修改"));
        assertThrows(ServiceException.class,()->service.update(update(a,"1000","1400","u1"),USER,null));
        assertThrows(ServiceException.class,()->service.update(update(b,"500","1200","u1"),USER,null));
        assertEquals(3,count("project_operation_log"));assertEquals(3,count("project_monthly_expense_command"));
    }
    @Test void sameRequestCannotChangeMonthTypeOrAmountAndDoesNotLeaveNewGroup() {
        service.create(create("retry","10"),USER,null);
        assertThrows(ServiceException.class,()->service.create(create("retry","11"),USER,null));
        ProjectMonthlyExpenseCreateReqVO month=create("retry","10");month.setExpenseMonth("2026-11");
        assertThrows(ServiceException.class,()->service.create(month,USER,null));
        ProjectMonthlyExpenseCreateReqVO type=create("retry","10");type.setExpenseType("social_insurance");
        assertThrows(ServiceException.class,()->service.create(type,USER,null));
        assertEquals(1,count("project_monthly_expense"));assertEquals(1,count("project_monthly_expense_group"));
        assertEquals(1,count("project_operation_log"));
    }
    @Test void tenantIsolationAppliesToRecordsHistoryUpdatesAndRequestKeys() {
        Long own=service.create(create("key","10"),USER,null);
        Long group=Long.valueOf(query.get(own).getRecord().getGroupId());
        context(TENANT+1,USER);
        assertThrows(ServiceException.class,()->query.get(own));
        assertThrows(ServiceException.class,()->query.history(group,new PageParam()));
        assertThrows(ServiceException.class,()->service.update(update(own,"10","11","u"),USER,null));
        assertEquals(0L,query.page(new ProjectMonthlyExpensePageReqVO()).getTotal());
        Long other=service.create(create("key","20"),USER,null);assertNotEquals(own,other);
        context(TENANT,USER+1);assertEquals(own.toString(),query.get(own).getRecord().getId());
        assertEquals(1L,query.page(new ProjectMonthlyExpensePageReqVO()).getTotal());
    }
    @Test void filtersUseMonthTypeAndStatusWithoutExposingOtherGroups() {
        service.create(create("a","10"),USER,null);
        ProjectMonthlyExpenseCreateReqVO b=create("b","20");b.setExpenseType("social_insurance");service.create(b,USER,null);
        ProjectMonthlyExpenseCreateReqVO c=create("c","30");c.setExpenseMonth("2026-11");service.create(c,USER,null);
        ProjectMonthlyExpensePageReqVO req=new ProjectMonthlyExpensePageReqVO();req.setPageSize(1);
        assertEquals(3L,query.page(req).getTotal());assertEquals(1,query.page(req).getList().size());
        req.setExpenseMonth("2026-10");assertEquals(2L,query.page(req).getTotal());
        req.setExpenseType("manufacturing");assertEquals(1L,query.page(req).getTotal());
        req.setStatus("confirmed");assertEquals(0L,query.page(req).getTotal());
        req.setStatus("bad");assertThrows(ServiceException.class,()->query.page(req));
    }
    @Test void auditFailureRollsBackCreationAndPendingUpdate() {
        doThrow(new IllegalStateException("测试注入审计失败")).when(audit).createOperationLog(any());
        ServiceException failure=assertThrows(ServiceException.class,()->service.create(create("fail","100"),USER,null));
        assertTrue(failure.getMessage().startsWith("月度费用录入失败"));
        assertEquals(0,count("project_monthly_expense"));assertEquals(0,count("project_monthly_expense_group"));
        assertEquals(0,count("project_monthly_expense_command"));assertEquals(0,count("project_operation_log"));
        reset(audit);Long id=service.create(create("fail","100"),USER,null);
        doThrow(new IllegalStateException("测试注入审计失败")).when(audit).createOperationLog(any());
        assertThrows(ServiceException.class,()->service.update(update(id,"100","200","update-fail"),USER,null));
        assertEquals("100.00",query.get(id).getRecord().getTotalAmount());assertEquals(1,count("project_operation_log"));
        reset(audit);service.update(update(id,"100","200","update-fail"),USER,null);
        assertEquals("200.00",query.get(id).getRecord().getTotalAmount());
    }
    @Test void historyContainsExactBeforeAfterAndOnlyTheAuthorizedMonthlyObject() {
        Long id=service.create(create("a","9999999999999999.99"),USER,null);
        service.update(update(id,"9999999999999999.99","0","u"),USER,null);
        Long group=Long.valueOf(query.get(id).getRecord().getGroupId());
        jdbc.update("INSERT INTO project_operation_log(object_code,biz_id,project_id,action_type,action_name,operator_user_id,operate_time,tenant_id) VALUES('project_other',?,9,'test','其他对象',?,NOW(),?)",group,USER,TENANT);
        List<ProjectMonthlyExpenseHistoryRespVO> history=query.history(group,new PageParam()).getList();
        assertEquals(2,history.size());ProjectMonthlyExpenseHistoryRespVO change=history.get(0);
        assertEquals("monthly_expense_update",change.getActionType());assertEquals("修改月度费用",change.getActionName());
        assertEquals(id.toString(),change.getRecordId());
        Map<?,?> before=(Map<?,?>)change.getBeforeSnapshot().get("record");
        Map<?,?> after=(Map<?,?>)change.getAfterSnapshot().get("record");
        assertEquals("9999999999999999.99",before.get("totalAmount"));assertEquals("0.00",after.get("totalAmount"));
        assertNull(change.getAfterSnapshot().get("monthly"));
    }
    @Test void concurrentSameRequestPersistsExactlyOneRecordAndAudit() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        Callable<Long> call=()->{context(TENANT,USER);try{assertTrue(start.await(10,TimeUnit.SECONDS));return service.create(create("concurrent","7.30"),USER,null);}
            finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}};
        try{Future<Long>a=pool.submit(call),b=pool.submit(call);start.countDown();assertEquals(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));}
        finally{pool.shutdownNow();}
        assertEquals(1,count("project_monthly_expense"));assertEquals(1,count("project_operation_log"));assertEquals(1,count("project_monthly_expense_command"));
    }
    @Test void competingUpdatesRejectLoserInsteadOfLosingAnAcceptedChange() throws Exception {
        Long id=service.create(create("a","100"),USER,null);
        ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        java.util.function.Function<String,Callable<Boolean>> action=amount->()->{context(TENANT,USER);try{
            assertTrue(start.await(10,TimeUnit.SECONDS));service.update(update(id,"100",amount,"u"+amount),USER,null);return true;
        }catch(ServiceException expected){assertTrue(expected.getMessage().contains("已被修改"));return false;}
        finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}};
        try{Future<Boolean>a=pool.submit(action.apply("120")),b=pool.submit(action.apply("130"));start.countDown();
            assertNotEquals(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));}
        finally{pool.shutdownNow();}
        assertTrue(Arrays.asList("120.00","130.00").contains(query.get(id).getRecord().getTotalAmount()));
        assertEquals(2,count("project_operation_log"));assertEquals(2,count("project_monthly_expense_command"));
    }
    @Test void joinsWithRepeatableReadAreExplicitlyRejectedBeforeWriting() {
        TransactionTemplate outer=new TransactionTemplate(transactionManager);
        outer.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        ServiceException error=assertThrows(ServiceException.class,()->outer.execute(status->service.create(create("rr","10"),USER,null)));
        assertTrue(error.getMessage().contains("事务隔离"));assertEquals(0,count("project_monthly_expense"));
    }
    @Test void confirmedFixtureCannotBeEditedWithoutRealAllocation() {
        Long id=service.create(create("a","10"),USER,null);
        // 仅模拟未来B阶段已确认状态；此测试不构成真实确认/分摊证据。
        jdbc.update("UPDATE project_monthly_expense SET status='confirmed' WHERE id=? AND tenant_id=?",id,TENANT);
        ServiceException error=assertThrows(ServiceException.class,()->service.update(update(id,"10","20","u"),USER,null));
        assertTrue(error.getMessage().contains("已确认"));assertEquals(1,count("project_operation_log"));
        assertEquals(new BigDecimal("10.00"),jdbc.queryForObject("SELECT total_amount FROM project_monthly_expense WHERE id=?",BigDecimal.class,id));
    }
    @Test void invalidInputFailsLoudWithoutPartialDataAndZeroIsAllowed() {
        for(String value:Arrays.asList("-1","1.001","10000000000000000"))
            assertThrows(ServiceException.class,()->service.create(create("bad",value),USER,null));
        ProjectMonthlyExpenseCreateReqVO month=create("bad","1");month.setExpenseMonth("2026-13");
        assertThrows(ServiceException.class,()->service.create(month,USER,null));
        ProjectMonthlyExpenseCreateReqVO type=create("bad","1");type.setExpenseType("MANUAL");
        assertThrows(ServiceException.class,()->service.create(type,USER,null));
        assertThrows(ServiceException.class,()->service.create(create("","1"),USER,null));
        assertThrows(ServiceException.class,()->service.create(create("bad-user","1"),null,null));
        assertEquals(0,count("project_monthly_expense"));
        Long id=service.create(create("zero","0"),USER,null);assertEquals("0.00",query.get(id).getRecord().getTotalAmount());
    }
    private ProjectMonthlyExpenseCreateReqVO create(String key,String amount){ProjectMonthlyExpenseCreateReqVO r=new ProjectMonthlyExpenseCreateReqVO();
        r.setExpenseMonth("2026-10");r.setExpenseType("manufacturing");r.setTotalAmount(new BigDecimal(amount));r.setRequestId(key);return r;}
    private ProjectMonthlyExpenseUpdateReqVO update(Long id,String old,String amount,String key){ProjectMonthlyExpenseUpdateReqVO r=new ProjectMonthlyExpenseUpdateReqVO();
        r.setId(id);r.setExpectedTotalAmount(new BigDecimal(old));r.setTotalAmount(new BigDecimal(amount));r.setRequestId(key);return r;}
    private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=?",Integer.class,TENANT);}
    private void context(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));}
    @TestConfiguration(proxyBeanMethods=false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession(){return factory->factory.getBeanDefinition("sqlSessionFactory").setDependsOn("monthlyExpenseInterceptors");}
        @Bean TenantLineInnerInterceptor monthlyExpenseInterceptors(MybatisPlusInterceptor interceptors){
            TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors,tenant,0);return tenant;}
    }
}
