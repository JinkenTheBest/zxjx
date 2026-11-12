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

/** PH2-041/044：真实确认、042/043、权限拦截、MySQL事务及成本入账/修订/统计。
 * 姓名与远端权限数据mock；人工事实由SQL准备，公共posting/revision真实执行。
 * 核心重算在RC事务内按月锁→事实/流水→重算调用，不代表原工费入口自动触发已验证。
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
        ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class,
        ProjectMonthlyExpenseAllocationMySqlIT.Configuration.class})
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13332/ph2_041_monthly_expense?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements="SELECT 1")
class ProjectMonthlyExpenseAllocationMySqlIT extends BaseDbUnitTest {
    private static final long TENANT=994201L, USER=942L, PROJECT=99420101L, DEPT=942L;
    private static final YearMonth MONTH=YearMonth.of(2026,10);
    @Resource private ProjectMonthlyExpenseService service;
    @Resource private ProjectMonthlyExpenseQueryService query;
    @Resource private ProjectMonthlyExpenseLockService locks;
    @Resource private ProjectMonthlyExpenseAllocationService allocations;
    @Resource private ProjectMonthlyLaborBasisService basis;
    @Resource private ProjectCostLedgerPostingService posting;
    @Resource private ProjectCostRevisionService revisions;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private SqlSessionFactory sessions;
    @Resource private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    @MockBean private AdminUserApi users;
    @MockBean private PermissionCommonApi permission;
    @SpyBean private ProjectOperationLogServiceImpl audit;
    @SpyBean private ProjectStatsServiceImpl stats;
    @SpyBean private ProjectMonthlyExpenseCompanyCostService companyCosts;
    private JdbcTemplate jdbc;

    @BeforeEach void setup() {
        assertEquals("ph2-041-monthly-expense-mysql",System.getenv("PH2_041_CONTAINER"),"必须由精确容器门禁脚本运行");
        jdbc=new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        cleanup();context(TENANT,USER);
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
                "project_rework_labor","project_rework_record","project_base"))
            jdbc.update("DELETE FROM "+table+" WHERE tenant_id IN (?,?)",TENANT,TENANT+1);
    }

    @Test void confirmedAmountUpdateReplacesCompanyAndGroupAmountWithoutDuplicatingSource() {
        ProjectMonthlyExpenseCreateReqVO create=new ProjectMonthlyExpenseCreateReqVO();
        create.setExpenseMonth("2026-10");create.setExpenseType("manufacturing");
        create.setTotalAmount(new BigDecimal("100"));create.setRequestId("confirmed-company-create");
        Long id=service.create(create,USER,null);
        Long group=jdbc.queryForObject("SELECT group_id FROM project_monthly_expense WHERE id=? AND tenant_id=?",Long.class,id,TENANT);
        // 仅为B行为RED准备已有确认快照，不作为真实确认或首次分摊通过证据。
        jdbc.update("UPDATE project_monthly_expense SET status='confirmed',confirm_user_id=?,confirm_time=NOW() WHERE id=? AND tenant_id=?",USER,id,TENANT);
        jdbc.update("UPDATE project_monthly_expense_group SET confirmed_total_amount=100,version=1,company_amount=100 WHERE id=? AND tenant_id=?",group,TENANT);
        jdbc.update("INSERT INTO project_company_cost(occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,tenant_id) VALUES('2026-10-01','制造费用',100,'MONTHLY_EXPENSE',?,?,?,?)",group,group,USER,TENANT);
        Long company=jdbc.queryForObject("SELECT id FROM project_company_cost WHERE tenant_id=? AND source_type='MONTHLY_EXPENSE' AND source_id=?",Long.class,TENANT,group);

        ProjectMonthlyExpenseUpdateReqVO update=new ProjectMonthlyExpenseUpdateReqVO();update.setId(id);
        update.setExpectedTotalAmount(new BigDecimal("100"));update.setTotalAmount(new BigDecimal("120"));
        update.setRequestId("confirmed-company-update");
        assertDoesNotThrow(()->service.update(update,USER,null));

        assertEquals(new BigDecimal("120.00"),jdbc.queryForObject("SELECT total_amount FROM project_monthly_expense WHERE id=? AND tenant_id=?",BigDecimal.class,id,TENANT));
        assertEquals(new BigDecimal("120.00"),jdbc.queryForObject("SELECT confirmed_total_amount FROM project_monthly_expense_group WHERE id=? AND tenant_id=?",BigDecimal.class,group,TENANT));
        assertEquals(new BigDecimal("120.00"),jdbc.queryForObject("SELECT company_amount FROM project_monthly_expense_group WHERE id=? AND tenant_id=?",BigDecimal.class,group,TENANT));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_company_cost WHERE tenant_id=? AND source_type='MONTHLY_EXPENSE' AND source_id=?",Integer.class,TENANT,group));
        assertEquals(new BigDecimal("120.00"),jdbc.queryForObject("SELECT amount FROM project_company_cost WHERE id=? AND tenant_id=?",BigDecimal.class,company,TENANT));
    }

    @Test void realZeroBasisConfirmationMovesCompanyToProjectAndBackWithoutDuplicatingEffectiveCost() {
        Long id=create("zero-start","manufacturing","100",MONTH);
        confirm(id,"100","first-confirm");
        MonthlyResult first=monthly(id);assertMoney("100",first.getCompanyAmount());
        assertEquals("1",first.getVersion());assertTrue(first.getAllocations().isEmpty());
        Long group=Long.valueOf(first.getGroupId()),company=companyId(group);
        project(PROJECT,"001",USER,TENANT);long fact=PROJECT+100;
        changeLabor(Collections.singletonList(MONTH),Collections.singletonList(PROJECT),
                ()->labor(fact,PROJECT,"50",MONTH),"新增真实返工人工");
        MonthlyResult second=monthly(id);assertMoney("100",second.getProjectAmount());
        assertMoney("0",second.getCompanyAmount());assertMoney("150",projectCost(PROJECT));
        assertEquals("2",second.getVersion());assertEquals(1,second.getAllocations().size());
        assertEquals("月费项目001",second.getAllocations().get(0).getProjectName());
        assertEquals(company,companyId(group));assertMoney("0",companyAmount(group));
        Long allocationId=allocationId(group,PROJECT),ledger=allocationLedger(group,PROJECT);

        changeLabor(Collections.singletonList(MONTH),Collections.singletonList(PROJECT),
                ()->reviseLabor(fact,PROJECT,"50","0",MONTH,null,"labor-zero"),"工费归零");
        MonthlyResult last=monthly(id);assertEquals("3",last.getVersion());
        assertMoney("100",last.getCompanyAmount());assertMoney("0",last.getProjectAmount());
        assertTrue(last.getAllocations().isEmpty());assertEquals(company,companyId(group));
        assertEquals(allocationId,allocationId(group,PROJECT));assertEquals(ledger,allocationLedger(group,PROJECT));
        assertMoney("0",projectCost(PROJECT));assertMoney("0",ledgerAmount(ledger));
        assertMoney("50",jdbc.queryForObject("SELECT amount FROM project_rework_labor WHERE id=?",BigDecimal.class,fact));
        assertEquals(2,count("project_cost_ledger"));assertEquals(1,count("project_company_cost"));
        List<ProjectMonthlyExpenseHistoryRespVO> history=query.history(group,new PageParam()).getList();
        assertEquals(4,history.size());assertEquals("monthly_expense_recalculate",history.get(0).getActionType());
        assertMoney("100",((Map<?,?>)history.get(0).getBeforeSnapshot().get("monthly")).get("projectAmount"));
        assertMoney("100",((Map<?,?>)history.get(0).getAfterSnapshot().get("monthly")).get("companyAmount"));
    }

    @Test void sameMonthConfirmedRecordsAggregateTo1700AndExpenseTypesStayIndependent() {
        project(PROJECT,"001",USER,TENANT);project(PROJECT+1,"002",USER,TENANT);
        labor(PROJECT+100,PROJECT,"100",MONTH);labor(PROJECT+101,PROJECT+1,"300",MONTH);
        Long first=create("first","manufacturing","1000",MONTH),second=create("second","manufacturing","500",MONTH);
        Long social=create("social","social_insurance","600",MONTH);
        confirm(first,"1000","c1");confirm(second,"500","c2");confirm(social,"600","cs");
        update(first,"1000","1200","u1");
        MonthlyResult result=monthly(first);assertEquals("3",result.getVersion());
        assertMoney("1700",result.getConfirmedTotalAmount());assertMoney("1700",result.getAllocatedTotal());
        assertMoney("425",row(result,PROJECT).getAmount());assertMoney("1275",row(result,PROJECT+1).getAmount());
        assertMoney("1200",query.get(first).getRecord().getTotalAmount());
        assertMoney("500",query.get(second).getRecord().getTotalAmount());
        assertMoney("1700",query.get(second).getRecord().getMonthlyTotalAmount());
        MonthlyResult other=monthly(social);assertEquals("1",other.getVersion());
        assertMoney("150",row(other,PROJECT).getAmount());assertMoney("450",row(other,PROJECT+1).getAmount());
        assertMoney("675",projectCost(PROJECT));assertMoney("2025",projectCost(PROJECT+1));
        assertEquals(4,count("project_monthly_expense_allocation"));assertEquals(6,count("project_cost_ledger"));
        assertEquals(0,count("project_company_cost"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_ledger WHERE tenant_id=? AND source_type LIKE 'monthly_%' AND occur_date<>'2026-10-01'",Integer.class,TENANT));
        ProjectMonthlyExpenseHistoryRespVO change=query.history(Long.valueOf(result.getGroupId()),new PageParam()).getList().get(0);
        assertMoney("1500",((Map<?,?>)change.getBeforeSnapshot().get("monthly")).get("confirmedTotalAmount"));
        assertMoney("1700",((Map<?,?>)change.getAfterSnapshot().get("monthly")).get("confirmedTotalAmount"));
    }

    @Test void confirmationAndUpdateRetriesKeepLatestAmountsVersionsAndFullPayloadIdentity() {
        Long id=create("retry-create","manufacturing","100",MONTH);
        confirm(id,"100","confirm-key");update(id,"100","120","u1");update(id,"120","130","u2");
        List<List<Map<String,Object>>> before=state();
        confirm(id,"100.00","confirm-key");update(id,"100","120.00","u1");
        assertEquals(id,create("retry-create","manufacturing","100.00",MONTH));assertEquals(before,state());
        assertEquals("3",monthly(id).getVersion());assertMoney("130",companyAmount(Long.valueOf(monthly(id).getGroupId())));
        assertThrows(ServiceException.class,()->confirm(id,"130","confirm-key"));
        assertThrows(ServiceException.class,()->update(id,"100","121","u1"));
        Long another=create("another","manufacturing","7",MONTH);
        assertThrows(ServiceException.class,()->confirm(another,"7","confirm-key"));
        assertEquals("pending",query.get(another).getRecord().getStatus());
        assertEquals("3",monthly(id).getVersion());
    }

    @Test void auditFailureRollsBackConfirmationAndSameRequestCanRetry() {
        Long id=create("audit","manufacturing","100",MONTH);List<List<Map<String,Object>>> before=state();
        doThrow(new IllegalStateException("测试注入月费审计失败")).when(audit).createOperationLog(any());
        ServiceException error=assertThrows(ServiceException.class,()->confirm(id,"100","audit-confirm"));
        assertTrue(error.getMessage().startsWith("月度费用确认失败"));assertEquals(before,state());
        reset(audit);confirm(id,"100","audit-confirm");assertEquals("1",monthly(id).getVersion());
        assertMoney("100",monthly(id).getCompanyAmount());
    }

    @Test void projectCostFailureRollsBackConfirmationFactLedgerGroupAndCommand() {
        project(PROJECT,"001",USER,TENANT);labor(PROJECT+100,PROJECT,"10",MONTH);
        Long id=create("project-fail","manufacturing","100",MONTH);List<List<Map<String,Object>>> before=state();
        doThrow(new IllegalStateException("测试注入项目统计失败")).when(stats).recalculateProjectCost(PROJECT);
        assertThrows(ServiceException.class,()->confirm(id,"100","project-confirm"));assertEquals(before,state());
        reset(stats);confirm(id,"100","project-confirm");assertMoney("110",projectCost(PROJECT));
    }

    @Test void companyCostFailureAfterWritingRollsBackConfirmedUpdateAndOriginalSnapshot() {
        Long id=create("company-fail","manufacturing","100",MONTH);confirm(id,"100","company-confirm");
        List<List<Map<String,Object>>> before=state();
        ProjectMonthlyExpenseCompanyCostService target=org.springframework.test.util.AopTestUtils.getUltimateTargetObject(companyCosts);
        assertTrue(mockingDetails(target).isSpy(),"必须对真实公司服务目标spy注入失败，保留外层事务代理");
        try {
            doAnswer(invocation->{invocation.callRealMethod();throw new IllegalStateException("测试注入公司费用保存后失败");})
                    .when(target).sync(anyLong(),anyString(),anyString(),any(BigDecimal.class),anyLong());
            assertThrows(ServiceException.class,()->update(id,"100","120","company-update"));assertEquals(before,state());
        } finally {
            reset(target);
        }
        update(id,"100","120","company-update");assertMoney("120",monthly(id).getCompanyAmount());
    }
    @Test void recalculationAuditFailureRollsBackLaborProjectCompanyAndAllocationTogether() {
        Long id=create("recalc-fail","manufacturing","100",MONTH);confirm(id,"100","recalc-confirm");
        project(PROJECT,"001",USER,TENANT);List<List<Map<String,Object>>> before=state();
        doThrow(new IllegalStateException("测试注入重算审计失败")).when(audit).createOperationLog(any());
        assertThrows(RuntimeException.class,()->changeLabor(Collections.singletonList(MONTH),Collections.singletonList(PROJECT),
                ()->labor(PROJECT+100,PROJECT,"50",MONTH),"测试事务整体回滚"));
        assertEquals(before,state());reset(audit);
        changeLabor(Collections.singletonList(MONTH),Collections.singletonList(PROJECT),
                ()->labor(PROJECT+100,PROJECT,"50",MONTH),"重试真实人工变更");
        assertMoney("150",projectCost(PROJECT));assertMoney("0",monthly(id).getCompanyAmount());
    }

    @Test void monthlyScopeIncludesHiddenSameTenantProjectsWithoutExpandingOrdinaryBasisScope() {
        project(PROJECT,"001",USER,TENANT);labor(PROJECT+100,PROJECT,"100",MONTH);
        project(PROJECT+1,"002",USER+1,TENANT);context(TENANT,USER+1);labor(PROJECT+101,PROJECT+1,"300",MONTH);
        project(PROJECT+2,"003",USER,TENANT+1);context(TENANT+1,USER);labor(PROJECT+102,PROJECT+2,"900",MONTH);
        Long foreign=create("same-key","manufacturing","900",MONTH);confirm(foreign,"900","foreign-confirm");
        context(TENANT,USER);assertEquals(Collections.singletonList(PROJECT),basisIds());
        Long id=create("same-key","manufacturing","100",MONTH);confirm(id,"100","own-confirm");
        MonthlyResult result=monthly(id);assertEquals(2,result.getAllocations().size());
        assertMoney("25",row(result,PROJECT).getAmount());assertMoney("75",row(result,PROJECT+1).getAmount());
        assertEquals(Collections.singletonList(PROJECT),basisIds());
        assertThrows(ServiceException.class,()->query.get(foreign));
        assertThrows(ServiceException.class,()->confirm(foreign,"900","cross-confirm"));
        assertThrows(ServiceException.class,()->update(foreign,"900","1","cross-update"));
        Long group=Long.valueOf(result.getGroupId());context(TENANT+1,USER);
        assertThrows(ServiceException.class,()->query.history(group,new PageParam()));
        assertMoney("900",monthly(foreign).getProjectAmount());
        context(TENANT,USER+99);assertTrue(basis.getMonthlyLaborBasis(MONTH).isEmpty());
        assertEquals(2,query.get(id).getMonthly().getAllocations().size());
        assertTrue(basis.getMonthlyLaborBasis(MONTH).isEmpty());
    }

    @Test void tinyAmountAllocatesFourNonnegativeStableFactsIncludingPositiveBasisZeroRows() {
        for(int i=0;i<4;i++){project(PROJECT+i,"00"+(i+1),USER,TENANT);labor(PROJECT+100+i,PROJECT+i,"1",MONTH);}
        Long id=create("tiny","manufacturing","0.02",MONTH);confirm(id,"0.02","tiny-confirm");
        MonthlyResult result=monthly(id);assertEquals(4,result.getAllocations().size());
        Long group=Long.valueOf(result.getGroupId());List<Long> facts=new ArrayList<>(),ledgers=new ArrayList<>();
        for(int i=0;i<4;i++){
            Allocation row=row(result,PROJECT+i);assertMoney(i<2?"0":"0.01",row.getAmount());
            assertMoney(i<2?"-0.01":"0",row.getTailAdjustment());assertMoney("0.01",row.getRoundedAmount());
            assertMoney("1",row.getBasis());assertTrue(new BigDecimal(row.getAmount()).signum()>=0);
            facts.add(allocationId(group,PROJECT+i));ledgers.add(allocationLedger(group,PROJECT+i));
        }
        assertMoney("0.02",result.getAllocatedTotal());assertMoney("0",result.getCompanyAmount());
        update(id,"0.02","0.04","tiny-up");
        assertNull(jdbc.queryForObject("SELECT tail_project_id FROM project_monthly_expense_group WHERE id=? AND tenant_id=?",Long.class,group,TENANT),
                "无尾差的新结果必须清空真实数据库中的旧尾差项目");
        assertNull(monthly(id).getTailProjectId());assertNull(monthly(id).getTailProjectCode());
        update(id,"0.04","0.02","tiny-back");
        for(int i=0;i<4;i++){
            assertEquals(facts.get(i),allocationId(group,PROJECT+i));assertEquals(ledgers.get(i),allocationLedger(group,PROJECT+i));
            assertMoney(i<2?"1":"1.01",projectCost(PROJECT+i));
        }
        assertEquals(4,count("project_monthly_expense_allocation"));assertEquals(8,count("project_cost_ledger"));
        assertEquals(0,count("project_company_cost"));
    }

    @Test void tailProjectClearsInStoredResultAndSnapshotsAcrossNoTailCompanyAndLaterRecalculation() {
        List<Long> projects=Arrays.asList(PROJECT,PROJECT+1,PROJECT+2);
        for(int i=0;i<3;i++){project(PROJECT+i,"00"+(i+1),USER,TENANT);labor(PROJECT+100+i,PROJECT+i,"1",MONTH);}
        Long id=create("tail-lifecycle","manufacturing","100",MONTH);confirm(id,"100","tail-confirm");
        Long group=Long.valueOf(monthly(id).getGroupId());
        assertEquals(Long.toString(PROJECT),monthly(id).getTailProjectId());
        assertEquals(Long.valueOf(PROJECT),jdbc.queryForObject(
                "SELECT tail_project_id FROM project_monthly_expense_group WHERE id=? AND tenant_id=?",Long.class,group,TENANT));

        update(id,"100","99","tail-clear");
        assertNull(jdbc.queryForObject("SELECT tail_project_id FROM project_monthly_expense_group WHERE id=? AND tenant_id=?",Long.class,group,TENANT),
                "无尾差版本必须实际保存NULL，不能只修改内存或返回快照");
        MonthlyResult noTail=monthly(id);assertNull(noTail.getTailProjectId());assertNull(noTail.getTailProjectCode());
        ProjectMonthlyExpenseHistoryRespVO cleared=query.history(group,new PageParam()).getList().get(0);
        assertEquals(Long.toString(PROJECT),((Map<?,?>)cleared.getBeforeSnapshot().get("monthly")).get("tailProjectId"));
        assertNull(((Map<?,?>)cleared.getAfterSnapshot().get("monthly")).get("tailProjectId"));

        update(id,"99","100","tail-return");assertEquals(Long.toString(PROJECT),monthly(id).getTailProjectId());
        changeLabor(Collections.singletonList(MONTH),projects,()->{
            for(int i=0;i<3;i++)reviseLabor(PROJECT+100+i,PROJECT+i,"1","0",MONTH,null,"tail-zero-"+i);
        },"有尾差月份全部工费归零");
        MonthlyResult company=monthly(id);assertEquals("4",company.getVersion());
        assertNull(company.getTailProjectId());assertNull(company.getTailProjectCode());assertTrue(company.getAllocations().isEmpty());
        assertMoney("100",company.getCompanyAmount());assertMoney("0",company.getProjectAmount());
        assertNull(jdbc.queryForObject("SELECT tail_project_id FROM project_monthly_expense_group WHERE id=? AND tenant_id=?",Long.class,group,TENANT));
        ProjectMonthlyExpenseHistoryRespVO transferred=query.history(group,new PageParam()).getList().get(0);
        assertEquals(Long.toString(PROJECT),((Map<?,?>)transferred.getBeforeSnapshot().get("monthly")).get("tailProjectId"));
        assertNull(((Map<?,?>)transferred.getAfterSnapshot().get("monthly")).get("tailProjectId"));
        assertMoney("100",((Map<?,?>)transferred.getAfterSnapshot().get("monthly")).get("companyAmount"));

        update(id,"100","120","company-after-tail");assertMoney("120",monthly(id).getCompanyAmount());
        changeLabor(Collections.singletonList(MONTH),Collections.singletonList(PROJECT),
                ()->labor(PROJECT+200,PROJECT,"5",MONTH),"归零后再追加工费");
        MonthlyResult last=monthly(id);assertEquals("6",last.getVersion());assertEquals(1,last.getAllocations().size());
        assertNull(last.getTailProjectId());assertMoney("120",last.getProjectAmount());assertMoney("0",last.getCompanyAmount());
        assertMoney("125",projectCost(PROJECT));assertEquals(7L,query.history(group,new PageParam()).getTotal());
        ProjectMonthlyExpenseHistoryRespVO reentered=query.history(group,new PageParam()).getList().get(0);
        assertNull(((Map<?,?>)reentered.getBeforeSnapshot().get("monthly")).get("tailProjectId"));
        assertNull(((Map<?,?>)reentered.getAfterSnapshot().get("monthly")).get("tailProjectId"));
        assertMoney("120",((Map<?,?>)reentered.getBeforeSnapshot().get("monthly")).get("companyAmount"));
        assertMoney("120",((Map<?,?>)reentered.getAfterSnapshot().get("monthly")).get("projectAmount"));
    }
    @Test void concurrentConfirmationsKeepBothRecordsAndOneCurrentGroupResult() throws Exception {
        project(PROJECT,"001",USER,TENANT);labor(PROJECT+100,PROJECT,"10",MONTH);
        Long first=create("concurrent-a","manufacturing","1000",MONTH),second=create("concurrent-b","manufacturing","500",MONTH);
        ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch held=new CountDownLatch(1),release=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean firstRefresh=new java.util.concurrent.atomic.AtomicBoolean(true);
        doAnswer(invocation->{invocation.callRealMethod();if(firstRefresh.compareAndSet(true,false)){
            held.countDown();assertTrue(release.await(10,TimeUnit.SECONDS),"首事务持锁等待超时");}return null;})
                .when(stats).recalculateProjectCost(PROJECT);
        java.util.function.BiFunction<Long,String,Callable<Boolean>> action=(id,amount)->()->{
            context(TENANT,USER);try{confirm(id,amount,"confirm-"+id);return true;}
            finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}};
        try{Future<Boolean>a=pool.submit(action.apply(first,"1000"));assertTrue(held.await(10,TimeUnit.SECONDS));
            Future<Boolean>b=pool.submit(action.apply(second,"500"));boolean waiting=false;
            // 精确隔离库内真实MySQL等待证据；最多50次/5秒，不把仅同时提交当作锁竞争。
            for(int attempt=0;attempt<50;attempt++){
                Integer locksWaiting=jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE=w.ENGINE AND l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID WHERE l.OBJECT_SCHEMA='ph2_041_monthly_expense' AND l.OBJECT_NAME='project_monthly_expense_month_guard'",Integer.class);
                if(locksWaiting!=null && locksWaiting>0){waiting=true;break;}Thread.sleep(100);
            }
            assertTrue(waiting,"必须观察到第二确认真实等待月份守卫锁");assertFalse(b.isDone());release.countDown();
            assertTrue(a.get(30,TimeUnit.SECONDS));assertTrue(b.get(30,TimeUnit.SECONDS));}
        finally{release.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS));reset(stats);}
        assertMoney("1500",monthly(first).getConfirmedTotalAmount());assertEquals("2",monthly(first).getVersion());
        assertMoney("1510",projectCost(PROJECT));assertEquals(1,count("project_monthly_expense_allocation"));
        assertEquals(2,count("project_cost_ledger"));assertEquals(4,count("project_monthly_expense_command"));
    }

    @Test void crossMonthEffectiveLaborRevisionRecalculatesBothConfirmedMonthsOnly() {
        YearMonth next=MONTH.plusMonths(1),untouched=MONTH.plusMonths(2);
        project(PROJECT,"001",USER,TENANT);labor(PROJECT+100,PROJECT,"50",MONTH);
        Long old=create("old-month","manufacturing","100",MONTH),future=create("new-month","manufacturing","200",next);
        Long pending=create("pending-next","manufacturing","900",next),later=create("later","social_insurance","300",untouched);
        confirm(old,"100","confirm-old");confirm(future,"200","confirm-new");confirm(later,"300","confirm-later");
        changeLabor(Arrays.asList(next,MONTH),Collections.singletonList(PROJECT),
                ()->reviseLabor(PROJECT+100,PROJECT,"50","70",MONTH,next,"cross-month"),"已有返工工费更正跨月");
        assertMoney("100",monthly(old).getCompanyAmount());assertMoney("0",monthly(old).getProjectAmount());
        assertMoney("200",monthly(future).getProjectAmount());assertMoney("0",monthly(future).getCompanyAmount());
        assertEquals("2",monthly(old).getVersion());assertEquals("2",monthly(future).getVersion());
        assertEquals("1",monthly(later).getVersion());assertMoney("300",monthly(later).getCompanyAmount());
        assertEquals("pending",query.get(pending).getRecord().getStatus());assertMoney("900",query.get(pending).getRecord().getTotalAmount());
        assertMoney("270",projectCost(PROJECT));assertEquals(Date.valueOf(MONTH.atDay(1)),
                jdbc.queryForObject("SELECT fee_date FROM project_rework_labor WHERE id=?",Date.class,PROJECT+100));
        assertTrue(basis.getMonthlyLaborBasis(MONTH).isEmpty());
        assertMoney("70",basis.getMonthlyLaborBasis(next).get(0).getBasis());
    }

    @Test void zeroTotalConfirmationHasNoFakeCompanyRowAndExistingCompanySourceIsRetainedAtZero() {
        Long id=create("zero-total","manufacturing","0",MONTH);confirm(id,"0","zero-confirm");
        assertMoney("0",monthly(id).getAllocatedTotal());assertEquals(0,count("project_company_cost"));
        update(id,"0","100","zero-up");Long group=Long.valueOf(monthly(id).getGroupId()),company=companyId(group);
        update(id,"100","0","zero-down");assertEquals(company,companyId(group));assertMoney("0",companyAmount(group));
        assertEquals(1,count("project_company_cost"));assertEquals("3",monthly(id).getVersion());
    }

    @Test void monthlyTotalAboveSingleRecordCapacitySucceedsWhenEveryProjectDestinationFits() {
        for(int i=0;i<2;i++){
            project(PROJECT+i,"00"+(i+1),USER,TENANT);
            // 0收入沿现有规则得到0利润率，避免decimal(8,4)利润率干扰本次金额容量验证。
            jdbc.update("UPDATE project_base SET received_amount=0,profit_amount=0,profit_rate=0 WHERE tenant_id=? AND id=?",TENANT,PROJECT+i);
            labor(PROJECT+100+i,PROJECT+i,"1",MONTH);
        }
        String amount="5000000000000000";
        Long first=create("large-a","manufacturing",amount,MONTH),second=create("large-b","manufacturing",amount,MONTH);
        confirm(first,amount,"large-confirm-a");confirm(second,amount,"large-confirm-b");
        MonthlyResult result=monthly(first);assertEquals("2",result.getVersion());
        assertMoney("10000000000000000",result.getConfirmedTotalAmount());
        assertMoney("10000000000000000",result.getAllocatedTotal());assertMoney("0",result.getCompanyAmount());
        assertEquals(2,result.getAllocations().size());
        for(int i=0;i<2;i++){
            assertMoney(amount,row(result,PROJECT+i).getAmount());assertMoney("5000000000000001",projectCost(PROJECT+i));
            assertMoney("-5000000000000001",jdbc.queryForObject("SELECT profit_amount FROM project_base WHERE tenant_id=? AND id=?",BigDecimal.class,TENANT,PROJECT+i));
            assertMoney("0",jdbc.queryForObject("SELECT profit_rate FROM project_base WHERE tenant_id=? AND id=?",BigDecimal.class,TENANT,PROJECT+i));
        }
        assertEquals(2,count("project_monthly_expense_allocation"));assertEquals(4,count("project_cost_ledger"));
        assertEquals(0,count("project_company_cost"));
    }

    @Test void unrepresentableCompanyOrSingleProjectDestinationRejectsAndRollsBackWholeConfirmation() {
        String firstAmount="9999999999999998.99";
        for(boolean projectDestination:Arrays.asList(false,true)){
            YearMonth month=projectDestination?MONTH.plusMonths(1):MONTH;
            String key=projectDestination?"single-project":"company";
            if(projectDestination){
                project(PROJECT,"001",USER,TENANT);
                jdbc.update("UPDATE project_base SET received_amount=0,profit_amount=0,profit_rate=0 WHERE tenant_id=? AND id=?",TENANT,PROJECT);
                labor(PROJECT+100,PROJECT,"1",month);
            }
            Long first=create(key+"-first","manufacturing",firstAmount,month);
            confirm(first,firstAmount,key+"-confirm-first");
            if(projectDestination)assertMoney("9999999999999999.99",projectCost(PROJECT));
            Long second=create(key+"-second","manufacturing","2",month);
            List<List<Map<String,Object>>> before=state();
            ServiceException error=assertThrows(ServiceException.class,()->confirm(second,"2",key+"-confirm-second"));
            assertTrue(error.getMessage().startsWith(projectDestination?"月度费用分摊项目入账失败":"月度费用确认失败"));
            assertEquals(before,state(),"目的地容量不足必须回滚记录、分组、事实、台账、修订及审计");
            assertEquals("pending",query.get(second).getRecord().getStatus());
            assertEquals("1",monthly(first).getVersion());assertMoney(firstAmount,monthly(first).getConfirmedTotalAmount());
        }
    }

    private Long create(String key,String type,String amount,YearMonth month) {
        ProjectMonthlyExpenseCreateReqVO request=new ProjectMonthlyExpenseCreateReqVO();request.setRequestId(key);
        request.setExpenseMonth(month.toString());request.setExpenseType(type);request.setTotalAmount(new BigDecimal(amount));
        return service.create(request,USER,DEPT);
    }
    private void confirm(Long id,String expected,String key) {
        ProjectMonthlyExpenseConfirmReqVO request=new ProjectMonthlyExpenseConfirmReqVO();request.setId(id);
        request.setExpectedTotalAmount(new BigDecimal(expected));request.setRequestId(key);service.confirm(request,USER,DEPT);
    }
    private void update(Long id,String expected,String amount,String key) {
        ProjectMonthlyExpenseUpdateReqVO request=new ProjectMonthlyExpenseUpdateReqVO();request.setId(id);
        request.setExpectedTotalAmount(new BigDecimal(expected));request.setTotalAmount(new BigDecimal(amount));
        request.setRequestId(key);service.update(request,USER,DEPT);
    }
    private void project(long id,String code,long owner,long tenant) {
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,owner_dept_id,received_amount,total_cost_amount,profit_amount,tenant_id) VALUES(?,?,?,'REPAIR','completed',?,?,10000,0,10000,?)",
                id,code,"月费项目"+code,owner,DEPT,tenant);
    }
    private Long labor(long id,long project,String amount,YearMonth month) {
        long tenant=TenantContextHolder.getRequiredTenantId();
        jdbc.update("INSERT INTO project_rework_record(id,project_id,rework_no,round_no,status,cost_amount,start_time,tenant_id) VALUES(?,?,?,1,'rectifying',0,NOW(),?)",id,project,"RW-"+id,tenant);
        jdbc.update("INSERT INTO project_rework_labor(id,project_id,rework_id,amount,fee_date,operator_user_id,request_id,tenant_id) VALUES(?,?,?,?,?,?,?,?)",id,project,id,new BigDecimal(amount),Date.valueOf(month.atDay(1)),USER,"labor-"+id,tenant);
        return posting.post(ProjectCostLedgerPostReqDTO.builder().projectId(project).sourceType("rework_labor").sourceId(id)
                .sourceDocumentId(id).idempotencyKey("rework_labor:"+id).costType("labor").amount(new BigDecimal(amount))
                .occurDate(month.atDay(1)).build());
    }
    private void reviseLabor(long id,long project,String expected,String amount,YearMonth oldMonth,YearMonth newMonth,String key) {
        Long ledger=jdbc.queryForObject("SELECT id FROM project_cost_ledger WHERE tenant_id=? AND source_type='rework_labor' AND source_id=?",Long.class,TENANT,id);
        revisions.revise(ProjectCostRevisionReqDTO.builder().projectId(project).ledgerId(ledger).revisionKey(key)
                .expectedAmount(new BigDecimal(expected)).amount(new BigDecimal(amount)).reason("核对月费核心重算")
                .expectedOccurDate(newMonth==null?null:oldMonth.atDay(1)).occurDate(newMonth==null?null:newMonth.atDay(1)).build());
    }
    private void changeLabor(Collection<YearMonth> months,Collection<Long> projects,Runnable change,String reason) {
        TransactionTemplate transaction=new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.execute(status->{ProjectMonthlyExpenseLockService.LockedScope scope=locks.lockForMonths(months,projects);
            change.run();allocations.recalculateMonths(scope,USER,DEPT,reason);return null;});
    }
    private MonthlyResult monthly(Long id){MonthlyResult result=query.get(id).getMonthly();assertNotNull(result);return result;}
    private Allocation row(MonthlyResult result,long project){return result.getAllocations().stream().filter(row->Long.toString(project).equals(row.getProjectId())).findFirst().orElseThrow(()->new AssertionError("缺少项目分摊明细"));}
    private Long companyId(Long group){return jdbc.queryForObject("SELECT id FROM project_company_cost WHERE tenant_id=? AND source_type='MONTHLY_EXPENSE' AND source_id=?",Long.class,TENANT,group);}
    private BigDecimal companyAmount(Long group){return jdbc.queryForObject("SELECT amount FROM project_company_cost WHERE tenant_id=? AND source_type='MONTHLY_EXPENSE' AND source_id=?",BigDecimal.class,TENANT,group);}
    private Long allocationId(Long group,long project){return jdbc.queryForObject("SELECT id FROM project_monthly_expense_allocation WHERE tenant_id=? AND group_id=? AND project_id=?",Long.class,TENANT,group,project);}
    private Long allocationLedger(Long group,long project){return jdbc.queryForObject("SELECT ledger_id FROM project_monthly_expense_allocation WHERE tenant_id=? AND group_id=? AND project_id=?",Long.class,TENANT,group,project);}
    private BigDecimal ledgerAmount(Long ledger){return jdbc.queryForObject("SELECT amount FROM project_cost_ledger WHERE tenant_id=? AND id=?",BigDecimal.class,TENANT,ledger);}
    private BigDecimal projectCost(long project){return jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE tenant_id=? AND id=?",BigDecimal.class,TENANT,project);}
    private List<Long> basisIds(){return basis.getMonthlyLaborBasis(MONTH).stream().map(ProjectMonthlyExpenseAllocationCalculator.ProjectBasis::getProjectId).collect(Collectors.toList());}
    private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=?",Integer.class,TENANT);}
    private void assertMoney(String expected,Object actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(new BigDecimal(actual.toString())));}
    private void context(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));}
    private List<List<Map<String,Object>>> state(){List<List<Map<String,Object>>> result=new ArrayList<>();
        for(String table:Arrays.asList("project_monthly_expense","project_monthly_expense_group","project_monthly_expense_command",
                "project_monthly_expense_allocation","project_company_cost","project_cost_ledger","project_cost_revision",
                "project_operation_log","project_rework_labor","project_rework_record","project_base"))
            result.add(jdbc.queryForList("SELECT * FROM "+table+" WHERE tenant_id=? ORDER BY id",TENANT));return result;}

    @TestConfiguration(proxyBeanMethods=false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession(){return factory->factory.getBeanDefinition("sqlSessionFactory").setDependsOn("monthlyAllocationInterceptors");}
        @Bean TenantLineInnerInterceptor monthlyAllocationInterceptors(MybatisPlusInterceptor interceptors,DataPermissionRuleHandler handler){
            TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors,tenant,0);return tenant;}
    }
}
