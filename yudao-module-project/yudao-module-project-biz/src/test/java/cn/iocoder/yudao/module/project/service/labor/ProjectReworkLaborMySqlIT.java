package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.config.*;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.quality.*;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** PH2-024：真实MySQL/Mapper/事务/成本/审计/范围；仅远端权限和姓名、索引、履约边界mock。 */
@Import({org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
        cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration.class,
        org.springframework.boot.autoconfigure.aop.AopAutoConfiguration.class,
        ProjectReworkLaborService.class, ProjectReworkServiceImpl.class, ProjectReworkCostRevisionService.class,
        ProjectCostLedgerPostingServiceImpl.class, ProjectCostRevisionServiceImpl.class, ProjectCostLedgerServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
        ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class, ProjectReworkLaborMySqlIT.Configuration.class})
@TestPropertySource(properties={"spring.datasource.url=jdbc:mysql://127.0.0.1:13330/ph2_024_rework_labor?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements={"DELETE FROM project_cost_revision WHERE tenant_id IN (992401,992402)",
        "DELETE FROM project_rework_labor WHERE tenant_id IN (992401,992402)",
        "DELETE FROM project_operation_log WHERE tenant_id IN (992401,992402)",
        "DELETE FROM project_cost_ledger WHERE tenant_id IN (992401,992402)",
        "DELETE FROM project_rework_record WHERE tenant_id IN (992401,992402)",
        "DELETE FROM project_base WHERE tenant_id IN (992401,992402)"}, executionPhase=Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectReworkLaborMySqlIT extends BaseDbUnitTest {
    private static final long TENANT=992401L, PROJECT=99240101L, REWORK=99240102L, USER=2409L;
    @Resource private ProjectReworkLaborService service;
    @Resource private ProjectReworkService reworks;
    @Resource private ProjectReworkCostRevisionService legacy;
    @Resource private javax.sql.DataSource dataSource;
    @Resource private PlatformTransactionManager transactions;
    @Resource private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    @Resource private ProjectReworkRecordMapper records;
    @SpyBean private ProjectOperationLogServiceImpl audit;
    @SpyBean private ProjectCostLedgerPostingServiceImpl posting;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean private PermissionCommonApi permissionApi;
    @MockBean private AdminUserApi userApi;
    @MockBean private ProjectCustomIndexService customIndex;
    @MockBean private ProjectFulfillmentProgressService fulfillment;
    private JdbcTemplate jdbc;
    private final LocalDate firstMonth=LocalDate.now(), nextMonth=LocalDate.now().plusMonths(1);

    @BeforeEach void setup() {
        assertEquals("ph2-024-rework-labor-mysql",System.getenv("PH2_024_CONTAINER"));
        jdbc=new JdbcTemplate(dataSource);
        assertEquals("ph2_024_rework_labor",jdbc.queryForObject("SELECT DATABASE()",String.class));
        com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(objectMapper);
        assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(reworks));
        context(TENANT, USER);
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        when(userApi.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,received_amount,total_cost_amount,tenant_id) VALUES(?,?,'返工实际工费','REPAIR','producing',?,1000,0,?)",PROJECT,"PH2-024",USER,TENANT);
        jdbc.update("INSERT INTO project_rework_record(id,project_id,rework_no,round_no,status,cost_amount,start_time,tenant_id) VALUES(?,?,?,1,'rectifying',0,NOW(),?)",REWORK,PROJECT,"RW-PH2-024",TENANT);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void responseSerializesMaximumAmountAndIdentifiersAsExactText() throws Exception {
        ProjectReworkLaborRespVO row=new ProjectReworkLaborRespVO();row.setId(9223372036854775807L);
        row.setCostAmount(new BigDecimal("9999999999999999.99"));
        com.fasterxml.jackson.databind.JsonNode json=objectMapper.readTree(objectMapper.writeValueAsString(row));
        assertTrue(json.get("costAmount").isTextual());assertEquals("9999999999999999.99",json.get("costAmount").asText());
        assertTrue(json.get("id").isTextual());assertEquals("9223372036854775807",json.get("id").asText());
    }

    @Test void twoMonthsPostImmediatelyAndRevisionChangesOnlyEffectiveFactAndMonth() throws Exception {
        Long first=create("a","100",firstMonth,"十月实际工费");
        Long second=create("b","250",nextMonth,null);
        money("350"); assertEquals(2,count("project_cost_ledger"));
        assertEquals(2,count("project_rework_labor"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_ledger WHERE tenant_id=? AND (source_document_id<>? OR person_id IS NOT NULL OR cost_type<>'labor')",Integer.class,TENANT,REWORK));
        service.reviseLabor(first,USER,revision("r1","100","120",firstMonth,nextMonth.plusMonths(1)));
        money("370");
        assertEquals(new BigDecimal("100.00"),jdbc.queryForObject("SELECT amount FROM project_rework_labor WHERE id=?",BigDecimal.class,first));
        assertEquals(java.sql.Date.valueOf(firstMonth),jdbc.queryForObject("SELECT fee_date FROM project_rework_labor WHERE id=?",java.sql.Date.class,first));
        assertEquals(1,count("project_cost_revision"));
        assertEquals(java.sql.Date.valueOf(firstMonth),jdbc.queryForObject("SELECT before_occur_date FROM project_cost_revision WHERE tenant_id=?",java.sql.Date.class,TENANT));
        assertEquals(java.sql.Date.valueOf(nextMonth.plusMonths(1)),jdbc.queryForObject("SELECT after_occur_date FROM project_cost_revision WHERE tenant_id=?",java.sql.Date.class,TENANT));
        PageResult<ProjectReworkLaborRespVO> page=service.getPage(page());
        assertEquals(2L,page.getTotal());
        ProjectReworkLaborRespVO effective=page.getList().stream().filter(row->row.getId().equals(first)).findFirst().get();
        assertEquals(new BigDecimal("120.00"),effective.getCostAmount());
        assertEquals(nextMonth.plusMonths(1).toString().substring(0,7),effective.getLaborMonth());
        assertNull(effective.getCreatorName());
        assertTrue(objectMapper.writeValueAsString(effective).contains("\"id\":\""+first+"\""));
        assertEquals(second,page.getList().get(0).getId());
    }
    @Test void fullCreatePayloadAndOldRetriesNeverRestoreRevisedValueEvenAfterFinish() {
        Long id=create("same","100",firstMonth,"原始备注");
        assertEquals(id,create("same","100.00",firstMonth,"原始备注"));
        assertThrows(ServiceException.class,()->create("same","100",firstMonth,"不同备注"));
        assertThrows(ServiceException.class,()->create("same","101",firstMonth,"原始备注"));
        assertThrows(ServiceException.class,()->create("same","100",nextMonth,"原始备注"));
        ProjectReworkCostRevisionReqVO rev=revision("first","100","120",firstMonth,nextMonth);
        service.reviseLabor(id,USER,rev);
        service.reviseLabor(id,USER,revision("second","120","140",nextMonth,nextMonth));
        service.reviseLabor(id,USER,rev);
        reworks.finishRework(REWORK,USER,new ProjectReworkFinishReqVO());
        assertEquals(id,create("same","100",firstMonth,"原始备注"));
        money("140"); assertEquals(1,count("project_cost_ledger")); assertEquals(2,count("project_cost_revision"));
        assertEquals(4,count("project_operation_log"));
        assertEquals("pending_recheck",records.selectById(REWORK).getStatus());
    }
    @Test void finishedCannotCreateButCanReviseAndFinishPreservesAttachmentsAndTotal() {
        Long id=create("before","100",firstMonth,null);
        ProjectReworkFinishReqVO request=new ProjectReworkFinishReqVO();
        request.setAttachmentUrls(Collections.singletonList("/proof.png")); request.setRemark("完成整改");
        request.setCustomData(Collections.singletonMap("检查", "合格"));
        reworks.finishRework(REWORK,USER,request);
        ServiceException stopped=assertThrows(ServiceException.class,()->create("after","1",firstMonth,null));
        assertTrue(stopped.getMessage().contains("完成"));
        service.reviseLabor(id,USER,revision("completed","100","120",firstMonth,nextMonth));
        money("120"); assertEquals(1,count("project_rework_labor")); assertEquals(1,count("project_cost_ledger"));
        ProjectReworkRecordDO record=records.selectById(REWORK);
        assertEquals(request.getAttachmentUrls(),record.getAttachmentUrls());
        assertEquals(request.getCustomData(),record.getCustomData()); assertEquals("完成整改",record.getRemark());
        verify(fulfillment).reconcileAfterRework(PROJECT,USER);
    }
    @Test void staleRevisionAndSameKeyDifferentPayloadDoNotWriteAnotherCost() {
        Long id=create("a","100",firstMonth,null);
        service.reviseLabor(id,USER,revision("r1","100","120",firstMonth,nextMonth));
        assertThrows(ServiceException.class,()->service.reviseLabor(id,USER,revision("stale","100","140",firstMonth,nextMonth)));
        assertThrows(ServiceException.class,()->service.reviseLabor(id,USER,revision("r1","100","121",firstMonth,nextMonth)));
        assertThrows(ServiceException.class,()->service.reviseLabor(id,USER,revision("past","120","140",nextMonth,firstMonth.minusDays(1))));
        money("120"); assertEquals(1,count("project_cost_revision")); assertEquals(2,count("project_operation_log"));
    }
    @Test void pendingRectificationAllowsZeroAndExactMaximumButRejectsInvalidAmountOrPastDate() {
        jdbc.update("UPDATE project_rework_record SET status='pending_rectification' WHERE id=?",REWORK);
        for(String invalid:Arrays.asList("-1","0.001","10000000000000000"))
            assertThrows(ServiceException.class,()->create("invalid-"+invalid,invalid,firstMonth,null));
        assertThrows(ServiceException.class,()->create("past","1",firstMonth.minusDays(1),null));
        empty();
        // 金额上限验证使用利润率可保存的财务上下文；低回款溢出另有明确回滚用例。
        jdbc.update("UPDATE project_base SET received_amount=9999999999999999.99 WHERE id=?",PROJECT);
        create("zero","0",firstMonth,null);
        create("max","9999999999999999.99",nextMonth,null);
        money("9999999999999999.99");assertEquals(2,count("project_cost_ledger"));
    }
    @Test void existingProfitRateRangeRejectsHugeCostAtLowReceiptAndRollsBackEveryFact() {
        ServiceException failure=assertThrows(ServiceException.class,()->create("profit-range","9999999999999999.99",firstMonth,null));
        assertTrue(failure.getMessage().startsWith("返工工费上报失败："));
        assertFalse(failure.getMessage().contains("profit_rate"));assertFalse(failure.getMessage().contains("SQL"));
        empty();
        assertEquals(new BigDecimal("1000.00"),jdbc.queryForObject("SELECT received_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT));
        assertEquals(new BigDecimal("0.00"),jdbc.queryForObject("SELECT profit_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT));
    }
    @Test void monthlyReportAndFinishDoNotRepostInitialMaterialOrOutsourcingCosts() {
        for(String[] source:new String[][]{{"process_initial_labor","labor","300"},{"material_requisition","material","40"},{"outsourcing_reconciliation","outsourcing","60"}})
            jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(?,?,?,?,?,?,?)",PROJECT,source[0],REWORK,source[1],source[2],java.sql.Date.valueOf(firstMonth),TENANT);
        create("only-new","100",firstMonth,null);
        reworks.finishRework(REWORK,USER,new ProjectReworkFinishReqVO());
        assertEquals(new BigDecimal("500.00"),jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT));
        assertEquals(new BigDecimal("100.00"),records.selectById(REWORK).getCostAmount());
        assertEquals(4,count("project_cost_ledger"));assertEquals(1,count("project_rework_labor"));
    }
    @Test void postingAndAuditFailuresRollbackFactLedgerParentAndStats() {
        doThrow(new IllegalStateException("内部故障不得泄漏")).when(posting).post(any());
        ServiceException failure=assertThrows(ServiceException.class,()->create("post-fail","100",firstMonth,null));
        assertFalse(failure.getMessage().contains("内部故障"));
        empty(); reset(posting);
        doThrow(new IllegalStateException("内部审计异常")).when(audit).createOperationLog(any());
        assertThrows(ServiceException.class,()->create("audit-fail","100",firstMonth,null)); empty();
    }
    @Test void revisionAuditFailureRollsBackEffectiveValuesAndHistory() {
        Long id=create("a","100",firstMonth,null);
        doThrow(new IllegalStateException("内部审计异常")).when(audit).createOperationLog(any());
        assertThrows(ServiceException.class,()->service.reviseLabor(id,USER,revision("fail","100","120",firstMonth,nextMonth)));
        money("100"); assertEquals(0,count("project_cost_revision")); assertEquals(1,count("project_operation_log"));
        assertEquals(java.sql.Date.valueOf(firstMonth),jdbc.queryForObject("SELECT occur_date FROM project_cost_ledger WHERE tenant_id=?",java.sql.Date.class,TENANT));
    }
    @Test void trueProjectScopeAndTenantRejectReadCreateAndRevision() {
        Long id=create("a","100",firstMonth,null);
        context(TENANT,USER+1);
        assertThrows(ServiceException.class,()->service.getPage(page()));
        assertThrows(ServiceException.class,()->create("hidden","1",firstMonth,null));
        assertThrows(ServiceException.class,()->service.reviseLabor(id,USER+1,revision("hidden","100","120",firstMonth,nextMonth)));
        context(TENANT+1,USER);
        assertThrows(ServiceException.class,()->service.getPage(page()));
        assertThrows(ServiceException.class,()->create("foreign","1",firstMonth,null));
        assertThrows(ServiceException.class,()->service.reviseLabor(id,USER,revision("foreign","100","120",firstMonth,nextMonth)));
        context(TENANT,USER); money("100"); assertEquals(1,count("project_rework_labor"));
    }
    @Test void createWithEarlyRepeatableReadSnapshotSeesCommittedRetryAndCurrentTotal() throws Exception {
        ExecutorService pool=Executors.newSingleThreadExecutor(); CountDownLatch snapshot=new CountDownLatch(1),proceed=new CountDownLatch(1);
        try {
            Future<?> future=pool.submit(()->{context(TENANT,USER); try {
                new TransactionTemplate(transactions).execute(status->{records.selectById(REWORK); snapshot.countDown(); await(proceed);
                    create("same","100",firstMonth,null);create("second","250",nextMonth,null);return null;});
            } finally {clear();}});
            assertTrue(snapshot.await(15,TimeUnit.SECONDS)); create("same","100",firstMonth,null);proceed.countDown(); future.get(25,TimeUnit.SECONDS);
        } finally {proceed.countDown();pool.shutdownNow();}
        money("350");assertEquals(2,count("project_rework_labor"));assertEquals(2,count("project_operation_log"));
    }
    @Test void finishHoldingProjectLockRejectsConcurrentNewCreateAfterItsCommit() throws Exception {
        ExecutorService pool=Executors.newSingleThreadExecutor(); CountDownLatch locked=new CountDownLatch(1),release=new CountDownLatch(1);
        doAnswer(i->{locked.countDown();await(release);return null;}).when(fulfillment).reconcileAfterRework(PROJECT,USER);
        try {
            Future<?> finish=pool.submit(()->{context(TENANT,USER);try {reworks.finishRework(REWORK,USER,new ProjectReworkFinishReqVO());} finally {clear();}});
            assertTrue(locked.await(15,TimeUnit.SECONDS));
            ExecutorService createPool=Executors.newSingleThreadExecutor();
            try {
                Future<ServiceException> creating=createPool.submit(()->{context(TENANT,USER);try{return assertThrows(ServiceException.class,()->create("race","100",firstMonth,null));}finally{clear();}});
                assertThrows(TimeoutException.class,()->creating.get(300,TimeUnit.MILLISECONDS));
                release.countDown(); finish.get(25,TimeUnit.SECONDS);
                assertTrue(creating.get(25,TimeUnit.SECONDS).getMessage().contains("完成"));
            } finally {createPool.shutdownNow();}
        } finally {release.countDown();pool.shutdownNow();}
        assertEquals(0,count("project_rework_labor"));assertEquals(0,count("project_cost_ledger"));
    }
    @Test void createHoldingProjectLockCommitsItsCostBeforeConcurrentFinish() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch posted=new CountDownLatch(1),release=new CountDownLatch(1);
        doAnswer(i->{
            cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO req=i.getArgument(0);
            if("rework_labor_create".equals(req.getActionType())){posted.countDown();await(release);}
            return i.callRealMethod();
        }).when(audit).createOperationLog(any());
        try {
            Future<?> creating=pool.submit(()->{context(TENANT,USER);try{create("race-first","100",firstMonth,null);}finally{clear();}});
            assertTrue(posted.await(15,TimeUnit.SECONDS));
            Future<?> finish=pool.submit(()->{context(TENANT,USER);try{reworks.finishRework(REWORK,USER,new ProjectReworkFinishReqVO());}finally{clear();}});
            assertThrows(TimeoutException.class,()->finish.get(300,TimeUnit.MILLISECONDS));
            release.countDown();creating.get(25,TimeUnit.SECONDS);finish.get(25,TimeUnit.SECONDS);
        } finally {release.countDown();pool.shutdownNow();}
        money("100");assertEquals(1,count("project_rework_labor"));assertEquals(1,count("project_cost_ledger"));
        assertEquals("pending_recheck",records.selectById(REWORK).getStatus());
    }
    @Test void legacySingleCompletedCostStillUsesOriginalAuthorizedRevision() {
        jdbc.update("UPDATE project_rework_record SET status='pending_recheck',cost_amount=200,fee_date=? WHERE id=?",java.sql.Date.valueOf(firstMonth),REWORK);
        jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(?,'rework_record',?,'labor',200,?,?)",PROJECT,REWORK,java.sql.Date.valueOf(firstMonth),TENANT);
        legacy.reviseCost(REWORK,USER,revision("old","200","250",firstMonth,nextMonth));
        moneyLegacy("250"); assertEquals(0,count("project_rework_labor")); assertEquals(1,count("project_cost_revision"));
    }
    @Test void voidedMonthlyReworkRemainsReadableButRejectsNewWritesAndOldSuccessfulRetries() {
        Long id=create("before-void","100",firstMonth,"原始上报");
        ProjectReworkCostRevisionReqVO successful=revision("before-void-revision","100","120",firstMonth,nextMonth);
        service.reviseLabor(id,USER,successful);
        jdbc.update("UPDATE project_rework_record SET status='voided' WHERE id=?",REWORK);
        List<List<Map<String,Object>>> before=storedState();
        PageResult<ProjectReworkLaborRespVO> page=service.getPage(page());
        assertEquals(1L,page.getTotal());assertEquals(new BigDecimal("120.00"),page.getList().get(0).getCostAmount());
        assertEquals("voided",reworks.validateReworkRecord(REWORK).getStatus());
        for(Runnable write:Arrays.<Runnable>asList(
                ()->create("after-void","1",firstMonth,null),
                ()->create("before-void","100",firstMonth,"原始上报"),
                ()->service.reviseLabor(id,USER,revision("after-void-revision","120","140",nextMonth,nextMonth)),
                ()->service.reviseLabor(id,USER,successful))) {
            ServiceException failure=assertThrows(ServiceException.class,write::run);
            assertTrue(failure.getMessage().startsWith("返工工费"));assertTrue(failure.getMessage().contains("已作废"));
            assertEquals(before,storedState(),"作废后包括旧成功重试在内的写请求不得改变任何业务行");
        }
        assertTrue(assertThrows(ServiceException.class,()->reworks.finishRework(REWORK,USER,new ProjectReworkFinishReqVO()))
                .getMessage().startsWith("返工完成失败："));
        assertEquals(before,storedState());money("120");
    }
    @Test void voidedLegacyReworkKeepsItsCostButRejectsOldAndNewCorrectionAndFinish() {
        jdbc.update("UPDATE project_rework_record SET status='pending_recheck',cost_amount=200,fee_date=? WHERE id=?",java.sql.Date.valueOf(firstMonth),REWORK);
        jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,cost_type,amount,occur_date,tenant_id) VALUES(?,'rework_record',?,'labor',200,?,?)",PROJECT,REWORK,java.sql.Date.valueOf(firstMonth),TENANT);
        ProjectReworkCostRevisionReqVO successful=revision("legacy-before-void","200","250",firstMonth,nextMonth);
        legacy.reviseCost(REWORK,USER,successful);
        jdbc.update("UPDATE project_rework_record SET status='voided' WHERE id=?",REWORK);
        List<List<Map<String,Object>>> before=storedState();
        assertEquals("voided",reworks.validateReworkRecord(REWORK).getStatus());
        assertEquals(0L,service.getPage(page()).getTotal());
        assertTrue(assertThrows(ServiceException.class,()->legacy.reviseCost(REWORK,USER,successful)).getMessage().startsWith("返工工费更正失败："));
        assertEquals(before,storedState());
        assertThrows(ServiceException.class,()->legacy.reviseCost(REWORK,USER,revision("legacy-after-void","250","260",nextMonth,nextMonth)));
        assertEquals(before,storedState());
        assertThrows(ServiceException.class,()->reworks.finishRework(REWORK,USER,new ProjectReworkFinishReqVO()));
        assertEquals(before,storedState());moneyLegacy("250");
    }
    private List<List<Map<String,Object>>> storedState() {
        List<List<Map<String,Object>>> rows=new ArrayList<>();
        for(String table:Arrays.asList("project_rework_labor","project_cost_ledger","project_cost_revision","project_operation_log","project_rework_record","project_base"))
            rows.add(jdbc.queryForList("SELECT * FROM "+table+" WHERE tenant_id=? ORDER BY id",TENANT));
        return rows;
    }
    private Long create(String key,String amount,LocalDate date,String remark){ProjectReworkLaborCreateReqVO req=new ProjectReworkLaborCreateReqVO();req.setRequestId(key);req.setCostAmount(new BigDecimal(amount));req.setFeeDate(date);req.setRemark(remark);return service.createLabor(REWORK,USER,req);}
    private ProjectReworkLaborPageReqVO page(){ProjectReworkLaborPageReqVO req=new ProjectReworkLaborPageReqVO();req.setId(REWORK);return req;}
    private ProjectReworkCostRevisionReqVO revision(String key,String before,String after,LocalDate oldDate,LocalDate newDate){ProjectReworkCostRevisionReqVO req=new ProjectReworkCostRevisionReqVO();req.setRequestId(key);req.setReason("核实实际工费");req.setExpectedAmount(new BigDecimal(before));req.setCostAmount(new BigDecimal(after));req.setExpectedFeeDate(oldDate);req.setFeeDate(newDate);return req;}
    private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=?",Integer.class,TENANT);}
    private void empty(){for(String table:Arrays.asList("project_rework_labor","project_cost_ledger","project_operation_log"))assertEquals(0,count(table));money("0");}
    private void money(String amount){moneyLegacy(amount);assertNull(jdbc.queryForObject("SELECT fee_date FROM project_rework_record WHERE id=?",java.sql.Date.class,REWORK));}
    private void moneyLegacy(String amount){BigDecimal expected=new BigDecimal(amount);assertEquals(0,expected.compareTo(jdbc.queryForObject("SELECT cost_amount FROM project_rework_record WHERE id=?",BigDecimal.class,REWORK)));assertEquals(0,expected.compareTo(jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT)));assertEquals(0,expected.compareTo(jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM project_cost_ledger WHERE project_id=?",BigDecimal.class,PROJECT)));}
    private static void await(CountDownLatch latch){try{if(!latch.await(15,TimeUnit.SECONDS))throw new IllegalStateException("等待并发检查点超时");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
    private void context(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));}
    @TestConfiguration(proxyBeanMethods=false) static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession(){return factory->factory.getBeanDefinition("sqlSessionFactory").setDependsOn("laborInterceptors");}
        @Bean TenantLineInnerInterceptor laborInterceptors(MybatisPlusInterceptor interceptors,DataPermissionRuleHandler handler){TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));MyBatisUtils.addInterceptor(interceptors,tenant,0);return tenant;}
    }
}
