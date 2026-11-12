package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.datapermission.config.*;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseDetailRespVO.MonthlyResult;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseDetailRespVO.Allocation;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.companycost.ProjectMonthlyExpenseCompanyCostService;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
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
import java.sql.Date;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cn.iocoder.yudao.module.project.service.process.*;
import cn.iocoder.yudao.module.project.service.labor.ProjectProcessLaborService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryServiceImpl;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import java.time.LocalDate;

/** PH2-044：真实制造入口触发月费；月锁、费用、派工历史、统计、审计均真实。 */
@Import({org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
        cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration.class,
        org.springframework.boot.autoconfigure.aop.AopAutoConfiguration.class,
        ProjectProcessTaskServiceImpl.class, ProjectProcessLaborService.class, ProjectDispatchHistoryServiceImpl.class,
        ProjectMonthlyExpenseService.class, ProjectMonthlyExpenseQueryService.class, ProjectMonthlyExpensePreviewService.class,
        ProjectMonthlyExpenseLockService.class, ProjectMonthlyExpenseAllocationService.class,
        ProjectMonthlyExpenseResultService.class, ProjectMonthlyExpenseCompanyCostService.class,
        ProjectMonthlyLaborBasisService.class, ProjectMonthlyExpenseAllocationCalculator.class,
        ProjectCostLedgerPostingServiceImpl.class, ProjectCostRevisionServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
        ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class,
        ProjectMonthlyExpenseManufacturingTriggerMySqlIT.Configuration.class})
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13332/ph2_041_monthly_expense?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements="SELECT 1")
class ProjectMonthlyExpenseManufacturingTriggerMySqlIT extends BaseDbUnitTest {
    private static final long TENANT=994401L, USER=944L, PROJECT=99440101L, TASK=99440111L, DEPT=944L;
    private static final YearMonth MONTH=YearMonth.now(java.time.ZoneId.of("Asia/Shanghai"));
    @Resource private ProjectMonthlyExpenseService service;
    @Resource private ProjectMonthlyExpenseQueryService query;
    @Resource private ProjectProcessTaskService process;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private SqlSessionFactory sessions;
    @Resource private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    @MockBean private AdminUserApi users;
    @MockBean private PermissionCommonApi permission;
    @MockBean private DeptApi depts;
    @MockBean private ProjectTechnicalPrepareService technical;
    @MockBean private ProjectLifecycleService lifecycle;
    @MockBean private ProjectProcessHandoverService handover;
    @MockBean private ProjectProcessProgressService progress;
    @MockBean private ProjectTemplateDispatchService templateDispatch;
    @MockBean private ProjectAcceptanceApplicationService acceptance;
    @SpyBean private ProjectOperationLogServiceImpl audit;
    @SpyBean private ProjectDispatchHistoryServiceImpl dispatchHistory;
    @Resource private cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper projects;
    private JdbcTemplate jdbc;
    private static final List<String> TABLES=Arrays.asList("project_cost_revision","project_cost_ledger",
        "project_monthly_expense_allocation","project_company_cost","project_monthly_expense_command",
        "project_operation_log","project_monthly_expense","project_monthly_expense_group","project_monthly_expense_month_guard",
        "project_process_labor","project_dispatch_history","project_process_handover_review","project_process_task",
        "project_rework_labor","project_rework_record","project_base");
    @BeforeEach void setup() {
        assertEquals("ph2-041-monthly-expense-mysql",System.getenv("PH2_041_CONTAINER"));
        jdbc=new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        cleanup();context(TENANT,USER);
        com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(objectMapper);
        when(permission.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        when(users.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
    }
    @AfterEach void clear(){cleanup();TenantContextHolder.clear();SecurityContextHolder.clearContext();}
    private void cleanup(){if(jdbc==null)return;
        assertEquals("ph2_041_monthly_expense",jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:TABLES)jdbc.update("DELETE FROM "+table+" WHERE tenant_id IN (?,?)",TENANT,TENANT+1);
    }
    @Test void firstStartPostsFactsBeforeAutomaticallyMovingConfirmedCompanyCostToProject() {
        project(PROJECT,USER);task(TASK,PROJECT,USER,"100");
        Long expense=expense("manufacturing","90",true);
        assertMoney("90",query.get(expense).getMonthly().getCompanyAmount());
        process.startProcessTask(TASK,USER);
        assertMoney("100",jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger WHERE tenant_id=? AND cost_type='labor'",BigDecimal.class,TENANT));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_process_labor WHERE tenant_id=? AND ledger_id IS NOT NULL AND occur_date=(SELECT DATE(start_time) FROM project_process_task WHERE id=99440111)",Integer.class,TENANT));
        MonthlyResult monthly=query.get(expense).getMonthly();
        assertMoney("90",monthly.getProjectAmount());assertMoney("0",monthly.getCompanyAmount());
        assertMoney("100",monthly.getTotalBasis());assertEquals("2",monthly.getVersion());
        assertMoney("190",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT));
    }
    @Test void pendingAdditionDoesNotAllocateUntilStartThenAssignAndSupplementUseOperationMonth() {
        project(PROJECT,USER);task(TASK,PROJECT,USER,"100");
        Long manufacturing=expense("manufacturing","90",true), social=expense("social_insurance","30",true);
        LocalDate future=MONTH.plusMonths(2).atDay(1);
        process.assignProcessTask(TASK,DEPT,USER,USER,"首次追加",new BigDecimal("25"),future,"pending-add");
        assertEquals(0,count("project_cost_ledger"));assertEquals("1",query.get(manufacturing).getMonthly().getVersion());
        process.startProcessTask(TASK,USER);
        assertMoney("125",query.get(manufacturing).getMonthly().getTotalBasis());
        assertMoney("90",query.get(manufacturing).getMonthly().getProjectAmount());
        assertMoney("30",query.get(social).getMonthly().getProjectAmount());
        process.assignProcessTask(TASK,DEPT,USER,USER,"开始后追加",new BigDecimal("25"),future,"started-add");
        process.supplementProcessTask(TASK,DEPT,USER+1,USER,"开始后增派",new BigDecimal("50"),future,"started-supplement");
        assertMoney("200",query.get(manufacturing).getMonthly().getTotalBasis());
        assertEquals("4",query.get(manufacturing).getMonthly().getVersion());
        assertEquals("4",query.get(social).getMonthly().getVersion());
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM project_process_labor WHERE tenant_id=? AND occur_date>=? AND occur_date<?",Integer.class,TENANT,Date.valueOf(MONTH.atDay(1)),Date.valueOf(MONTH.plusMonths(1).atDay(1))));
        List<List<Map<String,Object>>> before=state();
        process.assignProcessTask(TASK,DEPT,USER,USER,"开始后追加",new BigDecimal("25"),future,"started-add");
        process.supplementProcessTask(TASK,DEPT,USER+1,USER,"开始后增派",new BigDecimal("50"),future,"started-supplement");
        assertEquals(before,state(),"完整请求重试不能再次写派工、工费、月费版本或历史");
        assertMoney("320",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT));
    }
    @Test void unconfirmedMonthStillAllowsNormalShortDispatchStartAndAdditionalLabor() {
        project(PROJECT,USER);task(TASK,PROJECT,USER,"100");Long pending=expense("manufacturing","90",false);
        ProjectDispatchHistoryServiceImpl target=org.springframework.test.util.AopTestUtils.getUltimateTargetObject(dispatchHistory);
        java.util.concurrent.atomic.AtomicInteger observed=new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation->{assertEquals(TransactionDefinition.ISOLATION_READ_COMMITTED,
            org.springframework.transaction.support.TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
            assertEquals("READ-COMMITTED",jdbc.queryForObject("SELECT @@transaction_isolation",String.class));
            observed.incrementAndGet();return invocation.callRealMethod();}).when(target).recordDispatch(any());
        try {process.assignProcessTask(TASK,DEPT,USER,USER,"短入口派工");
            process.supplementProcessTask(TASK,DEPT,USER+1,USER,"短入口增派");}
        finally {reset(target);}
        assertEquals(2,observed.get());process.startProcessTask(TASK,USER);
        process.supplementProcessTask(TASK,DEPT,USER+1,USER,"无确认月费追加",BigDecimal.TEN,LocalDate.now().plusMonths(1),"no-confirmed");
        assertNull(query.get(pending).getMonthly());assertEquals(0,count("project_monthly_expense_allocation"));
        assertEquals(0,count("project_company_cost"));assertMoney("110",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT));
    }
    @Test void taskOwnerCanStartWithoutProjectVisibilityButUnauthorizedDispatchCannotAcquireDerivedLocks() {
        project(PROJECT,USER+100);task(TASK,PROJECT,USER,"100");Long id=expense("manufacturing","90",true);
        assertNull(projects.selectById(PROJECT));process.startProcessTask(TASK,USER);
        assertMoney("90",query.get(id).getMonthly().getProjectAmount());assertNull(projects.selectById(PROJECT));
        List<List<Map<String,Object>>> before=state();
        assertThrows(ServiceException.class,()->process.assignProcessTask(TASK,DEPT,USER,USER,"无权追加",BigDecimal.TEN,LocalDate.now(),"denied"));
        assertEquals(before,state());
        context(TENANT+1,USER);assertThrows(ServiceException.class,()->process.startProcessTask(TASK,USER));
        context(TENANT,USER);assertEquals(before,state());
    }
    @Test void monthlyAuditFailureRollsBackStartAndBothStartedAdditionEntries() {
        project(PROJECT,USER);task(TASK,PROJECT,USER,"100");expense("manufacturing","90",true);
        for(String action:Arrays.asList("start","assign","supplement")) {
            if("assign".equals(action))process.startProcessTask(TASK,USER);
            List<List<Map<String,Object>>> before=state();
            ProjectOperationLogServiceImpl target=org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit);
            doAnswer(invocation->{Object result=invocation.callRealMethod();
                cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO request=invocation.getArgument(0);
                if("monthly_expense_recalculate".equals(request.getActionType()))throw new IllegalStateException("月费审计写后注入失败");
                return result;}).when(target).createOperationLog(any());
            try {assertThrows(ServiceException.class,()->{if("start".equals(action))process.startProcessTask(TASK,USER);
                else if("assign".equals(action))process.assignProcessTask(TASK,DEPT,USER,USER,"追加",BigDecimal.TEN,LocalDate.now(),"rollback-assign");
                else process.supplementProcessTask(TASK,DEPT,USER+1,USER,"增派",BigDecimal.TEN,LocalDate.now(),"rollback-supplement");});}
            finally{reset(target);}
            assertEquals(before,state(),action+"失败必须回滚工序/事实/派工历史/台账/分摊/原业务及月费审计");
        }
    }
    @Test void actualOuterRepeatableReadIsRejectedBeforeWritingLaborOrAllocation() {
        project(PROJECT,USER);task(TASK,PROJECT,USER,"100");expense("manufacturing","90",true);
        List<List<Map<String,Object>>> before=state();TransactionTemplate outer=new TransactionTemplate(transactionManager);
        outer.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        ServiceException failure=assertThrows(ServiceException.class,()->outer.execute(status->{process.startProcessTask(TASK,USER);return null;}));
        assertTrue(failure.getMessage().contains("READ_COMMITTED"));assertEquals(before,state());
    }
    @Test void concurrentConfirmationWaitsForRealStartMonthGuardAndSeesCommittedLabor() throws Exception {
        project(PROJECT,USER);task(TASK,PROJECT,USER,"100");Long id=expense("manufacturing","90",false);
        CountDownLatch started=new CountDownLatch(1), release=new CountDownLatch(1);
        ProjectOperationLogServiceImpl target=org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit);
        doAnswer(invocation->{Object result=invocation.callRealMethod();
            cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO request=invocation.getArgument(0);
            if("process_task_start".equals(request.getActionType())){started.countDown();assertTrue(release.await(10,TimeUnit.SECONDS));}return result;
        }).when(target).createOperationLog(any());
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {Future<?> first=pool.submit(()->{context(TENANT,USER);try{process.startProcessTask(TASK,USER);}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}});
            assertTrue(started.await(10,TimeUnit.SECONDS));
            Future<?> second=pool.submit(()->{context(TENANT,USER);try{ProjectMonthlyExpenseConfirmReqVO request=new ProjectMonthlyExpenseConfirmReqVO();request.setId(id);request.setExpectedTotalAmount(new BigDecimal("90"));request.setRequestId("parallel-confirm");service.confirm(request,USER,DEPT);}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}});
            boolean waiting=false;long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
            while(System.nanoTime()<deadline){Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID WHERE l.OBJECT_SCHEMA='ph2_041_monthly_expense' AND l.OBJECT_NAME='project_monthly_expense_month_guard'",Integer.class);if(count!=null&&count>0){waiting=true;break;}Thread.sleep(20);}
            assertTrue(waiting,"必须观测真实月份守卫等待，不能仅用超时推断互斥");release.countDown();first.get(10,TimeUnit.SECONDS);second.get(10,TimeUnit.SECONDS);
            assertMoney("100",query.get(id).getMonthly().getTotalBasis());assertMoney("90",query.get(id).getMonthly().getProjectAmount());assertEquals("1",query.get(id).getMonthly().getVersion());
        }finally{release.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));reset(target);}
    }
    private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=?",Integer.class,TENANT);}
    private List<List<Map<String,Object>>> state(){List<List<Map<String,Object>>> state=new ArrayList<>();for(String table:TABLES)state.add(jdbc.queryForList("SELECT * FROM "+table+" WHERE tenant_id=? ORDER BY "+("project_monthly_expense_month_guard".equals(table)?"expense_month":"id"),TENANT));return state;}
    private void project(long id,long owner){jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,owner_dept_id,product_qty,tenant_id) VALUES(?,?,?,'PROCESS','producing',?,?,10,?)",id,"MT-"+id,"制造触发",owner,DEPT,TENANT);}
    private void task(long id,long project,long owner,String initial){jdbc.update("INSERT INTO project_process_task(id,project_id,process_code,process_name,sort_no,owner_dept_id,owner_user_id,status,initial_labor_amount,target_qty,tenant_id) VALUES(?,?,'P1','加工',1,?,?,'pending',?,10,?)",id,project,DEPT,owner,new BigDecimal(initial),TENANT);}
    private Long expense(String type,String amount,boolean confirmed){ProjectMonthlyExpenseCreateReqVO request=new ProjectMonthlyExpenseCreateReqVO();
        request.setExpenseMonth(MONTH.toString());request.setExpenseType(type);request.setTotalAmount(new BigDecimal(amount));request.setRequestId("create-"+type);
        Long id=service.create(request,USER,DEPT);if(confirmed){ProjectMonthlyExpenseConfirmReqVO confirm=new ProjectMonthlyExpenseConfirmReqVO();confirm.setId(id);confirm.setExpectedTotalAmount(new BigDecimal(amount));confirm.setRequestId("confirm-"+type);service.confirm(confirm,USER,DEPT);}return id;}
    private void assertMoney(String expected,Object actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(new BigDecimal(actual.toString())));}
    private void context(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));}
    @TestConfiguration(proxyBeanMethods=false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession(){return factory->factory.getBeanDefinition("sqlSessionFactory").setDependsOn("manufacturingTriggerInterceptors");}
        @Bean TenantLineInnerInterceptor manufacturingTriggerInterceptors(MybatisPlusInterceptor interceptors,DataPermissionRuleHandler handler){
            TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));MyBatisUtils.addInterceptor(interceptors,tenant,0);return tenant;}
    }
}