package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchConsumptionDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectStockFifoMySqlIT extends ProjectStockFifoMySqlSupport {
    @Test void fifoSplitsActualPricesAndPreservesBusinessLineAndOperator() {
        batch(1,11,20,"20","1.5","2026-09-01 00:00:00");
        batch(2,11,20,"30","3","2026-09-02 00:00:00");
        ProjectStockFifoResultDTO result=service.consume(request(line(901,11,20,"30")));
        assertDecimal("60",result.getTotalAmount());assertDecimal("60.00",result.getBookingAmount());
        assertEquals(2,result.getLines().get(0).getAllocations().size());
        assertEquals(Arrays.asList(1L,2L),jdbc.queryForList("SELECT batch_id FROM project_stock_batch_consumption ORDER BY id",Long.class));
        assertDecimal("0",remaining(1));assertDecimal("20",remaining(2));assertStock("20");
        assertEquals(2,outCount());assertEquals(2,count("project_stock_batch_consumption"));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE direction='out' AND biz_type=? AND biz_id=900 AND biz_item_id=901 AND creator='77' AND project_id=102",Integer.class,ProjectBizTypeConstants.MATERIAL_REQUISITION));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_batch_consumption c JOIN project_stock_ledger l ON c.stock_ledger_id=l.id WHERE c.qty=-l.change_qty AND c.unit_price=l.unit_price AND c.amount=l.amount AND c.tenant_id=l.tenant_id",Integer.class));
    }

    @Test void equalInboundTimeUsesStableIdOrder() {
        batch(2,11,20,"2","8","2026-09-01 00:00:00");batch(1,11,20,"2","3","2026-09-01 00:00:00");
        service.consume(request(line(901,11,20,"3")));
        assertEquals(Arrays.asList(1L,2L),jdbc.queryForList("SELECT batch_id FROM project_stock_batch_consumption ORDER BY id",Long.class));
        assertDecimal("1",remaining(2));
    }

    @Test void sumsTwelveDigitProductsBeforeRoundingTheDocument() {
        batch(1,11,20,"3","1.23456789","2026-09-01 00:00:00");
        ProjectStockFifoResultDTO r=service.consume(request(line(903,11,20,"1"),line(901,11,20,"1"),line(902,11,20,"1")));
        assertDecimal("3.70370367",r.getTotalAmount());assertDecimal("3.70",r.getBookingAmount());assertEquals(2,r.getBookingAmount().scale());
        assertEquals(Long.valueOf(903),r.getLines().get(0).getBizItemId(),"返回保持请求顺序");
        for(ProjectStockFifoResultDTO.Line row:r.getLines())assertDecimal("1.23456789",row.getAmount());
        assertDecimal("3.70370367",jdbc.queryForObject("SELECT SUM(amount) FROM project_stock_batch_consumption",BigDecimal.class));
    }

    @Test void realInitializationBatchCanBeConsumed() {
        String batchId=initialization.confirm(req("3","1.23456789")).getBatchId();
        ProjectStockFifoReqDTO req=request(line(901,11,20,"0.0001"));
        ProjectStockFifoResultDTO r=service.consume(req);
        assertEquals(Long.valueOf(batchId),r.getLines().get(0).getAllocations().get(0).getBatchId());
        assertDecimal("0.000123456789",r.getTotalAmount());assertStock("2.9999");
        assertTraceMatches(req,r);
    }

    @ParameterizedTest @ValueSource(strings={ProjectBizTypeConstants.MATERIAL_REQUISITION,ProjectBizTypeConstants.PRODUCT_OUTBOUND})
    void existingBusinessTypesFlowThroughRealInitializationFifoAndTrace(String type) {
        initialization.confirm(req("3","1.23456789"));
        ProjectStockFifoReqDTO req=request(line(901,11,20,"2"));req.setBizType(type);
        ProjectStockFifoResultDTO result=service.consume(req);
        assertTraceMatches(req,result);assertDecimal("2.46913578",result.getTotalAmount());assertStock("1");
    }

    @Test void zeroPriceIsAllowedForExistingSourceBatch() {
        batch(1,11,20,"2","0","2026-09-01 00:00:00");
        assertDecimal("0",service.consume(request(line(901,11,20,"1"))).getTotalAmount());assertStock("1");
    }

    @ParameterizedTest @ValueSource(strings={"-1","NULL"})
    void missingOrNegativeBatchPriceRejectsWithoutDeduction(String price) {
        batch(1,11,20,"2","1","2026-09-01 00:00:00");
        jdbc.execute("ALTER TABLE project_stock_batch MODIFY effective_unit_price DECIMAL(24,8) NULL");
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price="+price);
        reject(request(line(901,11,20,"1")),"批次");assertStock("2");assertDecimal("2",remaining(1));assertNoConsumption();
    }

    @Test void selectedWarehouseCannotBorrowFromAnotherWarehouse() {
        batch(1,11,20,"2","1","2026-09-01 00:00:00");batch(2,12,20,"20","1","2026-09-01 00:00:00");
        reject(request(line(901,11,20,"3")),"所选仓库");assertStock("22");assertNoConsumption();
    }

    @Test void oldUnbatchedQuantityIsNeitherPricedNorAWholeWarehouseFreeze() {
        batch(1,11,20,"2","1","2026-09-01 00:00:00");
        jdbc.update("UPDATE project_stock_balance SET current_qty=12,available_qty=12");jdbc.update("UPDATE project_material SET current_stock=12,available_stock=12 WHERE id=20");
        service.consume(request(line(901,11,20,"1")));assertStock("11");
        reject(request(line(902,11,20,"2")),"批次数量不足");assertStock("11");assertDecimal("1",remaining(1));assertEquals(1,outCount());
    }

    @Test void lastLineShortageRollsBackEarlierLine() {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");batch(2,12,20,"1","3","2026-09-01 00:00:00");
        reject(request(line(901,11,20,"2"),line(902,12,20,"2")),"不足");
        assertStock("6");assertDecimal("5",remaining(1));assertDecimal("1",remaining(2));assertNoConsumption();
    }

    @Test void lastLineDatabaseFailureRollsBackAllFactsAndTotals() {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");batch(2,12,20,"5","3","2026-09-01 00:00:00");
        jdbc.execute("CREATE TRIGGER ph2036_fifo_fail BEFORE INSERT ON project_stock_batch_consumption FOR EACH ROW BEGIN IF NEW.biz_item_id=902 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected consumption failure'; END IF; END");
        reject(request(line(901,11,20,"2"),line(902,12,20,"2")),"已取消操作");
        assertStock("10");assertDecimal("5",remaining(1));assertDecimal("5",remaining(2));assertNoConsumption();
    }

    @Test void exactReplayUsesOriginalSnapshotsAfterPriceRevisionAndDepletion() {
        batch(1,11,20,"2","1.23456789","2026-09-01 00:00:00");
        ProjectStockFifoReqDTO request=request(line(901,11,20,"2"));ProjectStockFifoResultDTO first=service.consume(request);
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=9,price_version=1");
        assertEquals(first,service.consume(request));assertStock("0");assertEquals(1,outCount());
        assertDecimal("1.23456789",first.getLines().get(0).getAllocations().get(0).getUnitPrice());
    }

    @ParameterizedTest @ValueSource(strings={"quantity","warehouse","material","ownership"})
    void changedBusinessLineCannotReplay(String field) {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(22,'M22','第二物料','件',0,0,1)");
        ProjectStockFifoReqDTO req=request(line(901,11,20,"2"));service.consume(req);
        if(field.equals("quantity"))req.getLines().get(0).setQty(new BigDecimal("3"));
        if(field.equals("warehouse"))req.getLines().get(0).setWarehouseId(12L);
        if(field.equals("material"))req.getLines().get(0).setMaterialId(22L);
        if(field.equals("ownership"))req.setProjectId(101L);
        reject(req,"不一致");assertStock("3");assertEquals(1,outCount());
    }

    @ParameterizedTest @ValueSource(strings={"consumption","ledger","price","quantity"})
    void incompleteOrCorruptPostedFactsRejectInsteadOfPostingAgain(String field) {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");ProjectStockFifoReqDTO req=request(line(901,11,20,"2"));service.consume(req);
        if(field.equals("consumption"))jdbc.update("DELETE FROM project_stock_batch_consumption");
        if(field.equals("ledger"))jdbc.update("DELETE FROM project_stock_ledger WHERE direction='out'");
        if(field.equals("price"))jdbc.update("UPDATE project_stock_batch_consumption SET unit_price=3");
        if(field.equals("quantity"))jdbc.update("UPDATE project_stock_ledger SET change_qty=-1 WHERE direction='out'");
        reject(req,"记录");assertStock("3");assertDecimal("3",remaining(1));
    }

    @Test void duplicateBusinessLineInOneRequestIsRejected() {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");
        reject(request(line(901,11,20,"1"),line(901,11,20,"1")),"重复");assertNoConsumption();assertStock("5");
    }

    @ParameterizedTest @ValueSource(strings={"0","-1","0.00001","100000000000000","1E+2147483647"})
    void invalidQuantityFailsBeforeWrites(String value) {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");reject(request(line(901,11,20,value)),"数量");assertNoConsumption();assertStock("5");
    }

    @Test void unsupportedSourceAndMissingOperatorReject() {
        ProjectStockFifoReqDTO req=request(line(901,11,20,"1"));req.setBizType(ProjectBizTypeConstants.PRODUCT_INBOUND);reject(req,"业务类型");
        req.setBizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND);req.setOperatorUserId(null);reject(req,"操作人");assertNoConsumption();
    }

    @Test void outboundAndCompanyOwnershipAreExplicit() {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");ProjectStockFifoReqDTO req=request(line(901,11,20,"1"));req.setBizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND);req.setProjectId(0L);
        service.consume(req);assertEquals(ProjectBizTypeConstants.PRODUCT_OUTBOUND,jdbc.queryForObject("SELECT biz_type FROM project_stock_ledger WHERE direction='out'",String.class));
        assertEquals(Long.valueOf(0),jdbc.queryForObject("SELECT project_id FROM project_stock_ledger WHERE direction='out'",Long.class));
    }

    @Test void realProjectPermissionFiltersPublicLedgerButInternalReplayStillWorks() {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");ProjectStockFifoReqDTO req=request(line(901,11,20,"1"));
        ProjectStockFifoResultDTO result=service.consume(req);Long ledger=result.getLines().get(0).getAllocations().get(0).getStockLedgerId();
        assertNull(read(()->publicLedgers.selectById(ledger)));assertTrue(trace.sql.stream().anyMatch(sql->sql.contains("project_stock_ledger")&&sql.contains("project_base")));
        login(1L,31L);assertEquals(result,service.consume(req));assertNull(read(()->publicLedgers.selectById(ledger)));assertEquals(1,outCount());
    }

    @Test void otherTenantWarehouseAndMaterialCannotBeConsumed() {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");login(2L);
        reject(request(line(901,11,20,"1")),"仓库");reject(request(line(901,14,20,"1")),"物料");assertNoConsumption();assertStock("5");
    }

    @Test void internalMapperCannotBypassTenantPluginWithForgedExplicitTenant() {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");service.consume(request(line(901,11,20,"1")));login(2L);
        read(()->{assertTrue(fifoFacts.lockLedgers(1L,ProjectBizTypeConstants.MATERIAL_REQUISITION,900L,901L).isEmpty());
            assertTrue(fifoFacts.lockConsumptions(1L,ProjectBizTypeConstants.MATERIAL_REQUISITION,900L,901L).isEmpty());
            assertTrue(fifoFacts.lockBalances(1L,20L).isEmpty());assertTrue(fifoFacts.lockBatches(1L,11L,20L).isEmpty());
            assertNull(fifoFacts.lockBatch(1L,1L));assertEquals(0,fifoFacts.decreaseBatch(1L,1L,BigDecimal.ONE,"77"));return null;});
        assertStock("4");assertDecimal("4",remaining(1));
    }

    @Test void oldLedgerPrecisionCannotSilentlyRoundFifoCost() {
        batch(1,11,20,"3","1.23456789","2026-09-01 00:00:00");
        jdbc.execute("ALTER TABLE project_stock_ledger MODIFY unit_price DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '单价',MODIFY amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '金额'");
        reject(request(line(901,11,20,"1")),"精度");assertStock("3");assertDecimal("3",remaining(1));assertNoConsumption();
    }

    @Test void smallestQuantityAndEightDigitPriceKeepTwelveDigitProduct() {
        batch(1,11,20,"0.0001","0.00000001","2026-09-01 00:00:00");
        ProjectStockFifoResultDTO result=service.consume(request(line(901,11,20,"0.0001")));
        assertDecimal("0.000000000001",result.getTotalAmount());assertDecimal("0.00",result.getBookingAmount());
        assertDecimal("0.000000000001",jdbc.queryForObject("SELECT amount FROM project_stock_batch_consumption",BigDecimal.class));assertStock("0");
    }

    @Test void allWarehouseLocksPrecedeSortedMaterialThenBalanceThenBatchLocks() {
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(22,'M22','第二物料','件',0,0,1)");
        batch(1,11,20,"5","2","2026-09-01 00:00:00");batch(2,12,22,"5","3","2026-09-01 00:00:00");trace.sql.clear();
        service.consume(request(line(902,12,22,"1"),line(901,11,20,"1")));
        int firstMaterial=index("project_material","for update"),firstBalance=index("project_stock_balance","for update"),firstBatch=index("project_stock_batch ","for update");
        assertTrue(firstMaterial>=2&&firstBalance>firstMaterial&&firstBatch>firstBalance);
        assertEquals(2,trace.sql.subList(0,firstMaterial).stream().filter(sql->sql.contains("project_warehouse")&&sql.contains("for share")).count());
        assertEquals(2,trace.sql.subList(0,firstBalance).stream().filter(sql->sql.contains("project_material")&&sql.contains("for update")).count());
        assertTrue(trace.sql.stream().filter(sql->sql.contains("for update")).noneMatch(sql->sql.contains("for update order by")));
    }

    @Test void outerRepeatableReadEarlySnapshotStillReplaysCommittedFacts() throws Exception {
        batch(1,11,20,"5","2","2026-09-01 00:00:00");ProjectStockFifoReqDTO req=request(line(901,11,20,"2"));
        ExecutorService pool=Executors.newSingleThreadExecutor();TransactionTemplate outer=new TransactionTemplate(tx);outer.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        try{outer.execute(status->{assertEquals(0,count("project_stock_batch_consumption"));try{ProjectStockFifoResultDTO committed=worker(pool,"committer",req).get(8,TimeUnit.SECONDS);assertEquals(0,count("project_stock_batch_consumption"),"外层确实持有旧快照");assertEquals(committed,service.consume(req));}catch(Exception ex){throw new AssertionError(ex);}return null;});}
        finally{pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
        assertStock("3");assertEquals(1,outCount());assertEquals(1,count("project_stock_batch_consumption"));
    }

    @Test void concurrentLastTenAllowsOnlyOneBusinessLine() throws Exception {
        batch(1,11,20,"10","2","2026-09-01 00:00:00");ExecutorService pool=Executors.newFixedThreadPool(2);trace.pause("first");
        try{Future<?> a=worker(pool,"first",request(line(901,11,20,"10")));assertTrue(trace.reached.await(8,TimeUnit.SECONDS));Future<?> b=worker(pool,"second",request(line(902,11,20,"10")));assertThrows(TimeoutException.class,()->b.get(250,TimeUnit.MILLISECONDS));assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits",Integer.class)>0);trace.release();a.get(8,TimeUnit.SECONDS);ExecutionException failure=assertThrows(ExecutionException.class,()->b.get(8,TimeUnit.SECONDS));assertTrue(failure.getCause() instanceof ServiceException);}
        finally{trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
        assertStock("0");assertEquals(1,outCount());assertEquals(1,count("project_stock_batch_consumption"));
    }

    @Test void concurrentDuplicatePostsOnlyOnce() throws Exception {
        batch(1,11,20,"10","2","2026-09-01 00:00:00");ExecutorService pool=Executors.newFixedThreadPool(2);trace.pause("first");ProjectStockFifoReqDTO req=request(line(901,11,20,"10"));
        try{Future<?> a=worker(pool,"first",req);assertTrue(trace.reached.await(8,TimeUnit.SECONDS));Future<?> b=worker(pool,"second",req);assertThrows(TimeoutException.class,()->b.get(250,TimeUnit.MILLISECONDS));trace.release();assertEquals(a.get(8,TimeUnit.SECONDS),b.get(8,TimeUnit.SECONDS));}
        finally{trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
        assertStock("0");assertEquals(1,outCount());assertEquals(1,count("project_stock_batch_consumption"));
    }

    @ParameterizedTest @ValueSource(strings={"material","warehouse"})
    void concurrentSameBusinessLineWithDifferentScopeRollsBackTheConflictingRequest(String changed) throws Exception {
        boolean material=changed.equals("material");
        if(material)jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(22,'M22','第二物料','件',0,0,1)");
        batch(1,11,20,"5","2","2026-09-01 00:00:00");
        batch(2,material?11:12,material?22:20,"5","3","2026-09-01 00:00:00");
        ProjectStockFifoReqDTO first=request(line(901,11,20,"2"));
        ProjectStockFifoReqDTO conflicting=request(line(901,material?11:12,material?22:20,"2"));
        ExecutorService pool=Executors.newFixedThreadPool(2);trace.pause("first");
        try{
            Future<?> a=worker(pool,"first",first);assertTrue(trace.reached.await(8,TimeUnit.SECONDS));
            Future<?> b=worker(pool,"conflict",conflicting);
            assertThrows(TimeoutException.class,()->b.get(250,TimeUnit.MILLISECONDS));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits",Integer.class)>0);
            trace.release();a.get(8,TimeUnit.SECONDS);
            ExecutionException failure=assertThrows(ExecutionException.class,()->b.get(8,TimeUnit.SECONDS));
            assertTrue(failure.getCause() instanceof ServiceException);assertTrue(failure.getCause().getMessage().contains("不一致"));
        }finally{trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
        assertDecimal("3",remaining(1));assertDecimal("5",remaining(2));assertStock(material?"3":"8");
        if(material){
            assertDecimal("5",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=22",BigDecimal.class));
            assertDecimal("5",jdbc.queryForObject("SELECT available_stock FROM project_material WHERE id=22",BigDecimal.class));
            assertDecimal("5",jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE material_id=22",BigDecimal.class));
            assertDecimal("5",jdbc.queryForObject("SELECT available_qty FROM project_stock_balance WHERE material_id=22",BigDecimal.class));
        }
        assertEquals(1,outCount());assertEquals(1,count("project_stock_batch_consumption"));
        assertEquals(Long.valueOf(1),jdbc.queryForObject("SELECT batch_id FROM project_stock_batch_consumption",Long.class));
        assertEquals(Long.valueOf(20),jdbc.queryForObject("SELECT material_id FROM project_stock_ledger WHERE direction='out'",Long.class));
        assertEquals("A",jdbc.queryForObject("SELECT warehouse_code FROM project_stock_ledger WHERE direction='out'",String.class));
    }

    private void assertTraceMatches(ProjectStockFifoReqDTO req,ProjectStockFifoResultDTO result) {
        ProjectStockFifoResultDTO.Allocation allocation=result.getLines().get(0).getAllocations().get(0);
        ProjectStockBatchTraceDTO fromBatch=batchTrace.traceBatch(11L,allocation.getBatchId());
        List<ProjectStockBatchTraceDTO> fromLine=batchTrace.traceBusinessLine(11L,req.getBizType(),req.getBizId(),901L);
        assertEquals(1,fromLine.size());assertEquals(fromBatch,fromLine.get(0));
        assertEquals(1,fromBatch.getConsumptions().size());
        ProjectStockBatchConsumptionDO consumption=fromBatch.getConsumptions().get(0);
        assertEquals(allocation.getBatchId(),consumption.getBatchId());assertEquals(allocation.getStockLedgerId(),consumption.getStockLedgerId());
        assertEquals(req.getBizType(),consumption.getBizType());assertEquals(req.getBizId(),consumption.getBizId());assertEquals(Long.valueOf(901),consumption.getBizItemId());
        assertDecimal(allocation.getQty().toPlainString(),consumption.getQty());
        assertDecimal(allocation.getUnitPrice().toPlainString(),consumption.getUnitPrice());
        assertDecimal(allocation.getAmount().toPlainString(),consumption.getAmount());
        assertEquals(allocation.getPriceVersion(),consumption.getPriceVersion());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_batch_consumption c JOIN project_stock_ledger l ON c.stock_ledger_id=l.id WHERE c.id=? AND c.tenant_id=l.tenant_id AND c.qty=-l.change_qty AND c.unit_price=l.unit_price AND c.amount=l.amount AND c.biz_type=l.biz_type AND c.biz_id=l.biz_id AND c.biz_item_id=l.biz_item_id",Integer.class,consumption.getId()));
    }

    private int index(String table,String lock){for(int i=0;i<trace.sql.size();i++)if(trace.sql.get(i).contains(table)&&trace.sql.get(i).contains(lock))return i;return -1;}
    private ProjectStockFifoReqDTO request(ProjectStockFifoReqDTO.Line... lines){return ProjectStockFifoReqDTO.builder().bizType(ProjectBizTypeConstants.MATERIAL_REQUISITION).bizId(900L).bizNo("FIFO-900").projectId(102L).operatorUserId(77L).lines(Arrays.asList(lines)).build();}
    private ProjectStockFifoReqDTO.Line line(long id,long warehouse,long material,String qty){return ProjectStockFifoReqDTO.Line.builder().bizItemId(id).warehouseId(warehouse).materialId(material).qty(new BigDecimal(qty)).build();}
    private void reject(ProjectStockFifoReqDTO request,String phrase){ServiceException ex=assertThrows(ServiceException.class,()->service.consume(request));assertTrue(ex.getMessage().contains(phrase),ex.getMessage());}
    private int outCount(){return jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE direction='out'",Integer.class);}
    private void assertNoConsumption(){assertEquals(0,outCount());assertEquals(0,count("project_stock_batch_consumption"));}
    private BigDecimal remaining(long batch){return jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch WHERE id=?",BigDecimal.class,batch);}
    private void assertStock(String qty){assertDecimal(qty,jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));assertDecimal(qty,jdbc.queryForObject("SELECT available_stock FROM project_material WHERE id=20",BigDecimal.class));assertDecimal(qty,jdbc.queryForObject("SELECT SUM(current_qty) FROM project_stock_balance WHERE material_id=20",BigDecimal.class));assertDecimal(qty,jdbc.queryForObject("SELECT SUM(available_qty) FROM project_stock_balance WHERE material_id=20",BigDecimal.class));}
    private Future<ProjectStockFifoResultDTO> worker(ExecutorService pool,String name,ProjectStockFifoReqDTO req){return pool.submit(()->{Thread.currentThread().setName(name);cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder.clear();login(1L);try{return service.consume(req);}finally{cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder.clear();TenantContextHolder.clear();SecurityContextHolder.clearContext();}});}
    private void batch(long id,long warehouse,long material,String qty,String price,String date) {
        String code=warehouse==11?"A":"B";
        jdbc.update("INSERT INTO project_stock_ledger(id,material_id,project_id,biz_type,biz_id,biz_item_id,direction,warehouse_code,change_qty,before_qty,after_qty,unit_price,amount,tenant_id) VALUES(?,?,0,?,?,?,'in',?,?,0,?,?,?,1)",1000+id,material,ProjectBizTypeConstants.PRODUCT_INBOUND,id,id,code,new BigDecimal(qty),new BigDecimal(qty),new BigDecimal(price),new BigDecimal(qty).multiply(new BigDecimal(price)));
        jdbc.update("INSERT INTO project_stock_batch(id,source_type,source_id,source_document_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version,tenant_id) VALUES(?,?,?,?,?,?,?,'测试仓',?,'测试物料',?,?,?,?,?,0,1)",id,ProjectBizTypeConstants.PRODUCT_INBOUND,id,id,1000+id,warehouse,code,material,date,new BigDecimal(qty),new BigDecimal(qty),new BigDecimal(price),new BigDecimal(price));
        jdbc.update("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,locked_qty,version,tenant_id) VALUES(?,0,?,'测试仓',?,?,0,1,1) ON DUPLICATE KEY UPDATE current_qty=current_qty+VALUES(current_qty),available_qty=available_qty+VALUES(available_qty)",material,code,new BigDecimal(qty),new BigDecimal(qty));
        jdbc.update("UPDATE project_material SET current_stock=current_stock+?,available_stock=available_stock+? WHERE id=?",new BigDecimal(qty),new BigDecimal(qty),material);
    }
}
