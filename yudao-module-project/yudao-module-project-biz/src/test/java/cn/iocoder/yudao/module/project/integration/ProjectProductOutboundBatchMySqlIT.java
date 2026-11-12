package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import cn.iocoder.yudao.module.project.service.material.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectProductOutboundBatchMySqlIT extends ProjectProductOutboundBatchMySqlSupport {
    @Test void missingFifoFactTableReturnsChineseConfirmationFailure(){
        seed("10","2");long id=create(101,11,20,"2");jdbc.execute("DROP TABLE project_stock_batch_consumption");
        ServiceException error=assertThrows(ServiceException.class,()->outbound.confirmProductOutbound(id,30L));
        assertTrue(error.getMessage().contains("成品出库确认")&&error.getMessage().contains("读取"));
        assertEquals("draft",outbound.getProductOutbound(id).getStatus());assertEquals(1,count("project_stock_ledger"));
    }
    @Test void confirmsRestoresAndConsumesAgainWithoutChangingSalesOrHistory() {
        long batch=seed("10","1.23456789"), id=create(101,11,20,"3");
        login(1L,32L);outbound.confirmProductOutbound(id,30L);
        assertEquals("30",jdbc.queryForObject("SELECT creator FROM project_stock_batch_consumption",String.class));
        assertEquals(30L,jdbc.queryForObject("SELECT confirm_user_id FROM project_product_outbound WHERE id=?",Long.class,id));
        assertEquals(1,count("project_stock_batch_consumption"));
        assertDecimal("7",value("remaining_qty",batch));
        assertDecimal("3.70370367",jdbc.queryForObject("SELECT amount FROM project_stock_batch_consumption",BigDecimal.class));
        assertDecimal("2997",jdbc.queryForObject("SELECT amount FROM project_product_outbound_item WHERE outbound_id=?",BigDecimal.class,id));
        List<Map<String,Object>> original=jdbc.queryForList("SELECT * FROM project_stock_batch_consumption");
        outbound.confirmProductOutbound(id,30L);assertEquals(original,jdbc.queryForList("SELECT * FROM project_stock_batch_consumption"));
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1 WHERE id=?",batch);
        SecurityContextHolder.clearContext();outbound.reverseProductOutbound(id,30L,"原单取消");login(1L);
        assertEquals(original,jdbc.queryForList("SELECT * FROM project_stock_batch_consumption"));
        assertDecimal("10",value("remaining_qty",batch));assertDecimal("2",value("effective_unit_price",batch));
        assertEquals("30",jdbc.queryForObject("SELECT creator FROM project_stock_ledger WHERE reverse_flag=1",String.class));
        assertEquals("30",jdbc.queryForObject("SELECT updater FROM project_stock_batch WHERE id=?",String.class,batch));
        assertEquals(30L,jdbc.queryForObject("SELECT operator_user_id FROM project_operation_log WHERE action_type='product_outbound_reverse'",Long.class));
        assertEquals(1,count("project_cost_ledger"));assertDecimal("12.34",jdbc.queryForObject("SELECT amount FROM project_cost_ledger",BigDecimal.class));
        ProjectWarehouseBatchRespVO.Detail detail=query.getBatchDetail("11",String.valueOf(batch));
        assertDecimal("0",new BigDecimal(detail.getConsumedQty()));
        assertNotNull(new org.springframework.beans.BeanWrapperImpl(detail.getConsumptions().get(0)).getPropertyValue("reversal"));
        String before=state();assertThrows(ServiceException.class,()->outbound.reverseProductOutbound(id,30L,"重复"));assertEquals(before,state());
        long next=create(101,11,20,"2");outbound.confirmProductOutbound(next,30L);
        assertDecimal("8",value("remaining_qty",batch));assertDecimal("2",new BigDecimal(query.getBatchDetail("11",String.valueOf(batch)).getConsumedQty()));
    }
    @Test void multiBatchReversePairsEveryOriginalLedgerAndKeepsExactAmounts() {
        long first=seed("2","1.23456789"),second=addBatch("3","3.87654321");
        long id=create(101,11,20,"4");outbound.confirmProductOutbound(id,30L);
        assertEquals(2,count("project_stock_batch_consumption"));assertDecimal("10.22222220",jdbc.queryForObject("SELECT SUM(amount) FROM project_stock_batch_consumption",BigDecimal.class));
        outbound.reverseProductOutbound(id,30L,"取消");
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger r JOIN project_stock_ledger s ON r.reverse_source_id=s.id WHERE r.reverse_flag=1 AND r.change_qty=-s.change_qty AND r.unit_price=s.unit_price AND r.amount=s.amount",Integer.class));
        assertDecimal("2",value("remaining_qty",first));assertDecimal("3",value("remaining_qty",second));
    }
    @ParameterizedTest @ValueSource(strings={"signed","delivered"})
    void signedOrDeliveredCannotReverse(String status){seed("10","2");long id=create(101,11,20,"2");outbound.confirmProductOutbound(id,30L);jdbc.update("UPDATE project_product_outbound SET status=? WHERE id=?",status,id);String before=state();assertThrows(ServiceException.class,()->outbound.reverseProductOutbound(id,30L,"取消"));assertEquals(before,state());}
    @Test void fullDocumentFailureRollsBackBatchBalanceConsumptionAndAudit(){seed("10","2");long id=create(101,11,20,"2","3");String before=state();doThrow(new IllegalStateException("履约失败夹具")).when(fulfillment).reconcileAfterOutbound(101L,30L);assertThrows(IllegalStateException.class,()->outbound.confirmProductOutbound(id,30L));assertEquals(before,state());}
    @Test void reversalFailureRollsBackAllRestoredRows(){seed("10","2");long id=create(101,11,20,"2","3");outbound.confirmProductOutbound(id,30L);String before=state();doThrow(new IllegalStateException("履约失败夹具")).when(fulfillment).reconcileAfterOutbound(101L,30L);assertThrows(IllegalStateException.class,()->outbound.reverseProductOutbound(id,30L,"取消"));assertEquals(before,state());}
    @Test void missingBatchDoesNotUseLegacyStockOrSalesPrice(){seed("10","2");jdbc.update("DELETE FROM project_stock_batch");long id=create(101,11,20,"2");String before=state();ServiceException error=assertThrows(ServiceException.class,()->outbound.confirmProductOutbound(id,30L));assertTrue(error.getMessage().contains("批次"));assertEquals(before,state());}
    @ParameterizedTest @ValueSource(strings={"DELETE FROM project_stock_batch_consumption","UPDATE project_stock_batch_consumption SET deleted=1","UPDATE project_stock_ledger SET amount=999 WHERE direction='out'"})
    void partialOrCorruptFifoNeverFallsBackToLegacy(String corruption){seed("10","2");long id=create(101,11,20,"2");outbound.confirmProductOutbound(id,30L);jdbc.update(corruption);String before=state();assertThrows(ServiceException.class,()->outbound.reverseProductOutbound(id,30L,"取消"));assertEquals(before,state());assertThrows(ServiceException.class,()->outbound.confirmProductOutbound(id,30L));}
    @Test void anotherTenantOrHiddenProjectCannotOperate(){seed("10","2");long id=create(101,11,20,"2");String before=state();login(2L);assertThrows(ServiceException.class,()->outbound.confirmProductOutbound(id,30L));login(1L,31L);assertThrows(ServiceException.class,()->outbound.confirmProductOutbound(id,31L));login(1L);assertEquals(before,state());}
    @ParameterizedTest @ValueSource(strings={"material_id=999","warehouse_code='B'","project_id=102","biz_id=999","biz_item_id=999","direction='out'","change_qty=1","unit_price=999","amount=999","reverse_flag=0","deleted=1","tenant_id=2","creator='0'"})
    void malformedReverseFactFailsQueryInsteadOfCountingAsActive(String corruption){long batch=seed("10","2");long id=create(101,11,20,"2");outbound.confirmProductOutbound(id,30L);outbound.reverseProductOutbound(id,30L,"取消");jdbc.update("UPDATE project_stock_ledger SET "+corruption+" WHERE reverse_source_id IS NOT NULL");ServiceException error=assertThrows(ServiceException.class,()->query.getBatchDetail("11",String.valueOf(batch)));assertTrue(error.getMessage().contains("仓库批次查询失败"));}
    @Test void repeatableReadSnapshotBeforeConfirmationDoesNotDuplicateOrMissFacts(){seed("10","2");long id=create(101,11,20,"2");new TransactionTemplate(tx).execute(status->{jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger",Integer.class);outbound.confirmProductOutbound(id,30L);outbound.confirmProductOutbound(id,30L);return null;});assertEquals(1,count("project_stock_batch_consumption"));}
    @Test void concurrentConfirmSameDocumentPostsOnlyOnce()throws Exception{seed("10","2");long id=create(101,11,20,"2");ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);try{List<Future<?>> jobs=new ArrayList<>();for(int i=0;i<2;i++)jobs.add(pool.submit(()->{login(1L);try{start.await();outbound.confirmProductOutbound(id,30L);}catch(InterruptedException error){throw new AssertionError(error);}finally{cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();SecurityContextHolder.clearContext();}}));start.countDown();for(Future<?> job:jobs)job.get(20,TimeUnit.SECONDS);}finally{pool.shutdownNow();}assertEquals(1,count("project_stock_batch_consumption"));}
    @Test void reverseLedgerFailureRollsBackEarlierBatchRestoration(){seed("10","2");long id=create(101,11,20,"2","3");outbound.confirmProductOutbound(id,30L);String before=state();jdbc.execute("CREATE TRIGGER ph2036_fifo_fail BEFORE INSERT ON project_stock_ledger FOR EACH ROW BEGIN IF NEW.reverse_flag=1 AND NEW.change_qty=3 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='E1 second reversal failure'; END IF; END");ServiceException error=assertThrows(ServiceException.class,()->outbound.reverseProductOutbound(id,30L,"取消"));assertTrue(error.getMessage().contains("冲销"));assertEquals(before,state());}
    @Test void lateRepeatableReadSnapshotSeesCompletedConcurrentConfirmation()throws Exception{seed("10","2");long id=create(101,11,20,"2");ExecutorService pool=Executors.newSingleThreadExecutor();try{new TransactionTemplate(tx).execute(status->{jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger",Integer.class);try{pool.submit(()->{login(1L);try{outbound.confirmProductOutbound(id,30L);}finally{cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();SecurityContextHolder.clearContext();}}).get(20,TimeUnit.SECONDS);}catch(Exception error){throw new AssertionError(error);}outbound.confirmProductOutbound(id,30L);return null;});}finally{pool.shutdownNow();}assertEquals(1,count("project_stock_batch_consumption"));}
    @Test void duplicateReversalAndBrokenSourcePointerFailQuery(){long batch=seed("10","2");long id=create(101,11,20,"2");outbound.confirmProductOutbound(id,30L);outbound.reverseProductOutbound(id,30L,"取消");jdbc.update("UPDATE project_stock_ledger SET reverse_source_id=999999 WHERE reverse_flag=1");assertThrows(ServiceException.class,()->query.getBatchDetail("11",String.valueOf(batch)));}
    @Test void independentProjectsAndMaterialsConfirmConcurrentlyWithoutGapLockFailure()throws Exception{
        seed("10","2");jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(22,'M22','第二物料','件',0,0,1)");
        ProjectStockInitializationReqVO init=req("10","3");init.setMaterialId("22");initialization.confirm(init);
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,tenant_id) VALUES(103,'P103','第二项目',30,7,1)");
        long first=create(101,11,20,"2"),second=create(103,11,22,"2");trace.gate("fifo-independent-1","fifo-independent-2");
        ExecutorService pool=Executors.newFixedThreadPool(2);try{
            Future<?> a=pool.submit(()->{Thread.currentThread().setName("fifo-independent-1");login(1L);outbound.confirmProductOutbound(first,30L);});
            Future<?> b=pool.submit(()->{Thread.currentThread().setName("fifo-independent-2");login(1L);outbound.confirmProductOutbound(second,30L);});
            assertTrue(trace.reached.await(20,TimeUnit.SECONDS),"两独立事务必须都到达真实流水插入");trace.release();a.get(20,TimeUnit.SECONDS);b.get(20,TimeUnit.SECONDS);
        }finally{trace.release();pool.shutdownNow();}assertEquals(2,count("project_stock_batch_consumption"));
        assertEquals(Collections.singleton(java.sql.Connection.TRANSACTION_READ_COMMITTED),trace.isolations.get("fifo-independent-1"));
        assertEquals(Collections.singleton(java.sql.Connection.TRANSACTION_READ_COMMITTED),trace.isolations.get("fifo-independent-2"));
    }
    @Test void partialExistingReversalCannotResumeOrRestoreTwice(){seed("10","2");long id=create(101,11,20,"2","3");outbound.confirmProductOutbound(id,30L);outbound.reverseProductOutbound(id,30L,"取消");jdbc.update("DELETE FROM project_stock_ledger WHERE reverse_flag=1 AND change_qty=3");jdbc.update("UPDATE project_product_outbound SET status='confirmed' WHERE id=?",id);String before=state();assertThrows(ServiceException.class,()->outbound.reverseProductOutbound(id,30L,"重试"));assertEquals(before,state());}
    @Test void explicitEntryIsolationDoesNotPretendToOverrideExistingRepeatableRead(){
        seed("10","2");long id=create(101,11,20,"2");trace.isolations.clear();
        TransactionTemplate outer=new TransactionTemplate(tx);outer.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        outer.execute(status->{outbound.confirmProductOutbound(id,30L);outbound.confirmProductOutbound(id,30L);return null;});
        assertEquals(Collections.singleton(java.sql.Connection.TRANSACTION_REPEATABLE_READ),trace.isolations.get(Thread.currentThread().getName()));
        trace.isolations.clear();outbound.reverseProductOutbound(id,30L,"取消");
        assertEquals(Collections.singleton(java.sql.Connection.TRANSACTION_READ_COMMITTED),trace.isolations.get(Thread.currentThread().getName()));
        assertEquals(1,count("project_stock_batch_consumption"));
    }
    BigDecimal value(String column,long batch){return jdbc.queryForObject("SELECT "+column+" FROM project_stock_batch WHERE id=?",BigDecimal.class,batch);}
}
