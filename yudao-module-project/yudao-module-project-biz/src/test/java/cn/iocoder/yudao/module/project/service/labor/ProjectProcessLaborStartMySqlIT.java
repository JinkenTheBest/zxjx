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
/** PH2-019：仅连接专用临时库；实际Mapper、事务及成本posting。 */
@Import({org.springframework.boot.autoconfigure.aop.AopAutoConfiguration.class, org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
 cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration.class, ProjectDispatchHistoryServiceImpl.class, ProjectProcessTaskServiceImpl.class, ProjectProcessLaborService.class, ProjectCostLedgerPostingServiceImpl.class,
 ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
 YudaoDataPermissionAutoConfiguration.class, ProjectProcessLaborStartMySqlIT.Configuration.class})
@TestPropertySource(properties={"spring.datasource.url=jdbc:mysql://127.0.0.1:13329/ph2_019_labor?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
 "spring.datasource.username=root","spring.datasource.password=","spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements={"DELETE FROM project_dispatch_history WHERE tenant_id IN (991901,991902)","DELETE FROM project_process_labor WHERE tenant_id IN (991901,991902)",
 "DELETE FROM project_operation_log WHERE tenant_id IN (991901,991902)","DELETE FROM project_cost_ledger WHERE tenant_id IN (991901,991902)",
 "DELETE FROM project_process_task WHERE tenant_id IN (991901,991902)","DELETE FROM project_base WHERE tenant_id IN (991901,991902)"}, executionPhase=Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectProcessLaborStartMySqlIT extends BaseDbUnitTest {
 private static final long TENANT=991901L, PROJECT=99190101L, TASK=99190102L, USER=1809L;
 @Resource private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
 @Resource private ProjectProcessTaskService service;
 @Resource private ProjectProcessLaborService laborService;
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
  System.out.println("PH2-019 Jackson核验：Spring mapper实际可序列化startTime，配置前handler是否同实例="
          + (com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.getObjectMapper() == objectMapper));
  com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(objectMapper);
  assertSame(objectMapper, com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.getObjectMapper());
  assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(laborService),"领域数据权限注解必须经过生产AOP代理");
  System.out.println("PH2-019 AOP核验：工费领域服务经过生产数据权限代理");
  jdbc=new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
  assertEquals("ph2_019_labor",jdbc.queryForObject("SELECT DATABASE()",String.class)); context(TENANT,USER);
  when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
  jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,product_qty,tenant_id) VALUES(?,?,'工序追加测试','PROCESS','producing',?,10,?)",PROJECT,"PH2-019",USER,TENANT);
  jdbc.update("INSERT INTO project_process_task(id,project_id,process_code,process_name,owner_dept_id,owner_user_id,status,initial_labor_amount,target_qty,tenant_id) VALUES(?,?,'P18','工序追加',18,?,'pending',300,10,?)",TASK,PROJECT,USER,TENANT);
  when(adminUserApi.getUser(anyLong())).thenAnswer(i -> new AdminUserRespDTO().setId(i.getArgument(0)).setNickname("人员" + i.getArgument(0)));
  when(deptApi.getDept(anyLong())).thenAnswer(i -> new DeptRespDTO().setId(i.getArgument(0)).setName("部门" + i.getArgument(0)));
 }
 @AfterEach void clear(){TenantContextHolder.clear();SecurityContextHolder.clearContext();}
 private void add(String key,String amount){service.assignProcessTask(TASK,19L,1810L,USER,"追加",new BigDecimal(amount),LocalDate.now().plusDays(2),key);}
 private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id="+TENANT,Integer.class);}
 @Test void startConsumesAccumulatedFactsOnceWithOriginalOwnersAndFutureDates(){
  add("a","100");add("b","50");
  context(TENANT,1810L);service.startProcessTask(TASK,1810L);
  assertEquals(3,count("project_cost_ledger"));assertEquals(3,count("project_process_labor"));
  assertEquals(0,new BigDecimal("450").compareTo(jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger WHERE tenant_id=?",BigDecimal.class,TENANT)));
  assertEquals(USER,jdbc.queryForObject("SELECT person_id FROM project_cost_ledger WHERE source_type='process_initial_labor' AND tenant_id=?",Long.class,TENANT));
  assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_ledger WHERE person_id=1810 AND tenant_id=?",Integer.class,TENANT));
  assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM project_process_labor WHERE ledger_id IS NOT NULL AND occur_date=? AND tenant_id=?",Integer.class,LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")),TENANT));
  assertThrows(ServiceException.class,()->service.startProcessTask(TASK,1810L));
  service.pauseProcessTask(TASK,1810L);service.startProcessTask(TASK,1810L);
  assertEquals(3,count("project_cost_ledger"));
 }
 @Test void rejectedStartHasNoFinancialSideEffects(){
  context(TENANT,USER+1);assertThrows(ServiceException.class,()->service.startProcessTask(TASK,USER+1));
  context(TENANT+1,USER);assertThrows(ServiceException.class,()->service.startProcessTask(TASK,USER));
  context(TENANT,USER);
  jdbc.update("UPDATE project_process_task SET status='finished' WHERE id=?",TASK);
  assertThrows(ServiceException.class,()->service.startProcessTask(TASK,USER));
  jdbc.update("UPDATE project_process_task SET status='pending' WHERE id=?",TASK);
  doThrow(new ServiceException(400,"技术确认失败")).when(technical).validateProjectTechnicalConfirmed(PROJECT);
  assertThrows(ServiceException.class,()->service.startProcessTask(TASK,USER));
  assertEquals(0,count("project_process_labor"));assertEquals(0,count("project_cost_ledger"));
  assertNull(taskMapper.selectById(TASK).getStartTime());
 }
 @Test void auditFailureRollsBackStartTimeStatusFactsAndLedger(){
  doThrow(new IllegalStateException("测试注入：审计失败")).when(audit).createOperationLog(any());
  ServiceException failure=assertThrows(ServiceException.class,()->service.startProcessTask(TASK,USER));
  assertTrue(failure.getMessage().contains("工序开始失败"));
  assertFalse(failure.getMessage().contains("测试注入"));
  assertEquals("pending",taskMapper.selectById(TASK).getStatus());assertNull(taskMapper.selectById(TASK).getStartTime());
  assertEquals(0,count("project_process_labor"));assertEquals(0,count("project_cost_ledger"));
 }
 @Test void historicalPausedResumeDoesNotCreateOrBackfillLabor(){
  jdbc.update("UPDATE project_process_task SET start_time=DATE_SUB(NOW(),INTERVAL 2 MONTH),status='paused',initial_labor_amount=NULL WHERE id=?",TASK);
  service.startProcessTask(TASK,USER);
  assertEquals("in_progress",taskMapper.selectById(TASK).getStatus());
  assertEquals(0,count("project_process_labor"));assertEquals(0,count("project_cost_ledger"));
 }
 @Test void finishRetryAndCrossMonthResumeNeverRepostInitial(){
  service.startProcessTask(TASK,USER);
  LocalDate oldDate=LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).minusMonths(1);
  // 精确模拟上月已经入账的事实快照，只调整本隔离夹具，不回填生产历史。
  jdbc.update("UPDATE project_process_task SET start_time=?,status='paused' WHERE id=?",java.sql.Timestamp.valueOf(oldDate.atTime(10,0)),TASK);
  jdbc.update("UPDATE project_process_labor SET occur_date=? WHERE tenant_id=?",java.sql.Date.valueOf(oldDate),TENANT);
  jdbc.update("UPDATE project_cost_ledger SET occur_date=? WHERE tenant_id=?",java.sql.Date.valueOf(oldDate),TENANT);
  service.startProcessTask(TASK,USER);
  service.supplementProcessTask(TASK,19L,1810L,USER,"本月追加",new BigDecimal("100"),LocalDate.now().plusMonths(2),"current");
  assertEquals(2,count("project_cost_ledger"));
  jdbc.update("UPDATE project_process_task SET progress_percent=100 WHERE id=?",TASK);
  service.finishProcessTask(TASK,USER,Collections.emptyList(),null);
  service.finishProcessTask(TASK,USER,Collections.emptyList(),null);
  assertEquals(2,count("project_cost_ledger"));
  assertEquals(0,new BigDecimal("400").compareTo(jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger WHERE tenant_id=?",BigDecimal.class,TENANT)));
  assertEquals(0,new BigDecimal("300").compareTo(jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger WHERE occur_date=? AND tenant_id=?",BigDecimal.class,java.sql.Date.valueOf(oldDate),TENANT)));
  assertEquals(0,new BigDecimal("100").compareTo(jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger WHERE occur_date=? AND tenant_id=?",BigDecimal.class,java.sql.Date.valueOf(LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"))),TENANT)));
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_ledger WHERE source_type='process_initial_labor' AND occur_date=? AND tenant_id=?",Integer.class,java.sql.Date.valueOf(oldDate),TENANT));
 }
 @Test void postingFailureRollsBackStartAndExistingPendingFacts(){
  add("pending","100");
  doThrow(new IllegalStateException("测试注入：成本汇总失败")).when(stats).recalculateProjectCost(PROJECT);
  ServiceException failure=assertThrows(ServiceException.class,()->service.startProcessTask(TASK,1810L));
  assertTrue(failure.getMessage().contains("失败"));
  assertEquals("pending",taskMapper.selectById(TASK).getStatus());assertNull(taskMapper.selectById(TASK).getStartTime());
  assertEquals(2,count("project_process_labor"));assertEquals(0,count("project_cost_ledger"));
  assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_process_labor WHERE ledger_id IS NOT NULL AND tenant_id=?",Integer.class,TENANT));
 }
 @Test void concurrentStartAndAdditionSerializeWithoutDuplicateFacts() throws Exception {
  ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch ready=new CountDownLatch(2),go=new CountDownLatch(1);
  try{
   Future<?> start=pool.submit(()->{context(TENANT,USER);try{ready.countDown();await(go);service.startProcessTask(TASK,USER);}finally{clear();}});
   Future<?> additional=pool.submit(()->{context(TENANT,USER);try{ready.countDown();await(go);service.supplementProcessTask(TASK,19L,1810L,USER,"并发追加",new BigDecimal("100"),LocalDate.now().plusMonths(2),"concurrent");}finally{clear();}});
   assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();start.get(25,TimeUnit.SECONDS);additional.get(25,TimeUnit.SECONDS);
  }finally{go.countDown();pool.shutdownNow();}
  assertEquals(2,count("project_process_labor"));assertEquals(2,count("project_cost_ledger"));
  assertEquals(0,new BigDecimal("400").compareTo(jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger WHERE tenant_id=?",BigDecimal.class,TENANT)));
 }
 private void await(CountDownLatch latch){try{if(!latch.await(10,TimeUnit.SECONDS))throw new IllegalStateException("并发等待超时");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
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
