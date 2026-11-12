package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;
import static org.mockito.Mockito.*;

/** 真实来源表、库存/FIFO、原冲销应用、Flowable完成回调及同一个Spring事务管理器。 */
class ProjectInboundReversalMySqlIT extends ProjectInboundReversalMySqlSupport {
    @ParameterizedTest @ValueSource(strings={PURCHASE_INBOUND,PRODUCT_INBOUND})
    void submitAndRejectDoNotPostStockAndReapplyKeepsBothHistories(String type) {
        post(type,100,101,20,"10");
        Long first=submit(type,100,"r1","原数量填写错误");assertEquals("processing",state(first));stock("10");
        decide(first,false);assertEquals("rejected",state(first));stock("10");assertEquals(1,count("project_stock_ledger"));
        Long second=submit(type,100,"r2","核对后重新说明原因");assertNotEquals(first,second);assertEquals(2,count("project_inbound_reversal"));
        assertEquals("原数量填写错误",jdbc.queryForObject("SELECT reason FROM project_inbound_reversal WHERE id=?",String.class,first));
        assertNotEquals(process(first),process(second));assertEquals("rejected",state(first));assertEquals("processing",state(second));
    }

    @ParameterizedTest @ValueSource(strings={PURCHASE_INBOUND,PRODUCT_INBOUND})
    void approveUsesOriginalReverseOnceAndKeepsSourceAndAudit(String type) {
        post(type,100,101,20,"10");Long id=submit(type,100,"r1","数量填错");decide(id,true);
        stock("0");assertEquals("approved",state(id));assertEquals("reversed",sourceStatus(type,100));
        assertEquals(2,count("project_stock_ledger"));assertEquals(1,count("project_stock_batch"));
        assertDecimal("0",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch",BigDecimal.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE reverse_flag=1 AND reverse_source_id IS NOT NULL",Integer.class));
        assertTrue(count("project_operation_log")>=3);
        listener.onApplicationEvent(event(id,process(id),2));stock("0");assertEquals(2,count("project_stock_ledger"));
        assertEquals(id,submit(type,100,"r1","数量填错"));
        reject(()->submit(type,100,"r2","再次冲销"));
        if(PRODUCT_INBOUND.equals(type))verify(fulfillment).reconcileAfterInbound(101L,30L);
        else assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_purchase_inbound WHERE status='confirmed'",Integer.class));
    }

    @ParameterizedTest @CsvSource({PURCHASE_INBOUND+",none",PRODUCT_INBOUND+",none",PURCHASE_INBOUND+",other",PRODUCT_INBOUND+",other"})
    void realApprovalKeepsEventOperatorWhenThreadLoginIsMissingOrDifferent(String type,String threadContext) {
        post(type,100,101,20,"10");Long id=submit(type,100,"r1","数量填错");
        if(threadContext.equals("none"))org.springframework.security.core.context.SecurityContextHolder.clearContext();
        else login(1L,32L); // 32沿既有部门7权限；31仍保留无权限夹具。
        try {
            Long threadUser=threadContext.equals("none")?null:32L;
            assertEquals(Long.valueOf(1L),cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId());
            assertEquals(threadUser,cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
            decide(id,true); // 实际Flowable任务完成，事件变量中的操作人仍为30。
            assertEquals(threadUser,cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
            assertEquals("approved",state(id));assertEquals("reversed",sourceStatus(type,100));stock("0");
            assertNotNull(engine.getHistoryService().createHistoricProcessInstanceQuery().processInstanceId(process(id)).singleResult().getEndTime());
            assertEquals(2,count("project_stock_ledger"));
            assertEquals("30",jdbc.queryForObject("SELECT creator FROM project_stock_ledger WHERE reverse_flag=1",String.class));
            assertEquals(Long.valueOf(30L),jdbc.queryForObject("SELECT decision_user_id FROM project_inbound_reversal WHERE id=?",Long.class,id));
            assertEquals("30",jdbc.queryForObject("SELECT updater FROM project_stock_batch",String.class));
            String action=PURCHASE_INBOUND.equals(type)?"purchase_inbound_reverse":"product_inbound_reverse";
            assertEquals(Long.valueOf(30L),jdbc.queryForObject("SELECT operator_user_id FROM project_operation_log WHERE biz_id=100 AND action_type=?",Long.class,action));
            if(PURCHASE_INBOUND.equals(type))assertEquals(Long.valueOf(30L),jdbc.queryForObject("SELECT reverse_user_id FROM project_purchase_inbound WHERE id=100",Long.class));
        } finally { login(1L); }
    }

    @Test void sameRequestReplaysButPendingDifferentRequestAndChangedFactsFail() {
        post(PRODUCT_INBOUND,100,101,20,"10");Long id=submit(PRODUCT_INBOUND,100,"r1","理由");
        assertEquals(id,submit(PRODUCT_INBOUND,100,"r1","理由"));
        reject(()->submit(PRODUCT_INBOUND,100,"r2","新理由"));reject(()->submit(PRODUCT_INBOUND,100,"r1","改写原因"));
        assertEquals(1,count("project_inbound_reversal"));assertEquals(1,engine.getRuntimeService().createProcessInstanceQuery().count());stock("10");
    }

    @Test void pendingConcurrentRequestsCreateOneApplicationAndOneProcess() throws Exception {
        post(PRODUCT_INBOUND,100,101,20,"10");ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        try{List<Future<Boolean>> results=new ArrayList<>();for(int n=0;n<2;n++){final int index=n;results.add(pool.submit(()->{login(1L);start.await();try{submit(PRODUCT_INBOUND,100,"r"+index,"理由");return true;}catch(ServiceException ex){assertTrue(ex.getMessage().contains("待审批"),ex.getMessage());return false;}finally{cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();org.springframework.security.core.context.SecurityContextHolder.clearContext();}}));}
            start.countDown();int success=0;for(Future<Boolean> f:results)if(f.get(20,TimeUnit.SECONDS))success++;assertEquals(1,success);
        }finally{pool.shutdownNow();}assertEquals(1,count("project_inbound_reversal"));assertEquals(1,engine.getRuntimeService().createProcessInstanceQuery().count());stock("10");
    }

    @ParameterizedTest @ValueSource(strings={PURCHASE_INBOUND,PRODUCT_INBOUND})
    void consumedOriginalCannotBeReplacedByOtherBatchStock(String type) {
        post(type,100,101,20,"100");consume("60");post(type,200,201,20,"100");stock("140");
        assertTrue(reject(()->submit(type,100,"r1","申请冲销")).getMessage().contains("已有领用"));assertEquals(0,count("project_inbound_reversal"));stock("140");
    }

    @Test void consumedAfterSubmitRollsBackActualFlowableTaskCompletion() {
        post(PRODUCT_INBOUND,100,101,20,"10");Long id=submit(PRODUCT_INBOUND,100,"r1","理由");consume("1");
        reject(()->{decide(id,true);return null;});assertEquals("processing",state(id));assertEquals("confirmed",sourceStatus(PRODUCT_INBOUND,100));stock("9");
        assertEquals(1,engine.getTaskService().createTaskQuery().processInstanceId(process(id)).count());
        assertNull(engine.getHistoryService().createHistoricProcessInstanceQuery().processInstanceId(process(id)).singleResult().getEndTime());
    }

    @Test void laterReverseLineFailureRollsBackEarlierLineAndEngine() {
        post(PRODUCT_INBOUND,100,101,20,"10");jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(22,'M22','第二物料','件',0,0,1)");
        addLine(PRODUCT_INBOUND,100,102,22,"5");jdbc.update("UPDATE project_product_inbound SET total_qty=15 WHERE id=100");
        // 原批次已形成后添加第二来源仅用于多行夹具；重新按同一事务生成两行真实批次。
        jdbc.update("DELETE FROM project_stock_batch");read(()->service.createForInbound(PRODUCT_INBOUND,100L,11L));
        Long id=submit(PRODUCT_INBOUND,100,"r1","理由");
        jdbc.execute("CREATE TRIGGER ph2036_reversal_fail BEFORE INSERT ON project_stock_ledger FOR EACH ROW BEGIN IF NEW.reverse_flag=1 AND NEW.material_id=22 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-036 second reverse failure'; END IF; END");
        assertThrows(ServiceException.class,()->decide(id,true));stock("10");assertEquals("processing",state(id));assertEquals("confirmed",sourceStatus(PRODUCT_INBOUND,100));
        assertEquals(2,count("project_stock_ledger"));assertDecimal("15",jdbc.queryForObject("SELECT SUM(remaining_qty) FROM project_stock_batch",BigDecimal.class));
        assertEquals(1,engine.getTaskService().createTaskQuery().processInstanceId(process(id)).count());
    }

    @ParameterizedTest @ValueSource(strings={"missingBatch","wrongWarehouse","wrongType","hiddenProject","tenant"})
    void invalidSourceOrInvisibleProjectNeverStartsProcess(String mode) {
        post(PRODUCT_INBOUND,100,101,20,"10");
        if(mode.equals("missingBatch"))jdbc.update("DELETE FROM project_stock_batch");
        if(mode.equals("wrongWarehouse"))jdbc.update("UPDATE project_product_inbound_item SET warehouse_id=12,warehouse_code='B'");
        if(mode.equals("hiddenProject"))jdbc.update("UPDATE project_product_inbound SET project_id=102");
        if(mode.equals("tenant"))login(2L);
        reject(()->submit(mode.equals("wrongType")?PURCHASE_INBOUND:PRODUCT_INBOUND,100,"r1","理由"));
        assertEquals(0,count("project_inbound_reversal"));assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());stock("10");
    }

    @Test void missingProcessConfigurationRejectsSubmitAndUnrelatedEventsNeverReadNewTable() {
        post(PRODUCT_INBOUND,100,101,20,"10");jdbc.update("DELETE FROM project_object_def WHERE object_code='project_inbound_reversal'");
        reject(()->submit(PRODUCT_INBOUND,100,"r1","理由"));assertEquals(0,count("project_inbound_reversal"));
        jdbc.execute("DROP TABLE project_inbound_reversal");trace.sql.clear();
        listener.onApplicationEvent(new BpmProcessInstanceStatusEvent(this).setProcessDefinitionKey("other").setBusinessKey("material_requisition:1").setId("other").setStatus(2));
        assertTrue(trace.sql.stream().noneMatch(sql->sql.contains("project_inbound_reversal")));
    }

    @Test void sharedKeyOtherBusinessIsIgnoredButWrongOwnInstanceOrTenantFails() {
        post(PRODUCT_INBOUND,100,101,20,"10");Long id=submit(PRODUCT_INBOUND,100,"r1","理由");
        BpmProcessInstanceStatusEvent e=event(id,"wrong-instance",2);e.setBusinessKey("material_requisition:"+id);listener.onApplicationEvent(e);
        reject(()->{listener.onApplicationEvent(event(id,"wrong-instance",2));return null;});
        jdbc.update("INSERT INTO project_object_def(object_code,object_name,table_name,object_type,enable_process,default_process_key,status,tenant_id) VALUES('project_inbound_reversal','租户二测试配置','project_inbound_reversal',1,1,'reversal_test',0,2)");
        login(2L);reject(()->{listener.onApplicationEvent(event(id,process(id),2));return null;});login(1L);
        assertEquals("processing",state(id));stock("10");
    }

    @Test void wrongConfiguredProcessCannotTakeOverExistingApplication() {
        post(PRODUCT_INBOUND,100,101,20,"10");Long id=submit(PRODUCT_INBOUND,100,"r1","理由");
        jdbc.update("UPDATE project_object_def SET default_process_key='different_process'");
        BpmProcessInstanceStatusEvent event=event(id,process(id),2).setProcessDefinitionKey("different_process");
        reject(()->{listener.onApplicationEvent(event);return null;});assertEquals("processing",state(id));stock("10");
    }

    @ParameterizedTest @ValueSource(strings={"rebind","disable"})
    void existingRealInstanceStillCompletesAfterProcessConfigurationChanges(String change) {
        post(PRODUCT_INBOUND,100,101,20,"10");Long id=submit(PRODUCT_INBOUND,100,"r1","理由");String originalProcess=process(id);
        if(change.equals("rebind"))jdbc.update("UPDATE project_object_def SET default_process_key='different_process' WHERE object_code='project_inbound_reversal'");
        else jdbc.update("UPDATE project_object_def SET enable_process=0 WHERE object_code='project_inbound_reversal'");
        decide(id,true);
        assertEquals(originalProcess,process(id));
        assertNotNull(engine.getHistoryService().createHistoricProcessInstanceQuery().processInstanceId(originalProcess).singleResult().getEndTime());
        assertEquals("approved",state(id));assertEquals("reversed",sourceStatus(PRODUCT_INBOUND,100));stock("0");
        assertEquals(2,count("project_stock_ledger"));
        assertEquals("reversal_test",jdbc.queryForObject("SELECT process_definition_key FROM project_inbound_reversal WHERE id=?",String.class,id));
    }

    @Test void sharedConfiguredKeyWithOtherBusinessDoesNotQueryMissingApplicationTable() {
        jdbc.execute("DROP TABLE project_inbound_reversal");trace.sql.clear();
        listener.onApplicationEvent(event(1L,"other-instance",2).setBusinessKey("material_requisition:1"));
        assertTrue(trace.sql.stream().noneMatch(sql->sql.contains("project_inbound_reversal")));
    }

    @Test void archivedConsumptionStillBlocksEvenIfRemainingWasRestored() {
        post(PRODUCT_INBOUND,100,101,20,"10");consume("1");jdbc.update("UPDATE project_stock_batch_consumption SET deleted=1");jdbc.update("UPDATE project_stock_batch SET remaining_qty=inbound_qty");
        reject(()->submit(PRODUCT_INBOUND,100,"r1","理由"));assertEquals(0,count("project_inbound_reversal"));
    }

    @Test void synchronousCompletionBindsRealInstanceAndDoesNotOverwriteTerminalState() {
        post(PRODUCT_INBOUND,100,101,20,"10");jdbc.update("UPDATE project_object_def SET default_process_key='reversal_instant'");
        Long id=submit(PRODUCT_INBOUND,100,"r1","理由");assertEquals("approved",state(id));assertNotNull(process(id));stock("0");
        assertEquals("inbound_reversal:"+id,engine.getHistoryService().createHistoricProcessInstanceQuery().processInstanceId(process(id)).singleResult().getBusinessKey());
    }

    @ParameterizedTest @ValueSource(strings={PURCHASE_INBOUND,PRODUCT_INBOUND})
    void sourceLockOrderMatchesExistingBusinessService(String type) {
        post(type,100,101,20,"10");trace.sql.clear();submit(type,100,"r1","理由");
        int project=firstLock("project_base"),document=firstLock(PURCHASE_INBOUND.equals(type)?"project_purchase_inbound":"project_product_inbound");
        assertTrue(project>=0 && document>=0);
        if(PURCHASE_INBOUND.equals(type)){int plan=firstLock("project_plan_approval");assertTrue(document<plan && plan<project,trace.sql.toString());}
        else assertTrue(project<document,trace.sql.toString());
    }
    private int firstLock(String table){
        for(int i=0;i<trace.sql.size();i++){
            String sql=trace.sql.get(i);int from=sql.indexOf(" from ");
            // 只匹配外层查询的首个FROM，权限子查询中出现的表不是本条语句的锁表。
            if(from>=0 && sql.substring(from).startsWith(" from "+table+" ") && sql.contains(" for update"))return i;
        }
        return -1;
    }

    private BpmProcessInstanceStatusEvent event(Long id,String pi,int status){return new BpmProcessInstanceStatusEvent(this).setId(pi).setProcessDefinitionKey("reversal_test").setBusinessKey("inbound_reversal:"+id).setStatus(status).setOperatorUserId(30L).setOriginalReason("同意");}
    private ServiceException reject(java.util.function.Supplier<?> work){ServiceException ex=assertThrows(ServiceException.class,work::get);assertTrue(ex.getMessage().contains("冲销"),ex.getMessage());assertFalse(ex.getMessage().contains("数据库或审批流程操作异常"),"业务拒绝不能由测试库或装配失败冒充："+ex.getMessage());return ex;}
    private String sourceStatus(String type,long id){return jdbc.queryForObject("SELECT status FROM "+(PURCHASE_INBOUND.equals(type)?"project_purchase_inbound":"project_product_inbound")+" WHERE id=?",String.class,id);}
    private void stock(String qty){assertDecimal(qty,jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));}
    private void consume(String qty){fifoService.consume(ProjectStockFifoReqDTO.builder().bizType(MATERIAL_REQUISITION).bizId(900L).projectId(101L).operatorUserId(30L).lines(Collections.singletonList(ProjectStockFifoReqDTO.Line.builder().bizItemId(901L).warehouseId(11L).materialId(20L).qty(new BigDecimal(qty)).build())).build());}
    private void post(String type,long doc,long item,long material,String qty){
        if(PURCHASE_INBOUND.equals(type)){
            jdbc.update("INSERT IGNORE INTO project_plan_approval(id,plan_no,project_id,plan_type,status,applicant_user_id,applicant_dept_id,tenant_id) VALUES(500,'PLAN-500',101,'purchase','approved',30,7,1)");
            jdbc.update("INSERT INTO project_purchase_inbound(id,inbound_no,plan_approval_id,plan_no,project_id,inbound_date,total_qty,status,confirm_user_id,confirm_time,tenant_id) VALUES(?,?,500,'PLAN-500',101,'2026-10-01',?,'confirmed',30,'2026-10-02 10:00:00',1)",doc,"PUR-"+doc,new BigDecimal(qty));
        }else jdbc.update("INSERT INTO project_product_inbound(id,inbound_no,project_id,inbound_date,total_qty,status,confirm_user_id,confirm_time,tenant_id) VALUES(?,?,101,'2026-10-01',?,'confirmed',30,'2026-10-02 10:00:00',1)",doc,"PRD-"+doc,new BigDecimal(qty));
        addLine(type,doc,item,material,qty);read(()->service.createForInbound(type,doc,11L));
    }
    private void addLine(String type,long doc,long item,long material,String qty){
        BigDecimal q=new BigDecimal(qty),p=new BigDecimal("1.50");
        if(PURCHASE_INBOUND.equals(type))jdbc.update("INSERT INTO project_purchase_inbound_item(id,inbound_id,plan_item_id,material_id,warehouse_id,warehouse_code,warehouse_name,material_name,unit,qty,unit_price,amount,tenant_id) VALUES(?,?,?, ?,11,'A','物料库','来源物料','件',?,?,?,1)",item,doc,9000+item,material,q,p,q.multiply(p));
        else jdbc.update("INSERT INTO project_product_inbound_item(id,inbound_id,acceptance_record_id,material_id,warehouse_id,warehouse_code,warehouse_name,product_name,unit,qty,unit_price,amount,tenant_id) VALUES(?,?,800,?,11,'A','物料库','来源物料','件',?,?,?,1)",item,doc,material,q,p,q.multiply(p));
        stockService.increaseStock(ProjectStockAdjustReqDTO.builder().bizType(type).bizId(doc).bizItemId(item).bizNo((PURCHASE_INBOUND.equals(type)?"PUR-":"PRD-")+doc).materialId(material).projectId(101L).warehouseCode("A").unit("件").qty(q).unitPrice(p).amount(q.multiply(p)).operatorUserId(30L).idempotencyKey(type+":"+doc+":"+item).build());
    }
}
