package cn.iocoder.yudao.module.project.service.labor;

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
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.*;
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
import java.util.Collections;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper;
import cn.iocoder.yudao.module.project.service.process.*;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryServiceImpl;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
/** PH2-018：仅连接专用临时库；实际Mapper、事务及成本posting。 */
@Import({org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
 cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration.class, ProjectDispatchHistoryServiceImpl.class, ProjectProcessTaskServiceImpl.class, ProjectProcessLaborService.class, ProjectCostLedgerPostingServiceImpl.class,
 ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
 YudaoDataPermissionAutoConfiguration.class, ProjectProcessLaborMySqlIT.Configuration.class})
@TestPropertySource(properties={"spring.datasource.url=jdbc:mysql://127.0.0.1:13328/ph2_018_labor?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
 "spring.datasource.username=root","spring.datasource.password=","spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements={"DELETE FROM project_dispatch_history WHERE tenant_id IN (991801,991802)","DELETE FROM project_process_labor WHERE tenant_id IN (991801,991802)",
 "DELETE FROM project_operation_log WHERE tenant_id IN (991801,991802)","DELETE FROM project_cost_ledger WHERE tenant_id IN (991801,991802)",
 "DELETE FROM project_process_task WHERE tenant_id IN (991801,991802)","DELETE FROM project_base WHERE tenant_id IN (991801,991802)"}, executionPhase=Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectProcessLaborMySqlIT extends BaseDbUnitTest {
 private static final long TENANT=991801L, PROJECT=99180101L, TASK=99180102L, USER=1809L;
 @Resource private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
 @Resource private ProjectProcessTaskService service;
 @Resource private ProjectProcessTaskMapper taskMapper;
 @Resource private ProjectProcessLaborMapper laborMapper;
 @Resource private SqlSessionFactory sessions;
 @Resource private PlatformTransactionManager transactions;
 @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
 @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
 @MockBean private PermissionCommonApi permissionApi;
 @MockBean private AdminUserApi adminUserApi;
 @Resource private ProjectDispatchHistoryService dispatch;
 @MockBean private DeptApi deptApi;
 @MockBean private ProjectTechnicalPrepareService technical;
 @MockBean private ProjectLifecycleService lifecycle;
 @MockBean private ProjectProcessHandoverService handover;
 @MockBean private ProjectProcessProgressService progress;
 @MockBean private ProjectTemplateDispatchService templateDispatch;
 @MockBean private ProjectAcceptanceApplicationService acceptance;
 @SpyBean private ProjectStatsServiceImpl stats;
 @SpyBean private ProjectOperationLogServiceImpl audit;
 private JdbcTemplate jdbc;
 @BeforeEach void setup(){
  // BaseDbUnitTest中明确连接生产同一ObjectMapper；不删除含实际开始时间的历史快照。
  String sample = assertDoesNotThrow(() -> objectMapper.writeValueAsString(Collections.singletonMap("startTime", java.time.LocalDateTime.of(2026,10,20,1,2,3))));
  assertTrue(sample.contains("startTime"));
  System.out.println("PH2-018 Jackson核验：Spring mapper实际可序列化startTime，配置前handler是否同实例="
          + (com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.getObjectMapper() == objectMapper));
  com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(objectMapper);
  assertSame(objectMapper, com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.getObjectMapper());
  jdbc=new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
  assertEquals("ph2_018_labor",jdbc.queryForObject("SELECT DATABASE()",String.class)); context(TENANT,USER);
  when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
  jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,product_qty,tenant_id) VALUES(?,?,'工序追加测试','PROCESS','producing',?,10,?)",PROJECT,"PH2-018",USER,TENANT);
  jdbc.update("INSERT INTO project_process_task(id,project_id,process_code,process_name,owner_dept_id,owner_user_id,status,initial_labor_amount,target_qty,tenant_id) VALUES(?,?,'P18','工序追加',18,?,'pending',300,10,?)",TASK,PROJECT,USER,TENANT);
  when(adminUserApi.getUser(anyLong())).thenAnswer(i -> new AdminUserRespDTO().setId(i.getArgument(0)).setNickname("人员" + i.getArgument(0)));
  when(deptApi.getDept(anyLong())).thenAnswer(i -> new DeptRespDTO().setId(i.getArgument(0)).setName("部门" + i.getArgument(0)));
 }
 @AfterEach void clear(){TenantContextHolder.clear();SecurityContextHolder.clearContext();}
 private void add(String key,String amount){service.assignProcessTask(TASK,19L,1810L,USER,"追加",new BigDecimal(amount),LocalDate.now().plusDays(2),key);}
 private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id="+TENANT,Integer.class);}
 @Test void pendingAmountsAccumulateAndInitialOwnerDoesNotMove(){
  add("a","100");add("b","50");add("b","50");
  assertEquals(3,count("project_process_labor"));assertEquals(0,count("project_cost_ledger"));
  assertEquals(2,count("project_dispatch_history"));
  assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_process_labor l JOIN project_dispatch_history h ON h.id=l.dispatch_history_id AND h.tenant_id=l.tenant_id WHERE l.kind='additional' AND l.tenant_id=?",Integer.class,TENANT));
  assertEquals(USER,jdbc.queryForObject("SELECT owner_user_id FROM project_process_labor WHERE kind='initial'",Long.class));
  assertEquals(0,new BigDecimal("450").compareTo(jdbc.queryForObject("SELECT total_labor_amount FROM project_process_labor WHERE request_id='b'",BigDecimal.class)));
  assertThrows(ServiceException.class,()->add("b","51"));
 }
 @Test void startedFutureDatePostsTodayAndFailureRollsBackAssignmentFactLedgerAudit(){
  jdbc.update("UPDATE project_process_task SET start_time=DATE_SUB(NOW(),INTERVAL 1 MONTH),status='paused' WHERE id=?",TASK);
  add("started","100");assertEquals(1,count("project_cost_ledger"));
  assertEquals(1,count("project_dispatch_history"));
  assertEquals("人员1810",jdbc.queryForObject("SELECT to_owner_user_name FROM project_dispatch_history WHERE tenant_id=?",String.class,TENANT));
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_process_labor l JOIN project_dispatch_history h ON h.id=l.dispatch_history_id AND h.tenant_id=l.tenant_id WHERE l.request_id='started' AND h.to_owner_user_id=1810 AND h.to_owner_dept_id=19 AND h.operator_user_id=? AND l.tenant_id=?",Integer.class,USER,TENANT));
  Long historyId=jdbc.queryForObject("SELECT id FROM project_dispatch_history WHERE tenant_id=?",Long.class,TENANT);
  assertEquals(1810L,dispatch.getDispatchHistory(historyId).getToOwnerUserId());
  assertEquals("追加",dispatch.getDispatchHistory(historyId).getReason());
  assertNotNull(taskMapper.selectById(TASK).getStartTime());
  assertNotNull(dispatch.getDispatchHistory(historyId).getBeforeSnapshot().get("startTime"));
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_dispatch_history WHERE id=? AND JSON_EXTRACT(before_snapshot,'$.startTime') IS NOT NULL",Integer.class,historyId));
  assertEquals(LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")),jdbc.queryForObject("SELECT occur_date FROM project_cost_ledger WHERE tenant_id=?",java.sql.Date.class,TENANT).toLocalDate());
  assertEquals(1810L,jdbc.queryForObject("SELECT person_id FROM project_cost_ledger WHERE tenant_id=?",Long.class,TENANT));
  doThrow(new IllegalStateException("测试注入：审计失败")).when(audit).createOperationLog(any());
  assertThrows(RuntimeException.class,()->service.assignProcessTask(TASK,20L,1811L,USER,"失败",BigDecimal.TEN,LocalDate.now(),"fail"));
  assertEquals(1810L,taskMapper.selectById(TASK).getOwnerUserId());assertEquals(2,count("project_process_labor"));assertEquals(1,count("project_cost_ledger"));
  assertEquals(1,count("project_dispatch_history"));assertEquals(1,count("project_operation_log"));
  assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_dispatch_history WHERE to_owner_user_id=1811 AND tenant_id=?",Integer.class,TENANT));
 }
 @Test void lockAfterOldSnapshotSeesCommittedRetryAndIndependentAddition() throws Exception {
  ExecutorService pool=Executors.newSingleThreadExecutor();CountDownLatch snapshot=new CountDownLatch(1),proceed=new CountDownLatch(1);
  try{
   Future<?> concurrent=pool.submit(()->{context(TENANT,USER);try{
    new TransactionTemplate(transactions).execute(status->{taskMapper.selectById(TASK);snapshot.countDown();
     try{if(!proceed.await(15,TimeUnit.SECONDS))throw new IllegalStateException("等待超时");}catch(InterruptedException e){throw new RuntimeException(e);}
     add("same","100");add("second","50");return null;});
   }finally{clear();}});
   assertTrue(snapshot.await(15,TimeUnit.SECONDS)); add("same","100");proceed.countDown();concurrent.get(25,TimeUnit.SECONDS);
  }finally{proceed.countDown();pool.shutdownNow();}
  assertEquals(3,count("project_process_labor"));
  assertEquals(0,new BigDecimal("450").compareTo(jdbc.queryForObject("SELECT total_labor_amount FROM project_process_labor WHERE request_id='second'",BigDecimal.class)));
 }
 @Test void withdrawalAndReassignmentPreserveFirstOwner(){
  service.withdrawProcessTask(TASK,USER,"撤回");
  add("after-withdraw","50");
  assertEquals(USER,jdbc.queryForObject("SELECT owner_user_id FROM project_process_labor WHERE kind='initial'",Long.class));
  assertEquals(2,count("project_process_labor"));assertEquals(0,count("project_cost_ledger"));
 }
 @Test void projectPermissionAndTenantIsolationRejectWithoutFacts(){
  context(TENANT,USER+9);assertThrows(ServiceException.class,()->add("hidden","1"));
  context(TENANT+1,USER);assertThrows(ServiceException.class,()->add("foreign","1"));assertEquals(0,count("project_process_labor"));
 }
    private void context(long tenant, long user) {
        TenantContextHolder.setTenantId(tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()), null, Collections.emptyList()));
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession() { return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("laborInterceptors"); }
        @Bean DeptDataPermissionRule deptRule(PermissionCommonApi api) {
            DeptDataPermissionRule rule = new DeptDataPermissionRule(api); rule.addUserColumn("project_base", "owner_user_id"); rule.addDeptColumn("project_base", "owner_dept_id"); return rule;
        }
        @Bean TenantLineInnerInterceptor laborInterceptors(MybatisPlusInterceptor interceptors, DataPermissionRuleHandler handler) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors, tenant, 0); MyBatisUtils.addInterceptor(interceptors, new DataPermissionInterceptor(handler), 1); return tenant;
        }
    }
}
