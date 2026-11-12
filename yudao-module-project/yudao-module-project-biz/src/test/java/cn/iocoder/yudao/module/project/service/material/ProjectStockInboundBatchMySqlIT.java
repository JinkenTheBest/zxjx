package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;

/** 来源主单/行用真实表夹具；库存、批次、FIFO及追溯用实际服务，不代表原入库整应用已联验。 */
class ProjectStockInboundBatchMySqlIT extends ProjectStockInboundBatchMySqlSupport {
    @ParameterizedTest @ValueSource(strings={PURCHASE_INBOUND,PRODUCT_INBOUND})
    void originalSourceLedgerAndBatchStayLinkedWithoutASecondStockPosting(String type) {
        Long id=post(type,100,101,11,20,"3","1.50","2026-09-30","2026-10-20 12:30:00").get(0);
        ProjectStockBatchDO batch=batchTrace.traceBatch(11L,id).getBatch();
        assertEquals(type,batch.getSourceType());assertEquals(Long.valueOf(100),batch.getSourceDocumentId());assertEquals(Long.valueOf(101),batch.getSourceId());
        assertEquals(PURCHASE_INBOUND.equals(type)?Long.valueOf(9101):null,batch.getPurchasePlanItemId());
        assertEquals(LocalDateTime.of(2026,9,30,0,0),batch.getInboundTime());
        assertEquals("来源物料",batch.getMaterialName());assertEquals("件",batch.getUnit());assertEquals("77",batch.getCreator());
        assertDecimal("3",batch.getInboundQty());assertDecimal("3",batch.getRemainingQty());
        assertDecimal("1.5",batch.getOriginalUnitPrice());assertDecimal("1.5",batch.getEffectiveUnitPrice());assertEquals(Integer.valueOf(0),batch.getPriceVersion());
        assertEquals(1,count("project_stock_ledger"));assertEquals(1,count("project_stock_batch"));assertStock(20,"3");
        assertEquals(id,batchTrace.traceSource(11L,type,101L).getBatch().getId());
        assertEquals(Long.valueOf(101),jdbc.queryForObject("SELECT biz_item_id FROM project_stock_ledger WHERE id=?",Long.class,batch.getStockLedgerId()));
    }

    @ParameterizedTest @ValueSource(strings={PURCHASE_INBOUND,PRODUCT_INBOUND})
    void generatedBatchFlowsThroughRealFifoAndBothTraceDirections(String type) {
        Long id=post(type,100,101,11,20,"4","1.25","2026-10-01","2026-10-02 12:00:00").get(0);
        ProjectStockFifoResultDTO result=fifoService.consume(outbound("3"));
        assertDecimal("3.75",result.getTotalAmount());assertStock(20,"1");
        ProjectStockBatchTraceDTO byBatch=batchTrace.traceBatch(11L,id);
        List<ProjectStockBatchTraceDTO> byLine=batchTrace.traceBusinessLine(11L,MATERIAL_REQUISITION,900L,901L);
        assertEquals(1,byLine.size());assertEquals(byBatch,byLine.get(0));assertEquals(1,byBatch.getConsumptions().size());
        assertDecimal("3",byBatch.getConsumptions().get(0).getQty());assertDecimal("1.25",byBatch.getConsumptions().get(0).getUnitPrice());
        assertDecimal("3.75",byBatch.getConsumptions().get(0).getAmount());
        assertEquals(result.getLines().get(0).getAllocations().get(0).getStockLedgerId(),byBatch.getConsumptions().get(0).getStockLedgerId());
    }

    @Test void backdatedSeptemberSourceConfirmedLaterStillConsumesBeforeOctober() {
        Long october=post(PURCHASE_INBOUND,100,101,11,20,"30","3","2026-10-01","2026-10-01 10:00:00").get(0);
        Long september=post(PRODUCT_INBOUND,200,201,11,20,"20","1.5","2026-09-30","2026-10-20 10:00:00").get(0);
        assertTrue(september>october);
        ProjectStockFifoResultDTO result=fifoService.consume(outbound("30"));
        assertEquals(september,result.getLines().get(0).getAllocations().get(0).getBatchId());assertDecimal("60",result.getTotalAmount());
        assertDecimal("0",remaining(september));assertDecimal("20",remaining(october));assertStock(20,"20");
    }

    @Test void replayPreservesConsumedQuantityAndRevisedEffectivePrice() {
        List<Long> ids=post(PRODUCT_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        fifoService.consume(outbound("1"));jdbc.update("UPDATE project_stock_batch SET effective_unit_price=9,price_version=1");
        assertEquals(ids,read(()->service.createForInbound(PRODUCT_INBOUND,100L,11L)));
        ProjectStockBatchDO batch=batchTrace.traceBatch(11L,ids.get(0)).getBatch();
        assertDecimal("2",batch.getRemainingQty());assertDecimal("1.5",batch.getOriginalUnitPrice());assertDecimal("9",batch.getEffectiveUnitPrice());assertEquals(Integer.valueOf(1),batch.getPriceVersion());
        assertStock(20,"2");assertEquals(2,count("project_stock_ledger"));assertEquals(1,count("project_stock_batch"));
    }

    @ParameterizedTest @ValueSource(strings={"warehouse","material","tenant","price","quantity","amount","missingItem","missingDocument","status","date"})
    void mismatchedSourceIsRejectedBeforeBatchCreation(String mismatch) {
        postedSource(PRODUCT_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        if(mismatch.equals("warehouse"))jdbc.update("UPDATE project_product_inbound_item SET warehouse_id=12,warehouse_code='B'");
        if(mismatch.equals("material")){secondMaterial();jdbc.update("UPDATE project_product_inbound_item SET material_id=22");}
        if(mismatch.equals("tenant"))jdbc.update("UPDATE project_product_inbound_item SET tenant_id=2");
        if(mismatch.equals("price"))jdbc.update("UPDATE project_product_inbound_item SET unit_price=2");
        if(mismatch.equals("quantity"))jdbc.update("UPDATE project_product_inbound_item SET qty=2");
        if(mismatch.equals("amount"))jdbc.update("UPDATE project_product_inbound_item SET amount=99");
        if(mismatch.equals("missingItem"))jdbc.update("DELETE FROM project_product_inbound_item");
        if(mismatch.equals("missingDocument"))jdbc.update("DELETE FROM project_product_inbound");
        if(mismatch.equals("status"))jdbc.update("UPDATE project_product_inbound SET status='draft'");
        if(mismatch.equals("date")){jdbc.execute("ALTER TABLE project_product_inbound MODIFY inbound_date DATE NULL");jdbc.update("UPDATE project_product_inbound SET inbound_date=NULL");}
        reject(()->service.createForInbound(PRODUCT_INBOUND,100L,11L),"入库来源批次");
        assertEquals(0,count("project_stock_batch"));assertStock(20,"3");assertEquals(1,count("project_stock_ledger"));
    }

    @ParameterizedTest @ValueSource(strings={"missing","price","quantity","amount","project","reverse","item"})
    void missingOrMismatchedOriginalLedgerRejects(String mismatch) {
        postedSource(PURCHASE_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        if(mismatch.equals("missing"))jdbc.update("DELETE FROM project_stock_ledger");
        if(mismatch.equals("price"))jdbc.update("UPDATE project_stock_ledger SET unit_price=2");
        if(mismatch.equals("quantity"))jdbc.update("UPDATE project_stock_ledger SET change_qty=2");
        if(mismatch.equals("amount"))jdbc.update("UPDATE project_stock_ledger SET amount=99");
        if(mismatch.equals("project"))jdbc.update("UPDATE project_stock_ledger SET project_id=101");
        if(mismatch.equals("reverse"))jdbc.update("UPDATE project_stock_ledger SET reverse_flag=1");
        if(mismatch.equals("item"))jdbc.update("UPDATE project_stock_ledger SET biz_item_id=999");
        reject(()->service.createForInbound(PURCHASE_INBOUND,100L,11L),"入库来源批次");assertEquals(0,count("project_stock_batch"));assertStock(20,"3");
    }

    @Test void oldTwoDecimalSourceAmountIsRejectedAndStockTransactionRollsBack() {
        ServiceException ex=assertThrows(ServiceException.class,()->post(PRODUCT_INBOUND,100,101,11,20,"0.3333","1.5","2026-10-01","2026-10-02 10:00:00"));
        assertTrue(ex.getMessage().contains("精度"),ex.getMessage());assertEmptyPosting();assertEquals(0,count("project_product_inbound"));
    }

    @Test void eightDigitSourcePriceRequiresExplicitFuturePrecisionSimulation() {
        // 仅此专属容器模拟未来来源列精度；当前仓库来源字段迁移和原应用精度修改未完成。
        futureSourcePrecision();
        Long id=post(PRODUCT_INBOUND,100,101,11,20,"3","1.23456789","2026-10-01","2026-10-02 10:00:00").get(0);
        assertDecimal("1.23456789",batchTrace.traceBatch(11L,id).getBatch().getOriginalUnitPrice());
        ProjectStockFifoResultDTO result=fifoService.consume(outbound("3"));
        assertDecimal("3.70370367",result.getTotalAmount());assertDecimal("3.70",result.getBookingAmount());
        assertDecimal("3.70370367",batchTrace.traceBatch(11L,id).getConsumptions().get(0).getAmount());
    }

    @Test void acceptedZeroPriceIsTakenFromSourceWithoutReferencePriceFallback() {
        jdbc.update("UPDATE project_material SET reference_price=99 WHERE id=20");
        Long id=post(PRODUCT_INBOUND,100,101,11,20,"3","0","2026-10-01","2026-10-02 10:00:00").get(0);
        assertDecimal("0",batchTrace.traceBatch(11L,id).getBatch().getOriginalUnitPrice());
    }

    @Test void batchInsertFailureRollsBackSourceRowsStockAndLedger() {
        jdbc.execute("CREATE TRIGGER ph2036_batch_fail BEFORE INSERT ON project_stock_batch FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected batch failure'");
        ServiceException ex=assertThrows(ServiceException.class,()->post(PURCHASE_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00"));
        assertTrue(ex.getMessage().contains("已取消操作"));assertEmptyPosting();assertEquals(0,count("project_purchase_inbound"));assertEquals(0,count("project_purchase_inbound_item"));
    }

    @Test void secondBatchFailureRollsBackBothRealStockPostings() {
        secondMaterial();jdbc.execute("CREATE TRIGGER ph2036_batch_fail BEFORE INSERT ON project_stock_batch FOR EACH ROW BEGIN IF NEW.source_id=102 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='second batch failed'; END IF; END");
        assertThrows(ServiceException.class,()->read(()->{
            source(PRODUCT_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
            sourceItem(PRODUCT_INBOUND,100,102,11,22,"2","2");jdbc.update("UPDATE project_product_inbound SET total_qty=5");
            increase(PRODUCT_INBOUND,100,101,11,20,"3","1.5");increase(PRODUCT_INBOUND,100,102,11,22,"2","2");
            return service.createForInbound(PRODUCT_INBOUND,100L,11L);
        }));
        assertEmptyPosting();assertDecimal("0",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=22",BigDecimal.class));assertEquals(0,count("project_product_inbound_item"));
    }

    @Test void requiresExistingTransactionAndKnownSourceType() {
        assertThrows(IllegalTransactionStateException.class,()->service.createForInbound(PRODUCT_INBOUND,100L,11L));
        reject(()->service.createForInbound(PRODUCT_OUTBOUND,100L,11L),"来源类型");assertEmptyPosting();
    }

    @Test void hiddenProjectSourceRemainsUsableInternallyWhilePublicLedgerStaysFiltered() {
        postedSource(PURCHASE_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        Long ledger=jdbc.queryForObject("SELECT id FROM project_stock_ledger",Long.class);assertNull(read(()->publicLedgers.selectById(ledger)));
        login(1L,31L);Long id=read(()->service.createForInbound(PURCHASE_INBOUND,100L,11L)).get(0);
        assertEquals(ledger,batchTrace.traceBatch(11L,id).getBatch().getStockLedgerId());assertNull(read(()->publicLedgers.selectById(ledger)));
    }

    @Test void anotherTenantCannotUseSourceOrWarehouse() {
        postedSource(PRODUCT_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        login(2L);reject(()->service.createForInbound(PRODUCT_INBOUND,100L,14L),"来源");assertEquals(0,count("project_stock_batch"));assertStock(20,"3");
    }

    @Test void internalSourceMapperCannotBypassTenantPluginWithForgedTenantParameter() {
        post(PURCHASE_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        post(PRODUCT_INBOUND,200,201,11,20,"2","2","2026-10-02","2026-10-03 10:00:00");
        login(2L);read(()->{
            assertTrue(sourceFacts.lockPurchaseSources(1L,100L).isEmpty());assertTrue(sourceFacts.lockProductSources(1L,200L).isEmpty());
            assertTrue(sourceFacts.lockLedgers(1L,PURCHASE_INBOUND,100L).isEmpty());assertTrue(sourceFacts.lockBatches(1L,PRODUCT_INBOUND,200L).isEmpty());return null;
        });assertStock(20,"5");assertEquals(2,count("project_stock_batch"));
    }

    @Test void replayChecksOriginalSourceInsteadOfSilentlyKeepingCorruption() {
        post(PRODUCT_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        jdbc.update("UPDATE project_stock_batch SET original_unit_price=9");reject(()->service.createForInbound(PRODUCT_INBOUND,100L,11L),"不一致");
        assertEquals(1,count("project_stock_batch"));assertStock(20,"3");
    }

    @Test void lockOrderIsSourceThenWarehouseMaterialBalanceLedgerAndBatch() {
        postedSource(PRODUCT_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");trace.sql.clear();
        read(()->service.createForInbound(PRODUCT_INBOUND,100L,11L));
        int source=index("project_product_inbound","for update"),warehouse=index("project_warehouse","for share"),material=index("project_material","for update"),balance=index("project_stock_balance","for update"),ledger=index("project_stock_ledger","for update"),batch=index("project_stock_batch ","for update");
        assertTrue(source>=0&&warehouse>source&&material>warehouse&&balance>material&&ledger>balance&&batch>ledger,trace.sql.toString());
    }

    @Test void concurrentReplaysCreateOnlyOneBatch() throws Exception {
        postedSource(PRODUCT_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        ExecutorService pool=Executors.newFixedThreadPool(2);trace.pause("batch-first");
        try{Future<List<Long>> first=worker(pool,"batch-first");assertTrue(trace.reached.await(8,TimeUnit.SECONDS));Future<List<Long>> second=worker(pool,"batch-second");assertThrows(TimeoutException.class,()->second.get(250,TimeUnit.MILLISECONDS));assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits",Integer.class)>0);trace.release();assertEquals(first.get(8,TimeUnit.SECONDS),second.get(8,TimeUnit.SECONDS));}
        finally{trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
        assertEquals(1,count("project_stock_batch"));assertEquals(1,count("project_stock_ledger"));assertStock(20,"3");
    }

    @Test void outerRepeatableReadOldSnapshotStillFindsCommittedBatch() throws Exception {
        postedSource(PRODUCT_INBOUND,100,101,11,20,"3","1.5","2026-10-01","2026-10-02 10:00:00");
        ExecutorService pool=Executors.newSingleThreadExecutor();TransactionTemplate outer=new TransactionTemplate(tx);outer.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        try{outer.execute(status->{assertEquals(0,count("project_stock_batch"));try{List<Long> ids=worker(pool,"batch-worker").get(8,TimeUnit.SECONDS);assertEquals(0,count("project_stock_batch"));assertEquals(ids,service.createForInbound(PRODUCT_INBOUND,100L,11L));}catch(Exception ex){throw new AssertionError(ex);}return null;});}
        finally{pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
        assertEquals(1,count("project_stock_batch"));assertEquals(1,count("project_stock_ledger"));
    }

    private List<Long> post(String type,long doc,long item,long warehouse,long material,String qty,String price,String date,String confirmed){return read(()->{source(type,doc,item,warehouse,material,qty,price,date,confirmed);increase(type,doc,item,warehouse,material,qty,price);return service.createForInbound(type,doc,warehouse);});}
    private void postedSource(String type,long doc,long item,long warehouse,long material,String qty,String price,String date,String confirmed){read(()->{source(type,doc,item,warehouse,material,qty,price,date,confirmed);increase(type,doc,item,warehouse,material,qty,price);return null;});}
    private void source(String type,long doc,long item,long warehouse,long material,String qty,String price,String date,String confirmed){
        if(PURCHASE_INBOUND.equals(type))jdbc.update("INSERT INTO project_purchase_inbound(id,inbound_no,project_id,plan_approval_id,plan_no,inbound_date,total_qty,status,confirm_user_id,confirm_time,tenant_id) VALUES(?, ?,102,700,'PLAN-700',?,?,'confirmed',77,?,1)",doc,"PUR-"+doc,date,new BigDecimal(qty),confirmed);
        else jdbc.update("INSERT INTO project_product_inbound(id,inbound_no,project_id,inbound_date,total_qty,status,confirm_user_id,confirm_time,tenant_id) VALUES(?,?,102,?,?,'confirmed',77,?,1)",doc,"PRD-"+doc,date,new BigDecimal(qty),confirmed);
        sourceItem(type,doc,item,warehouse,material,qty,price);
    }
    private void sourceItem(String type,long doc,long item,long warehouse,long material,String qty,String price){
        BigDecimal q=new BigDecimal(qty),p=new BigDecimal(price);String code=warehouse==11?"A":"B";
        if(PURCHASE_INBOUND.equals(type))jdbc.update("INSERT INTO project_purchase_inbound_item(id,inbound_id,plan_item_id,material_id,warehouse_id,warehouse_code,warehouse_name,material_name,unit,qty,unit_price,amount,tenant_id) VALUES(?,?,?,?,?,?,'来源仓','来源物料','件',?,?,?,1)",item,doc,9000+item,material,warehouse,code,q,p,q.multiply(p));
        else jdbc.update("INSERT INTO project_product_inbound_item(id,inbound_id,acceptance_record_id,material_id,warehouse_id,warehouse_code,warehouse_name,product_name,spec_model,unit,qty,unit_price,amount,tenant_id) VALUES(?,?,800,?,?,?,'来源仓','来源物料','SRC-SPEC','件',?,?,?,1)",item,doc,material,warehouse,code,q,p,q.multiply(p));
    }
    private void increase(String type,long doc,long item,long warehouse,long material,String qty,String price){
        BigDecimal q=new BigDecimal(qty),p=new BigDecimal(price);
        stockService.increaseStock(ProjectStockAdjustReqDTO.builder().bizType(type).bizId(doc).bizItemId(item).bizNo((PURCHASE_INBOUND.equals(type)?"PUR-":"PRD-")+doc).materialId(material).projectId(102L).warehouseCode(warehouse==11?"A":"B").unit("件").qty(q).unitPrice(p).amount(q.multiply(p)).operatorUserId(77L).idempotencyKey(type+":"+doc+":"+item).build());
    }
    private void futureSourcePrecision(){for(String table:Arrays.asList("project_purchase_inbound_item","project_product_inbound_item"))jdbc.execute("ALTER TABLE "+table+" MODIFY unit_price DECIMAL(24,8) NOT NULL,MODIFY amount DECIMAL(42,12) NOT NULL");}
    private ProjectStockFifoReqDTO outbound(String qty){return ProjectStockFifoReqDTO.builder().bizType(MATERIAL_REQUISITION).bizId(900L).projectId(102L).operatorUserId(77L).lines(Collections.singletonList(ProjectStockFifoReqDTO.Line.builder().bizItemId(901L).warehouseId(11L).materialId(20L).qty(new BigDecimal(qty)).build())).build();}
    private void reject(java.util.function.Supplier<?> action,String phrase){ServiceException ex=assertThrows(ServiceException.class,()->read(action));assertTrue(ex.getMessage().contains(phrase),ex.getMessage());}
    private void assertEmptyPosting(){assertEquals(0,count("project_stock_batch"));assertEquals(0,count("project_stock_ledger"));assertEquals(0,count("project_stock_balance"));assertDecimal("0",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));assertDecimal("0",jdbc.queryForObject("SELECT available_stock FROM project_material WHERE id=20",BigDecimal.class));}
    private void assertStock(long material,String qty){for(String field:Arrays.asList("current_stock","available_stock"))assertDecimal(qty,jdbc.queryForObject("SELECT "+field+" FROM project_material WHERE id=?",BigDecimal.class,material));for(String field:Arrays.asList("current_qty","available_qty"))assertDecimal(qty,jdbc.queryForObject("SELECT SUM("+field+") FROM project_stock_balance WHERE material_id=?",BigDecimal.class,material));}
    private BigDecimal remaining(Long id){return jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch WHERE id=?",BigDecimal.class,id);}
    private void secondMaterial(){jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(22,'M22','第二物料','件',0,0,1)");}
    private int index(String table,String lock){for(int i=0;i<trace.sql.size();i++)if(trace.sql.get(i).contains(table)&&trace.sql.get(i).contains(lock))return i;return -1;}
    private Future<List<Long>> worker(ExecutorService pool,String name){return pool.submit(()->{Thread.currentThread().setName(name);login(1L);try{return read(()->service.createForInbound(PRODUCT_INBOUND,100L,11L));}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}});}
}
