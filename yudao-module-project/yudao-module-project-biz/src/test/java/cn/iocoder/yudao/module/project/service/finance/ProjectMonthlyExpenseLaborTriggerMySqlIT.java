package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.sql.Date;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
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
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.ProjectRepairLaborCreateReqVO;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.companycost.ProjectMonthlyExpenseCompanyCostService;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.labor.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.project.service.quality.ProjectReworkCostRevisionService;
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
import java.time.YearMonth;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** PH2-041/044 B2：直接调用真实维修/返工入口，核对同事务自动重算。
 * 月费、042/043、成本posting/revision、Stats、审计、项目及租户权限均真实执行；
 * 仅姓名与远端权限数据mock，不在测试内手动调用月费重算补齐结果。
 */
@Import({org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
        cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration.class,
        org.springframework.boot.autoconfigure.aop.AopAutoConfiguration.class,
        ProjectMonthlyExpenseService.class, ProjectMonthlyExpenseQueryService.class, ProjectMonthlyExpensePreviewService.class,
        ProjectMonthlyExpenseLockService.class, ProjectMonthlyExpenseAllocationService.class,
        ProjectMonthlyExpenseResultService.class, ProjectMonthlyExpenseCompanyCostService.class,
        ProjectMonthlyLaborBasisService.class, ProjectMonthlyExpenseAllocationCalculator.class,
        ProjectCostLedgerPostingServiceImpl.class, ProjectCostRevisionServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
        ProjectRepairLaborServiceImpl.class, ProjectRepairLaborLockService.class,
        ProjectReworkLaborService.class, ProjectReworkCostRevisionService.class,
        ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class,
        ProjectMonthlyExpenseLaborTriggerMySqlIT.Configuration.class})
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13332/ph2_041_monthly_expense?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements="SELECT 1")
class ProjectMonthlyExpenseLaborTriggerMySqlIT extends BaseDbUnitTest {
    private static final long TENANT=994501L, USER=945L, PROJECT=99450101L, DEPT=945L, REWORK=PROJECT+1000, LEGACY=PROJECT+2000;
    @Resource private ProjectMonthlyExpenseService expenses;
    @Resource private ProjectMonthlyExpenseQueryService query;
    @Resource private ProjectRepairLaborService repairs;
    @Resource private ProjectReworkLaborService reworks;
    @Resource private ProjectReworkCostRevisionService legacyRevisions;
    @Resource private ProjectMonthlyLaborBasisService basis;
    @Resource private ProjectStatsServiceImpl stats;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private SqlSessionFactory sessions;
    @Resource private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    @MockBean private AdminUserApi users;
    @MockBean private cn.iocoder.yudao.module.system.api.dept.DeptApi ownerDepts;
    @MockBean private PermissionCommonApi permission;
    @SpyBean private ProjectOperationLogServiceImpl audit;
    private JdbcTemplate jdbc;
    private LocalDate today;

    @BeforeEach void setup() {
        when(ownerDepts.getDept(80L)).thenReturn(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(80L).setStatus(0));
        when(users.getUser(USER)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(USER).setDeptId(80L).setStatus(0));
        assertEquals("ph2-041-monthly-expense-mysql",System.getenv("PH2_041_CONTAINER"),"必须由精确容器门禁脚本运行");
        jdbc=new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        cleanup();context(TENANT,USER);today=LocalDate.now();
        com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(objectMapper);
        when(permission.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        when(users.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
    }
    @AfterEach void clear() {cleanup();TenantContextHolder.clear();SecurityContextHolder.clearContext();}
    private void cleanup() {
        if(jdbc==null)return;
        assertEquals("ph2_041_monthly_expense",jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:Arrays.asList("project_cost_revision","project_cost_ledger","project_monthly_expense_allocation",
                "project_company_cost","project_monthly_expense_command","project_operation_log",
                "project_monthly_expense","project_monthly_expense_group","project_monthly_expense_month_guard",
                "project_repair_labor","project_rework_labor","project_rework_record",
                "project_acceptance_record","project_acceptance_application","project_base"))
            jdbc.update("DELETE FROM "+table+" WHERE tenant_id IN (?,?)",TENANT,TENANT+1);
    }

    @Test void repairCreateAutomaticallyMovesConfirmedCompanyExpenseToProject() {
        project(PROJECT,USER,TENANT);
        Long expense=create("repair-month","manufacturing","100",YearMonth.from(today));
        confirm(expense,"100","repair-month-confirm");
        MonthlyResult before=monthly(expense);
        money("100",before.getCompanyAmount());money("0",before.getProjectAmount());
        assertEquals("1",before.getVersion());assertTrue(before.getAllocations().isEmpty());
        Long fact=repairs.createLabor(repair("repair-first","10",today),USER,DEPT);
        assertNotNull(fact);
        money("10",field("project_repair_labor","amount",fact));effective("repair_labor",fact,"10",today);
        MonthlyResult after=monthly(expense);
        assertAll("真实维修入口必须自动更新已确认月费的有效去向和版本",
                ()->money("100",after.getProjectAmount()),()->money("0",after.getCompanyAmount()),
                ()->assertEquals("2",after.getVersion()));
        assertEquals(1,after.getAllocations().size());
        assertEquals(Long.toString(PROJECT),after.getAllocations().get(0).getProjectId());
        money("10",after.getAllocations().get(0).getBasis());money("110",field("project_base","total_cost_amount",PROJECT));
    }

    @Test void repairAndNewReworkCreatesRecalculateBothTypesAndRetriesKeepLatestHiddenProjectShares() {
        for(boolean repairEntry:Arrays.asList(true,false)) {
            cleanup();context(TENANT,USER);project(PROJECT,USER,TENANT);parent(REWORK,PROJECT);
            hidden(PROJECT+1,0,"30");Long[] ids=confirmed(0);
            Long first=repairEntry?repairs.createLabor(repair("first","10",today),USER,DEPT)
                    :reworks.createLabor(REWORK,USER,reported("first","10",today));
            results(ids,"2",false);shares(ids,PROJECT,"75","150");shares(ids,PROJECT+1,"225","450");
            if(!repairEntry)money("10",field("project_rework_record","cost_amount",REWORK));
            if(repairEntry)repairs.createLabor(repair("second","20",today),USER,DEPT);
            else reworks.createLabor(REWORK,USER,reported("second","20",today));
            results(ids,"3",false);shares(ids,PROJECT,"150","300");shares(ids,PROJECT+1,"150","300");
            money("480",field("project_base","total_cost_amount",PROJECT));if(!repairEntry)money("30",field("project_rework_record","cost_amount",REWORK));
            money("480",field("project_base","total_cost_amount",PROJECT+1));
            List<List<Map<String,Object>>> saved=state();
            assertEquals(first,repairEntry?repairs.createLabor(repair("first","10.00",today),USER,DEPT)
                    :reworks.createLabor(REWORK,USER,reported("first","10.00",today)));
            assertThrows(ServiceException.class,()->{if(repairEntry)repairs.createLabor(repair("first","11",today),USER,DEPT);
                else reworks.createLabor(REWORK,USER,reported("first","11",today));});
            assertEquals(saved,state());assertEquals(1,basis.getMonthlyLaborBasis(YearMonth.from(today)).size());
            assertEquals(Long.valueOf(PROJECT),basis.getMonthlyLaborBasis(YearMonth.from(today)).get(0).getProjectId());
        }
    }

    @Test void newReworkSuccessiveCrossMonthRevisionsUseEffectiveDateAndNeverRestoreOldRequestValues() {
        project(PROJECT,USER,TENANT);parent(REWORK,PROJECT);
        Long fact=reworks.createLabor(REWORK,USER,reported("original","100",today));
        Long[] old=confirmed(0),next=confirmed(1),later=confirmed(2);
        Long pending=create("pending","manufacturing","900",YearMonth.from(date(1)));
        ProjectReworkCostRevisionReqVO first=correction("first","100","200",today,date(1));
        reworks.reviseLabor(fact,USER,first);
        results(old,"2",true);results(next,"2",false);results(later,"1",true);
        shares(next,PROJECT,"300","600");money("200",field("project_rework_record","cost_amount",REWORK));
        reworks.reviseLabor(fact,USER,correction("second","200","150",date(1),date(2)));
        results(old,"2",true);results(next,"3",true);results(later,"2",false);
        money("100",field("project_rework_labor","amount",fact));
        assertEquals(today.toString(),field("project_rework_labor","fee_date",fact).toString());
        effective("rework_labor",fact,"150",date(2));money("150",field("project_rework_record","cost_amount",REWORK));
        money("1050",field("project_base","total_cost_amount",PROJECT));
        assertEquals("pending",query.get(pending).getRecord().getStatus());money("900",query.get(pending).getRecord().getTotalAmount());
        ProjectMonthlyExpenseHistoryRespVO history=query.history(Long.valueOf(monthly(old[0]).getGroupId()),new PageParam()).getList().get(0);
        assertEquals("monthly_expense_recalculate",history.getActionType());
        money("300",((Map<?,?>)history.getBeforeSnapshot().get("monthly")).get("projectAmount"));
        money("300",((Map<?,?>)history.getAfterSnapshot().get("monthly")).get("companyAmount"));
        List<List<Map<String,Object>>> saved=state();
        reworks.reviseLabor(fact,USER,first);assertEquals(fact,reworks.createLabor(REWORK,USER,reported("original","100",today)));
        first.setReason("同请求不同原因");assertThrows(ServiceException.class,()->reworks.reviseLabor(fact,USER,first));
        ProjectReworkLaborCreateReqVO changed=reported("original","100",today);changed.setRemark("同请求不同备注");
        assertThrows(ServiceException.class,()->reworks.createLabor(REWORK,USER,changed));assertEquals(saved,state());
    }

    @Test void legacyCrossMonthRevisionsUpdateParentBeforeRecalculationAndRetryNeverRestoresOldValues() {
        project(PROJECT,USER,TENANT);legacy(LEGACY,PROJECT,"100",today);
        Long[] old=confirmed(0),next=confirmed(1),later=confirmed(2);
        ProjectReworkCostRevisionReqVO first=correction("legacy-first","100","200",today,date(1));
        legacyRevisions.reviseCost(LEGACY,USER,first);
        results(old,"2",true);results(next,"2",false);results(later,"1",true);
        effective("rework_record",LEGACY,"200",date(1));money("200",field("project_rework_record","cost_amount",LEGACY));
        assertEquals(date(1).toString(),field("project_rework_record","fee_date",LEGACY).toString());
        legacyRevisions.reviseCost(LEGACY,USER,correction("legacy-second","200","150",date(1),date(2)));
        results(old,"2",true);results(next,"3",true);results(later,"2",false);
        effective("rework_record",LEGACY,"150",date(2));money("150",field("project_rework_record","cost_amount",LEGACY));
        assertEquals(date(2).toString(),field("project_rework_record","fee_date",LEGACY).toString());
        money("1050",field("project_base","total_cost_amount",PROJECT));assertEquals(0,count("project_rework_labor"));
        List<List<Map<String,Object>>> saved=state();legacyRevisions.reviseCost(LEGACY,USER,first);
        first.setCostAmount(new BigDecimal("201"));assertThrows(ServiceException.class,()->legacyRevisions.reviseCost(LEGACY,USER,first));
        assertEquals(saved,state());
    }

    @Test void allFourEntriesLeaveUnconfirmedMonthsWithoutAllocationOrCompanyPosting() {
        for(int kind=0;kind<4;kind++) {
            cleanup();context(TENANT,USER);project(PROJECT,USER,TENANT);Runnable write=operation(kind,"pending");
            Long old=create("pending-old","manufacturing","900",YearMonth.from(today));
            Long next=create("pending-next","social_insurance","800",YearMonth.from(date(1)));write.run();
            for(Long id:Arrays.asList(old,next)){assertEquals("pending",query.get(id).getRecord().getStatus());assertNull(query.get(id).getMonthly());}
            assertEquals(0,count("project_monthly_expense_allocation"));assertEquals(0,count("project_company_cost"));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? AND action_type='monthly_expense_recalculate'",Integer.class,TENANT));
            money(kind<2?"10":"20",field("project_base","total_cost_amount",PROJECT));
            assertEquals(kind<2?0:1,count("project_cost_revision"));
        }
    }

    @Test void monthlyAuditFailureRollsBackEveryEntryFactParentLedgerRevisionAndBothExpenseTypes() {
        ProjectOperationLogServiceImpl target=AopTestUtils.getUltimateTargetObject(audit);
        assertTrue(mockingDetails(target).isSpy(),"故障注入必须保留真实事务代理");
        for(int kind=0;kind<4;kind++) {
            cleanup();context(TENANT,USER);project(PROJECT,USER,TENANT);Runnable write=operation(kind,"atomic");
            Long[] old=confirmed(0),next=confirmed(1);List<List<Map<String,Object>>> saved=state();AtomicBoolean reached=new AtomicBoolean();
            try {
                doAnswer(invocation->{ProjectOperationLogCreateReqDTO log=invocation.getArgument(0);Object result=invocation.callRealMethod();
                    if("monthly_expense_recalculate".equals(log.getActionType())){reached.set(true);throw new IllegalStateException("测试注入真实月费审计写后失败");}
                    return result;}).when(target).createOperationLog(any());
                ServiceException error=assertThrows(ServiceException.class,write::run);assertTrue(error.getMessage().contains("失败"));
                assertTrue(reached.get(),"必须已执行到真实月费审计，不能把前置失败当回滚证据");
                assertEquals(saved,state(),"四入口 "+kind+" 必须整体回滚，包含原工费审计及月费审计");
            } finally {reset(target);}
            write.run();results(next,"2",false);results(old,kind<2?"1":"2",true);
            money(kind<2?"910":"920",field("project_base","total_cost_amount",PROJECT));
        }
    }

    @Test void originalProjectScopeAndTenantBoundariesRejectAllFourEntriesWithoutSideEffects() {
        for(int kind=0;kind<4;kind++) {
            cleanup();context(TENANT,USER);project(PROJECT,USER,TENANT);Runnable write=operation(kind,"scope");confirmed(0);confirmed(1);
            List<List<Map<String,Object>>> saved=state();
            for(long[] caller:new long[][]{{TENANT,USER+99},{TENANT+1,USER}}) {
                context(caller[0],caller[1]);ServiceException error=assertThrows(ServiceException.class,write::run);
                assertTrue(error.getMessage().contains("无权")||error.getMessage().contains("不存在"));assertEquals(saved,state());
            }
            context(TENANT,USER);write.run();money(kind<2?"910":"920",field("project_base","total_cost_amount",PROJECT));
        }
    }

    @Test void voidedReworkAndFirstAcceptanceKeepExistingWriteRestrictionsAndSuccessfulRetriesReadOnly() {
        project(PROJECT,USER,TENANT);parent(REWORK,PROJECT);
        Long fact=reworks.createLabor(REWORK,USER,reported("void-create","10",today));legacy(LEGACY,PROJECT,"10",today);confirmed(0);
        ProjectReworkCostRevisionReqVO next=correction("void-revise","10","20",today,today);
        reworks.reviseLabor(fact,USER,next);legacyRevisions.reviseCost(LEGACY,USER,next);
        jdbc.update("UPDATE project_rework_record SET status='voided' WHERE tenant_id=? AND id IN (?,?)",TENANT,REWORK,LEGACY);
        jdbc.update("INSERT INTO project_acceptance_application(acceptance_no,project_id,acceptance_type,applicant_user_id,apply_time,status,batch_qty,tenant_id) VALUES(?,?,'initial',?,NOW(),'submitted',1,?)","B2-LOCK",PROJECT,USER,TENANT);
        List<List<Map<String,Object>>> saved=state();
        assertThrows(ServiceException.class,()->repairs.createLabor(repair("locked","1",today),USER,DEPT));
        assertThrows(ServiceException.class,()->reworks.createLabor(REWORK,USER,reported("void-create","10",today)));
        assertThrows(ServiceException.class,()->reworks.createLabor(REWORK,USER,reported("void-new","1",today)));
        assertThrows(ServiceException.class,()->reworks.reviseLabor(fact,USER,next));
        assertThrows(ServiceException.class,()->reworks.reviseLabor(fact,USER,correction("void-new","20","30",today,today)));
        assertThrows(ServiceException.class,()->legacyRevisions.reviseCost(LEGACY,USER,next));
        assertThrows(ServiceException.class,()->legacyRevisions.reviseCost(LEGACY,USER,correction("void-new","20","30",today,today)));
        assertEquals(saved,state());
    }

    @Test void existingRepeatableReadTransactionIsRejectedBeforeAnyOfTheFourEntriesWrites() {
        for(int kind=0;kind<4;kind++) {
            cleanup();context(TENANT,USER);project(PROJECT,USER,TENANT);Runnable write=operation(kind,"rr");confirmed(0);confirmed(1);
            List<List<Map<String,Object>>> saved=state();TransactionTemplate rr=new TransactionTemplate(transactionManager);
            rr.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
            ServiceException error=assertThrows(ServiceException.class,()->rr.execute(status->{
                assertEquals(Integer.valueOf(TransactionDefinition.ISOLATION_REPEATABLE_READ),TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
                write.run();return null;}));
            assertTrue(error.getMessage().contains("失败"));assertEquals(saved,state(),"不允许加入外层RR后继续写成本或月费");
        }
    }

    @Test void crossMonthConcurrentRevisionLocksCompleteProjectUnionAndRejectsStaleExpectedAfterRealGuardWait() throws Exception {
        project(PROJECT,USER,TENANT);parent(REWORK,PROJECT);Long fact=reworks.createLabor(REWORK,USER,reported("race-seed","100",today));
        hidden(PROJECT+1,0,"100");hidden(PROJECT+2,1,"100");hidden(PROJECT+3,2,"100");
        project(PROJECT+4,USER+1,TENANT);context(TENANT,USER+1);parent(REWORK+4,PROJECT+4);
        Long exited=reworks.createLabor(REWORK+4,USER+1,reported("exit-seed","100",today));context(TENANT,USER);
        Long[] old=confirmed(0),next=confirmed(1),later=confirmed(2);context(TENANT,USER+1);
        reworks.reviseLabor(exited,USER+1,correction("exit","100","0",today,today));context(TENANT,USER);
        results(old,"2",false);shares(old,PROJECT,"150","300");shares(old,PROJECT+1,"150","300");
        List<Map<String,Object>> oldExit=jdbc.queryForList("SELECT id,ledger_id FROM project_monthly_expense_allocation WHERE tenant_id=? AND project_id=? ORDER BY id",TENANT,PROJECT+4);
        int beforeMonthlyAudit=jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? AND action_type='monthly_expense_recalculate'",Integer.class,TENANT);
        int beforeLaborAudit=jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? AND action_type='rework_labor_revision'",Integer.class,TENANT);
        List<Map<String,Object>> laterBefore=jdbc.queryForList("SELECT * FROM project_monthly_expense_group WHERE tenant_id=? AND expense_month=? ORDER BY id",TENANT,YearMonth.from(date(2)).toString());
        ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch held=new CountDownLatch(1),release=new CountDownLatch(1);AtomicBoolean first=new AtomicBoolean(true);
        ProjectOperationLogServiceImpl target=AopTestUtils.getUltimateTargetObject(audit);assertTrue(mockingDetails(target).isSpy());
        try {
            doAnswer(invocation->{ProjectOperationLogCreateReqDTO log=invocation.getArgument(0);
                if("monthly_expense_recalculate".equals(log.getActionType())&&first.compareAndSet(true,false)){
                    held.countDown();assertTrue(release.await(20,TimeUnit.SECONDS),"首更正持锁检查点超时");}
                return invocation.callRealMethod();}).when(target).createOperationLog(any());
            Future<List<List<Map<String,Object>>>> winner=pool.submit(()->{context(TENANT,USER);try{
                reworks.reviseLabor(fact,USER,correction("winner","100","200",today,date(1)));return state();}finally{clearContext();}});
            assertTrue(held.await(15,TimeUnit.SECONDS),"首更正必须执行到月费审计前");
            assertEquals(4,jdbc.queryForObject("SELECT COUNT(DISTINCT LOCK_DATA) FROM performance_schema.data_locks WHERE OBJECT_SCHEMA='ph2_041_monthly_expense' AND OBJECT_NAME='project_base' AND INDEX_NAME='PRIMARY' AND LOCK_STATUS='GRANTED' AND LOCK_MODE LIKE 'X%' AND LOCK_DATA IN (?,?,?,?)",Integer.class,Long.toString(PROJECT),Long.toString(PROJECT+1),Long.toString(PROJECT+2),Long.toString(PROJECT+4)));
            Future<ServiceException> loser=pool.submit(()->{context(TENANT,USER);try{return assertThrows(ServiceException.class,
                    ()->reworks.reviseLabor(fact,USER,correction("loser","100","130",today,date(2))));}finally{clearContext();}});
            boolean waiting=false;for(int attempt=0;attempt<50;attempt++){
                Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE=w.ENGINE AND l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID WHERE l.OBJECT_SCHEMA='ph2_041_monthly_expense' AND l.OBJECT_NAME='project_monthly_expense_month_guard'",Integer.class);
                if(count!=null&&count>0){waiting=true;break;}Thread.sleep(100);}
            assertTrue(waiting,"必须观察到第二更正实际等待月份守卫");assertFalse(loser.isDone());release.countDown();
            List<List<Map<String,Object>>> committed=winner.get(30,TimeUnit.SECONDS);
            assertTrue(loser.get(30,TimeUnit.SECONDS).getMessage().contains("等待锁定期间金额或日期已变化"));assertEquals(committed,state());
        } finally {release.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS));reset(target);}
        assertEquals(beforeMonthlyAudit+4,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? AND action_type='monthly_expense_recalculate'",Integer.class,TENANT));
        assertEquals(beforeLaborAudit+1,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? AND action_type='rework_labor_revision'",Integer.class,TENANT));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? AND reason=?",Integer.class,TENANT,"核对自动重算-loser"));
        assertEquals(laterBefore,jdbc.queryForList("SELECT * FROM project_monthly_expense_group WHERE tenant_id=? AND expense_month=? ORDER BY id",TENANT,YearMonth.from(date(2)).toString()));
        results(old,"3",false);results(next,"2",false);results(later,"1",false);
        shares(old,PROJECT+1,"300","600");shares(next,PROJECT,"200","400");shares(next,PROJECT+2,"100","200");shares(later,PROJECT+3,"300","600");
        assertTrue(monthly(old[0]).getAllocations().stream().noneMatch(row->Long.toString(PROJECT).equals(row.getProjectId())));
        assertEquals(oldExit,jdbc.queryForList("SELECT id,ledger_id FROM project_monthly_expense_allocation WHERE tenant_id=? AND project_id=? ORDER BY id",TENANT,PROJECT+4));
        money("0",field("project_base","total_cost_amount",PROJECT+4));money("800",field("project_base","total_cost_amount",PROJECT));
        money("1000",field("project_base","total_cost_amount",PROJECT+1));money("400",field("project_base","total_cost_amount",PROJECT+2));money("1000",field("project_base","total_cost_amount",PROJECT+3));
        effective("rework_labor",fact,"200",date(1));money("200",field("project_rework_record","cost_amount",REWORK));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_revision WHERE tenant_id=? AND revision_key=?",Integer.class,TENANT,"rwl:"+fact+":loser"));
    }

    private Runnable operation(int kind,String key) {
        if(kind==0)return ()->repairs.createLabor(repair(key,"10",date(1)),USER,DEPT);
        if(kind==3){legacy(LEGACY,PROJECT,"10",today);return ()->legacyRevisions.reviseCost(LEGACY,USER,correction(key,"10","20",today,date(1)));}
        parent(REWORK,PROJECT);if(kind==1)return ()->reworks.createLabor(REWORK,USER,reported(key,"10",date(1)));
        Long fact=reworks.createLabor(REWORK,USER,reported("seed","10",today));
        return ()->reworks.reviseLabor(fact,USER,correction(key,"10","20",today,date(1)));
    }
    private Long create(String key,String type,String amount,YearMonth month) {
        ProjectMonthlyExpenseCreateReqVO request=new ProjectMonthlyExpenseCreateReqVO();request.setRequestId(key);
        request.setExpenseMonth(month.toString());request.setExpenseType(type);request.setTotalAmount(new BigDecimal(amount));return expenses.create(request,USER,DEPT);
    }
    private void confirm(Long id,String expected,String key) {
        ProjectMonthlyExpenseConfirmReqVO request=new ProjectMonthlyExpenseConfirmReqVO();request.setId(id);
        request.setExpectedTotalAmount(new BigDecimal(expected));request.setRequestId(key);expenses.confirm(request,USER,DEPT);
    }
    private Long[] confirmed(int offset) {
        Long[] ids={create("month-m-"+offset,"manufacturing","300",YearMonth.from(date(offset))),create("month-s-"+offset,"social_insurance","600",YearMonth.from(date(offset)))};
        confirm(ids[0],"300","confirm-m-"+offset);confirm(ids[1],"600","confirm-s-"+offset);return ids;
    }
    private ProjectRepairLaborCreateReqVO repair(String key,String amount,LocalDate date) {
        ProjectRepairLaborCreateReqVO request=new ProjectRepairLaborCreateReqVO();request.setProjectId(PROJECT);
        request.setOwnerDeptId(80L);request.setOwnerUserId(USER);
        request.setRequestId(key);request.setAmount(new BigDecimal(amount));request.setFeeDate(date);return request;
    }
    private ProjectReworkLaborCreateReqVO reported(String key,String amount,LocalDate date) {
        ProjectReworkLaborCreateReqVO request=new ProjectReworkLaborCreateReqVO();request.setRequestId(key);
        request.setCostAmount(new BigDecimal(amount));request.setFeeDate(date);request.setRemark("实际上报");return request;
    }
    private ProjectReworkCostRevisionReqVO correction(String key,String before,String after,LocalDate old,LocalDate next) {
        ProjectReworkCostRevisionReqVO request=new ProjectReworkCostRevisionReqVO();request.setRequestId(key);request.setReason("核对自动重算-"+key);
        request.setExpectedAmount(new BigDecimal(before));request.setCostAmount(new BigDecimal(after));request.setExpectedFeeDate(old);request.setFeeDate(next);return request;
    }
    private void project(long id,long owner,long tenant) {
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,owner_dept_id,received_amount,total_cost_amount,profit_amount,tenant_id) VALUES(?,?,?,'REPAIR','producing',?,?,10000,0,10000,?)",id,"B2-"+id,"月费触发项目"+id,owner,DEPT,tenant);
    }
    private void parent(long id,long project) {
        jdbc.update("INSERT INTO project_rework_record(id,project_id,rework_no,round_no,status,cost_amount,start_time,tenant_id) VALUES(?,?,?,1,'rectifying',0,NOW(),?)",id,project,"B2-RW-"+id,TENANT);
    }
    private void legacy(long id,long project,String amount,LocalDate date) {
        parent(id,project);jdbc.update("UPDATE project_rework_record SET status='pending_recheck',cost_amount=?,fee_date=?,finish_time=NOW() WHERE tenant_id=? AND id=?",new BigDecimal(amount),Date.valueOf(date),TENANT,id);
        // 历史单笔仅准备合法旧账；新增posting不支持该旧来源，真实更正仍走公共revision。
        assertEquals(1,jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(?,'rework_record',?,'labor',?,?,?)",
                project,id,new BigDecimal(amount),Date.valueOf(date),TENANT));
        stats.recalculateProjectCost(project);
    }
    private void hidden(long project,int offset,String amount) {
        project(project,USER+1,TENANT);context(TENANT,USER+1);ProjectRepairLaborCreateReqVO request=repair("hidden-"+project,amount,date(offset));request.setProjectId(project);
        try{repairs.createLabor(request,USER+1,DEPT);}finally{context(TENANT,USER);}
    }
    private void results(Long[] ids,String version,boolean company) {
        for(int i=0;i<ids.length;i++){MonthlyResult result=monthly(ids[i]);String amount=i==0?"300":"600";assertEquals(version,result.getVersion());
            money(amount,result.getConfirmedTotalAmount());money(amount,result.getAllocatedTotal());money(company?amount:"0",result.getCompanyAmount());
            money(company?"0":amount,result.getProjectAmount());if(company)assertTrue(result.getAllocations().isEmpty());}
    }
    private void shares(Long[] ids,long project,String manufacturing,String social) {
        for(int i=0;i<ids.length;i++){final long id=project;ProjectMonthlyExpenseDetailRespVO.Allocation row=monthly(ids[i]).getAllocations().stream()
                .filter(item->Long.toString(id).equals(item.getProjectId())).findFirst().orElseThrow(()->new AssertionError("缺少项目分摊："+id));
            money(i==0?manufacturing:social,row.getAmount());}
    }
    private void effective(String source,long id,String amount,LocalDate date) {
        Map<String,Object> row=jdbc.queryForMap("SELECT amount,occur_date FROM project_cost_ledger WHERE tenant_id=? AND source_type=? AND source_id=?",TENANT,source,id);
        money(amount,row.get("amount"));assertEquals(date.toString(),row.get("occur_date").toString());
    }
    private Object field(String table,String column,long id){return jdbc.queryForObject("SELECT "+column+" FROM "+table+" WHERE tenant_id=? AND id=?",Object.class,TENANT,id);}
    private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=?",Integer.class,TENANT);}
    private LocalDate date(int offset){return offset==0?today:YearMonth.from(today).plusMonths(offset).atDay(1);}
    private MonthlyResult monthly(Long id){MonthlyResult result=query.get(id).getMonthly();assertNotNull(result);return result;}
    private void money(String expected,Object actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(new BigDecimal(actual.toString())),"金额应为 "+expected+"，实际 "+actual);}
    private void context(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));}
    private void clearContext(){TenantContextHolder.clear();SecurityContextHolder.clearContext();}
    private List<List<Map<String,Object>>> state(){List<List<Map<String,Object>>> result=new ArrayList<>();
        for(String table:Arrays.asList("project_cost_revision","project_cost_ledger","project_monthly_expense_allocation","project_company_cost","project_monthly_expense_command",
                "project_operation_log","project_monthly_expense","project_monthly_expense_group","project_monthly_expense_month_guard","project_repair_labor","project_rework_labor","project_rework_record",
                "project_acceptance_record","project_acceptance_application","project_base"))
            result.add(jdbc.queryForList("SELECT * FROM "+table+" WHERE tenant_id IN (?,?) ORDER BY "+("project_monthly_expense_month_guard".equals(table)?"tenant_id,expense_month":"id"),TENANT,TENANT+1));return result;}

    @TestConfiguration(proxyBeanMethods=false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession(){return factory->factory.getBeanDefinition("sqlSessionFactory").setDependsOn("laborTriggerInterceptors");}
        @Bean TenantLineInnerInterceptor laborTriggerInterceptors(MybatisPlusInterceptor interceptors,DataPermissionRuleHandler handler){
            TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors,tenant,0);return tenant;}
    }
}

