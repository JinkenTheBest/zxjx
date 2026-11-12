package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskServiceImpl;
import cn.iocoder.yudao.module.bpm.service.definition.BpmModelService;
import cn.iocoder.yudao.module.bpm.api.event.BpmTaskApproveBeforeEvent;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPurchasePricingReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.flowable.engine.*;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** 专属宿主MySQL：真实Mapper、租户拦截、事务、Flowable及approveTask；权限/节点和服务桥接使用mock。 */
@EnabledIfEnvironmentVariable(named="PH2_PRICING_ISOLATED_DB", matches="true")
@Import({ProjectPurchasePricingService.class, ProjectPlanPurchaseItemService.class,
        ProjectResponseNameAssembler.class, ProjectOperationLogServiceImpl.class, ProjectPurchasePricingMySqlIT.Configuration.class})
@Sql(statements="SELECT 1", executionPhase=Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectPurchasePricingMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 1028028L;
    @Resource private ProjectPurchasePricingService pricing;
    @Resource private ProjectPlanPurchaseItemService purchaseItems;
    @Resource private ProjectPlanApprovalMapper plans;
    @Resource private DataSource dataSource;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private ProcessEngine engine;
    @Resource private TenantLineInnerInterceptor tenantInterceptor;
    @Resource private MybatisPlusInterceptor mybatisInterceptor;
    @SpyBean private ProjectOperationLogServiceImpl operationLogs;
    @MockBean private BpmTaskService tasks;
    @MockBean private BpmProcessInstanceService instances;
    @MockBean private ProjectPurchaseProcessGate gate;
    private JdbcTemplate jdbc;
    private long planId;
    private String instanceId;
    private String taskId;
    private List<Long> rowIds;

    @BeforeAll static void isolated() {
        assertEquals("zxjx-ph2-028-mysql-20261008-resume", System.getenv("PH2_PRICING_CONTAINER"));
    }
    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(TENANT);
        assertSame(tenantInterceptor, mybatisInterceptor.getInterceptors().get(0));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("project_plan_approval"));
        jdbc = new JdbcTemplate(dataSource);
        planId = Math.abs(UUID.randomUUID().getLeastSignificantBits() % 1000000000L) + 1000000L;
        engine.getRepositoryService().createDeployment().tenantId(String.valueOf(TENANT))
                .addString("pricing.bpmn20.xml", xml()).deploy();
        engine.getIdentityService().setAuthenticatedUserId("1");
        ProcessInstance instance = engine.getRuntimeService().startProcessInstanceByKeyAndTenantId("ph2_pricing",
                String.valueOf(planId), Collections.emptyMap(), String.valueOf(TENANT));
        instanceId = instance.getId();
        taskId = engine.getTaskService().createTaskQuery().processInstanceId(instanceId).singleResult().getId();
        jdbc.update("INSERT INTO project_plan_approval(id,plan_no,plan_type,status,process_instance_id,tenant_id) VALUES(?,?,'purchase','processing',?,?)",
                planId, "PH2-028-"+planId, instanceId, TENANT);
        for (int qty : new int[]{3,2}) jdbc.update("INSERT INTO project_plan_purchase_item(plan_approval_id,material_id,owner_type,qty,unit_price,tenant_id) VALUES(?,1,'COMPANY',?,NULL,?)",planId,qty,TENANT);
        rowIds = jdbc.queryForList("SELECT id FROM project_plan_purchase_item WHERE plan_approval_id=? ORDER BY id",Long.class,planId);
        BpmTaskServiceImpl original = new BpmTaskServiceImpl();
        ReflectionTestUtils.setField(original,"taskService",engine.getTaskService());
        when(tasks.getTask(anyString())).thenAnswer(call -> original.getTask(call.getArgument(0)));
        when(tasks.validateTask(anyLong(),anyString())).thenAnswer(call -> original.validateTask(call.getArgument(0),call.getArgument(1)));
        when(instances.getProcessInstance(anyString())).thenAnswer(call -> engine.getRuntimeService().createProcessInstanceQuery()
                .processInstanceId(call.getArgument(0)).includeProcessVariables().singleResult());
        when(gate.isPurchaseUser(1L)).thenReturn(true);
        when(gate.isPurchaseTask(any(),any())).thenReturn(true);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); engine.getIdentityService().setAuthenticatedUserId(null); }

    @Test void persistsExactRowsTotalVariableAndAuditInRealTransaction() {
        pricing.savePricing(1L,2L,request());
        assertEquals(new BigDecimal("3.71"), plans.selectById(planId).getAmount());
        assertEquals(Arrays.asList(new BigDecimal("1.23"),new BigDecimal("0.01")), prices());
        assertEquals(0, ((BigDecimal)engine.getRuntimeService().getVariable(instanceId,"amount")).compareTo(new BigDecimal("3.71")));
        assertEquals(1, auditCount());
        assertNotNull(engine.getTaskService().createTaskQuery().taskId(taskId).singleResult());
        TenantContextHolder.setTenantId(TENANT+1);
        assertNull(plans.selectById(planId));
        assertFalse(pricing.canPricePurchase(1L,taskId,instanceId));
    }

    @Test void auditFailureRollsBackRowsTotalFlowableVariableAndAudit() {
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("专属测试模拟审计失败"); })
                .when(operationLogs).createOperationLog(any());
        assertThrows(ServiceException.class,()->pricing.savePricing(1L,2L,request()));
        verify(operationLogs).createOperationLog(any()); // 必须到达审计后的故障点，不能由更早SQL失败冒充回滚证据。
        assertEquals(Arrays.asList(null,null), prices());
        assertNull(plans.selectById(planId).getAmount());
        assertNull(engine.getRuntimeService().getVariable(instanceId,"amount"));
        assertEquals(0,auditCount());
        assertNotNull(engine.getTaskService().createTaskQuery().taskId(taskId).singleResult());
    }

    @Test void approvalCommittedWhilePricingWaitsForPlanLockRejectsOldTask() throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch pricingReadTask = new CountDownLatch(1);
        when(tasks.getTask(taskId)).thenAnswer(call -> {
            Task task = engine.getTaskService().createTaskQuery().taskId(taskId).singleResult();
            pricingReadTask.countDown(); return task;
        });
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try {
            Future<?> approval=executor.submit(()->{
                TenantContextHolder.setTenantId(TENANT);
                try { new TransactionTemplate(transactionManager).execute(status->{
                    plans.selectByIdForUpdate(planId); locked.countDown();
                    await(pricingReadTask);
                    awaitPricingLockWait();
                    engine.getTaskService().complete(taskId); return null;
                }); } finally { TenantContextHolder.clear(); }
            });
            assertTrue(locked.await(10,TimeUnit.SECONDS));
            assertThrows(ServiceException.class,()->pricing.savePricing(1L,2L,request()));
            approval.get(15,TimeUnit.SECONDS);
            assertEquals(Arrays.asList(null,null),prices()); assertEquals(0,auditCount());
            assertNull(engine.getRuntimeService().getVariable(instanceId,"amount"));
            assertEquals("next",engine.getTaskService().createTaskQuery().processInstanceId(instanceId).singleResult().getTaskDefinitionKey());
        } finally { pricingReadTask.countDown(); executor.shutdownNow(); }
    }

    @Test void approvalCurrentReadSeesPricingCommittedAfterRepeatableReadSnapshot() throws Exception {
        CountDownLatch snapshotRead=new CountDownLatch(1), saved=new CountDownLatch(1);
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try {
            Future<?> approval=executor.submit(()->{
                TenantContextHolder.setTenantId(TENANT);
                try {
                    TransactionTemplate tx=new TransactionTemplate(transactionManager);
                    tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
                    tx.execute(status->{
                        assertNull(plans.selectByProcessInstanceId(instanceId).getAmount());
                        snapshotRead.countDown(); await(saved);
                        ProjectPlanApprovalDO lockedPlan=plans.selectByIdForUpdate(planId);
                        assertEquals(new BigDecimal("3.71"),lockedPlan.getAmount());
                        purchaseItems.validateLockedPricing(planId,lockedPlan.getAmount());
                        return null;
                    });
                } finally { TenantContextHolder.clear(); }
            });
            assertTrue(snapshotRead.await(10,TimeUnit.SECONDS));
            pricing.savePricing(1L,2L,request()); saved.countDown(); approval.get(15,TimeUnit.SECONDS);
        } finally { saved.countDown(); executor.shutdownNow(); }
    }

    @Test void realApproveTaskCannotOverwritePurchaseAmountFromClient() {
        pricing.savePricing(1L,2L,request());
        approveReal(taskId,1L,Collections.singletonMap("amount",new BigDecimal("999")));
        assertAmount("3.71");
        String next=engine.getTaskService().createTaskQuery().processInstanceId(instanceId).singleResult().getId();
        // 下一审批节点仍以同一数据库金额为准。
        approveReal(next,2L,Collections.singletonMap("amount",new BigDecimal("888")));
        assertEquals(new BigDecimal("3.71"),plans.selectById(planId).getAmount());
        List<org.flowable.variable.api.history.HistoricVariableInstance> amounts = engine.getHistoryService()
                .createHistoricVariableInstanceQuery().processInstanceId(instanceId).variableName("amount").list();
        // complete(..., true) 同时记录任务局部变量；流程变量和两个真实任务快照都必须使用权威金额。
        assertEquals(1L, amounts.stream().filter(value -> value.getTaskId() == null).count());
        assertEquals(2L, amounts.stream().filter(value -> value.getTaskId() != null).count());
        amounts.forEach(value -> assertEquals(0, ((BigDecimal)value.getValue()).compareTo(new BigDecimal("3.71"))));
    }

    @Test void nonPurchaseApproveTaskKeepsOriginalClientVariableBehavior() {
        jdbc.update("UPDATE project_plan_approval SET plan_type='other' WHERE id=?",planId);
        approveReal(taskId,1L,Collections.singletonMap("amount",new BigDecimal("999")));
        assertEquals(new BigDecimal("999"),engine.getRuntimeService().getVariable(instanceId,"amount"));
    }

    @Test void realApproveTaskCannotRestoreEarlierInstanceSnapshot() {
        pricing.savePricing(1L,2L,request());
        ProcessInstance earlier=engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(instanceId)
                .includeProcessVariables().singleResult();
        ProjectPurchasePricingReqVO changed=request();
        changed.getItems().get(0).setUnitPrice(new BigDecimal("2"));
        changed.getItems().get(1).setUnitPrice(new BigDecimal("1"));
        pricing.savePricing(1L,2L,changed);
        // 明确注入已读取的真实旧实例快照，独立验证合并策略，不能被引擎乐观锁拒绝掩盖。
        when(instances.getProcessInstance(instanceId)).thenReturn(earlier);
        approveReal(taskId,1L,Collections.emptyMap()); assertAmount("8.00");
    }

    @Test void realApproveTaskCannotRestoreAmountReadBeforePricingLock() throws Exception {
        pricing.savePricing(1L,2L,request());
        CountDownLatch locked=new CountDownLatch(1), instanceRead=new CountDownLatch(1);
        when(instances.getProcessInstance(instanceId)).thenAnswer(call->{
            ProcessInstance snapshot=engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(instanceId)
                    .includeProcessVariables().singleResult();
            if(Thread.currentThread().getName().equals("ph2-028-approval")) instanceRead.countDown();
            return snapshot;
        });
        ExecutorService executor=Executors.newFixedThreadPool(2);
        try {
            Future<?> saver=executor.submit(()->{
                TenantContextHolder.setTenantId(TENANT);
                try {
                    TransactionTemplate tx=new TransactionTemplate(transactionManager);
                    tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
                    tx.execute(status->{
                        plans.selectByIdForUpdate(planId); locked.countDown(); await(instanceRead); awaitPricingLockWait();
                        ProjectPurchasePricingReqVO changed=request();
                        changed.getItems().get(0).setUnitPrice(new BigDecimal("2"));
                        changed.getItems().get(1).setUnitPrice(new BigDecimal("1"));
                        pricing.savePricing(1L,2L,changed); return null;
                    });
                } finally { TenantContextHolder.clear(); }
            });
            assertTrue(locked.await(10,TimeUnit.SECONDS));
            Future<?> approver=executor.submit(()->{
                Thread.currentThread().setName("ph2-028-approval"); TenantContextHolder.setTenantId(TENANT);
                try { approveReal(taskId,1L,Collections.emptyMap()); }
                finally { TenantContextHolder.clear(); }
            });
            saver.get(20,TimeUnit.SECONDS);
            try {
                approver.get(20,TimeUnit.SECONDS);
            } catch (ExecutionException ex) {
                assertTrue(ex.getCause() instanceof org.flowable.common.engine.api.FlowableOptimisticLockingException);
                assertNotNull(engine.getTaskService().createTaskQuery().taskId(taskId).singleResult());
                assertAmount("8.00"); // 引擎并发拒绝时审批必须完整回滚，允许按原办理策略重试。
                approveReal(taskId,1L,Collections.emptyMap());
            }
            assertAmount("8.00");
        } finally { instanceRead.countDown(); executor.shutdownNow(); }
    }

    private void assertAmount(String amount) {
        assertEquals(0,plans.selectById(planId).getAmount().compareTo(new BigDecimal(amount)));
        assertEquals(0,((BigDecimal)engine.getRuntimeService().getVariable(instanceId,"amount")).compareTo(new BigDecimal(amount)));
    }
    private void approveReal(String id,Long userId,Map<String,Object> variables) {
        BpmTaskServiceImpl approval=new BpmTaskServiceImpl();
        ReflectionTestUtils.setField(approval,"taskService",engine.getTaskService());
        ReflectionTestUtils.setField(approval,"runtimeService",engine.getRuntimeService());
        ReflectionTestUtils.setField(approval,"processInstanceService",instances);
        BpmModelService models=mock(BpmModelService.class);
        when(models.getBpmnModelByDefinitionId(anyString())).thenAnswer(call->engine.getRepositoryService().getBpmnModel(call.getArgument(0)));
        ReflectionTestUtils.setField(approval,"modelService",models);
        ProjectPurchaseProcessGate actualGate=mock(ProjectPurchaseProcessGate.class,CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(actualGate,"planApprovalMapper",plans);
        ReflectionTestUtils.setField(actualGate,"purchaseItemService",purchaseItems);
        doAnswer(call -> "price".equals(((Task) call.getArgument(0)).getTaskDefinitionKey()))
                .when(actualGate).isPurchaseTask(any(),any());
        ApplicationEventPublisher publisher=mock(ApplicationEventPublisher.class);
        doAnswer(call->{ actualGate.validateTaskApproval(call.getArgument(0)); return null; })
                .when(publisher).publishEvent(any(BpmTaskApproveBeforeEvent.class));
        ReflectionTestUtils.setField(approval,"applicationEventPublisher",publisher);
        new TransactionTemplate(transactionManager).execute(status->{
            approval.approveTask(userId,new BpmTaskApproveReqVO().setId(id).setReason("采购测试通过").setVariables(variables)); return null;
        });
    }

    private List<BigDecimal> prices() { return jdbc.queryForList("SELECT unit_price FROM project_plan_purchase_item WHERE plan_approval_id=? ORDER BY id",BigDecimal.class,planId); }
    private int auditCount() { return jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE biz_id=? AND action_type='purchase_pricing' AND tenant_id=?",Integer.class,planId,TENANT); }
    private ProjectPurchasePricingReqVO request() {
        ProjectPurchasePricingReqVO request=new ProjectPurchasePricingReqVO(); request.setTaskId(taskId);
        List<ProjectPurchasePricingReqVO.Item> rows=new ArrayList<>();
        for(int index=0;index<2;index++) { ProjectPurchasePricingReqVO.Item row=new ProjectPurchasePricingReqVO.Item(); row.setId(rowIds.get(index)); row.setUnitPrice(new BigDecimal(index==0?"1.23":"0.01")); rows.add(row); }
        request.setItems(rows); return request;
    }
    private static void await(CountDownLatch latch) {
        try { if(!latch.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("并发测试等待超时"); }
        catch(InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException(ex); }
    }
    private void awaitPricingLockWait() {
        for (int attempt=0;attempt<100;attempt++) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits",Integer.class)>0) return;
            try { Thread.sleep(50); }
            catch(InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException(ex); }
        }
        throw new IllegalStateException("未观察到定价等待申请行锁，不能声称并发等待已验证");
    }
    private String xml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" xmlns:flowable=\"http://flowable.org/bpmn\" targetNamespace=\"test\"><process id=\"ph2_pricing\" isExecutable=\"true\"><startEvent id=\"start\"/><sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"price\"/><userTask id=\"price\" flowable:assignee=\"1\"/><sequenceFlow id=\"f2\" sourceRef=\"price\" targetRef=\"next\"/><userTask id=\"next\" flowable:assignee=\"2\"/><sequenceFlow id=\"f3\" sourceRef=\"next\" targetRef=\"end\"/><endEvent id=\"end\"/></process></definitions>";
    }
    @TestConfiguration(proxyBeanMethods=false)
    static class Configuration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor,tenant,0); return tenant;
        }
        @Bean(destroyMethod="close") ProcessEngine processEngine(DataSource dataSource,PlatformTransactionManager manager) {
            SpringProcessEngineConfiguration configuration=new SpringProcessEngineConfiguration();
            configuration.setDataSource(dataSource); configuration.setTransactionManager(manager);
            configuration.setDatabaseSchemaUpdate("true"); configuration.setAsyncExecutorActivate(false);
            return configuration.buildProcessEngine();
        }
        @Bean RuntimeService runtimeService(ProcessEngine engine) { return engine.getRuntimeService(); }
    }
}
