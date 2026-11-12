package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.material.ProjectStockFifoReqDTO;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectMaterialRequisitionPostingConcurrencyMySqlIT extends ProjectMaterialRequisitionPostingMySqlSupport {
    @org.junit.jupiter.api.Tag("legacy-probe") @Test void independentFifoSourcesAndMaterialsWithEmptyFactsUnderOuterRR() throws Exception {
        batch(501,11,20,"10","1.5","2026-09-01");batch(502,12,21,"10","3","2026-09-02");
        ExecutorService pool=Executors.newFixedThreadPool(2);trace.gate("fifo-A","fifo-B");
        try{
            Future<?> a=pool.submit(()->worker("fifo-A",()->fifo.consume(request(901,11,20))));
            Future<?> b=pool.submit(()->worker("fifo-B",()->fifo.consume(request(902,12,21))));
            assertTrue(trace.reached.await(20,TimeUnit.SECONDS),"两独立源均应到达耗用当前读");trace.release();
            List<Throwable> failures=new ArrayList<>();collect(a,failures);collect(b,failures);
            assertTrue(failures.isEmpty(),"真实SQL="+trace.errors+"，调用失败="+failures);
            assertEquals(2,count("project_stock_batch_consumption"));assertEquals(2,count("project_stock_ledger"));
        }finally{trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS));}
    }
    @Test void sameSourceCallbacksWithOuterRRSnapshotsPostExactlyOnce() throws Exception {
        batches();long id=create("PROJECT",item(11,20,"30"));trace.sql.clear();
        // 直接走真实审批服务；不能用BPM状态夹具的同单行锁预先串行两个回调。
        runTogether(()->approval.approveMaterialRequisition("process-"+id,77L,"同意"),
                ()->approval.approveMaterialRequisition("process-"+id,88L,"同意"),0);
        assertEquals(2,count("project_stock_batch_consumption"));assertEquals(2,count("project_cost_ledger"));
        assertEquals(2,count("project_stock_ledger"));
        assertEquals("confirmed",jdbc.queryForObject("SELECT approval_status FROM project_material_requisition WHERE id=?",String.class,id));
        for(String worker:Arrays.asList("approve-A","approve-B")) assertTrue(trace.sql.stream().anyMatch(sql->sql.startsWith(worker+"|select")
                && sql.contains("from project_material_requisition ") && sql.contains("for update")),trace.sql.toString());
        decimal("20",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch WHERE id=502",BigDecimal.class));
        decimal("72.34",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=100",BigDecimal.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE biz_id=? AND action_type='material_requisition_approve'",Integer.class,id));
    }
    @Test void independentCompanySourcesDifferentWarehousesAndMaterialsCommitUnderOuterRR() throws Exception {
        batch(501,11,20,"10","1.5","2026-09-01");batch(502,12,21,"10","3","2026-09-02");
        long a=create("COMPANY",item(11,20,"3")),b=create("COMPANY",item(12,21,"3"));runTogether(()->approve(a,77),()->approve(b,88),0);
        assertEquals(2,count("project_stock_batch_consumption"));assertEquals(3,count("project_company_cost"));assertEquals(1,count("project_cost_ledger"));
        decimal("12.34",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=100",BigDecimal.class));
    }
    @Test void finalStockCompetitionHasOneWinnerAndNoPartialLosingDocument() throws Exception {
        batch(501,11,20,"3","1.5","2026-09-01");long a=create("PROJECT",item(11,20,"3")),b=create("PROJECT",item(11,20,"3"));
        runTogether(()->approve(a,77),()->approve(b,88),1);
        assertEquals(1,count("project_stock_batch_consumption"));assertEquals(2,count("project_cost_ledger"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_material_requisition WHERE approval_status='confirmed'",Integer.class));
        decimal("0",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch WHERE id=501",BigDecimal.class));
        decimal("16.84",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=100",BigDecimal.class));
    }
    @Test void projectCostAndStatsSeeCommittedOtherSourceAfterOuterOldSnapshot() throws Exception {
        batches();long id=create("PROJECT",item(11,20,"30"));CountDownLatch snapshotReady=new CountDownLatch(1),changed=new CountDownLatch(1);
        ExecutorService pool=Executors.newSingleThreadExecutor();
        try{Future<?> post=pool.submit(()->worker("project-old-snapshot",()->{snapshotReady.countDown();await(changed);approve(id,77);return null;}));
            assertTrue(snapshotReady.await(10,TimeUnit.SECONDS));
            new TransactionTemplate(tx).execute(status->{jdbc.queryForList("SELECT id FROM project_base WHERE id=100 FOR UPDATE");jdbc.update("UPDATE project_cost_ledger SET amount=20 WHERE source_id=900");return null;});
            changed.countDown();post.get(30,TimeUnit.SECONDS);
            decimal("80",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=100",BigDecimal.class));
            decimal("20",jdbc.queryForObject("SELECT profit_amount FROM project_base WHERE id=100",BigDecimal.class));
        }finally{changed.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS));}
    }
    @Test void independentFirstApprovalsReachLedgerInsertTogetherWithEmptyFactsUnderOuterRR() throws Exception {
        batch(501,11,20,"10","1.5","2026-09-01");batch(502,12,21,"10","3","2026-09-02");
        long first=create("COMPANY",item(11,20,"3")),second=create("COMPANY",item(12,21,"3"));
        ExecutorService pool=Executors.newFixedThreadPool(2);trace.gateFirstInsert("new-A","new-B");
        try {
            Future<?> a=pool.submit(()->worker("new-A",()->{approve(first,77);return null;}));
            Future<?> b=pool.submit(()->worker("new-B",()->{approve(second,88);return null;}));
            assertTrue(trace.reached.await(20,TimeUnit.SECONDS),"不同源单/仓/物料应同时到达真实流水插入");trace.release();
            List<Throwable> failures=new ArrayList<>();collect(a,failures);collect(b,failures);
            assertTrue(failures.isEmpty(),"真实SQL="+trace.errors+"，调用失败="+failures);assertTrue(trace.errors.isEmpty(),trace.errors.toString());
            assertEquals(2,count("project_stock_batch_consumption"));assertEquals(2,count("project_stock_ledger"));assertEquals(3,count("project_company_cost"));
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_material_requisition WHERE approval_status='confirmed'",Integer.class));
        } finally {trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS));}
    }
    @org.junit.jupiter.params.ParameterizedTest @org.junit.jupiter.params.provider.ValueSource(strings={"PROJECT_missing","PROJECT_date","COMPANY_missing","COMPANY_date"})
    void oldSnapshotReplayAfterFirstCommitRejectsMissingCostOrWrongDate(String scenario) throws Exception {
        batches();String owner=scenario.startsWith("PROJECT")?"PROJECT":"COMPANY";
        long id=create(owner,item(11,20,"30"));CountDownLatch snapshotReady=new CountDownLatch(1),firstCommitted=new CountDownLatch(1);
        ExecutorService pool=Executors.newSingleThreadExecutor();
        try {
            Future<?> replay=pool.submit(()->worker("replay-old-snapshot",()->{
                assertEquals(0,count("project_stock_batch_consumption"));snapshotReady.countDown();await(firstCommitted);
                assertEquals(0,count("project_stock_batch_consumption"),"外层仍持首次批准前旧快照");
                approve(id,88);return null; // 异常原样越过外层事务边界，不能吞掉rollback-only。
            }));
            assertTrue(snapshotReady.await(10,TimeUnit.SECONDS));approve(id,77);
            assertEquals(2,count("project_stock_batch_consumption"));String table="PROJECT".equals(owner)?"project_cost_ledger":"project_company_cost";
            new TransactionTemplate(tx).execute(status->{assertNotNull(headers.selectByIdForUpdate(id));
                if(scenario.endsWith("missing"))jdbc.update("DELETE FROM "+table+" WHERE source_id=?",id);
                else jdbc.update("UPDATE "+table+" SET occur_date='2026-10-31' WHERE source_id=?",id);return null;});
            String before=snapshot();firstCommitted.countDown();
            ExecutionException rejected=assertThrows(ExecutionException.class,()->replay.get(30,TimeUnit.SECONDS));
            Throwable failure=rejected.getCause();assertTrue(failure instanceof cn.iocoder.yudao.framework.common.exception.ServiceException,failure.toString());
            assertTrue(failure.getMessage().startsWith("领料审批失败：原"),failure.getMessage());
            assertTrue(failure.getMessage().contains(scenario.endsWith("missing")?"缺失":"日期不一致"),failure.getMessage());
            assertEquals(before,snapshot());
        } finally {firstCommitted.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS));}
    }
    private ProjectStockFifoReqDTO request(long biz,long warehouse,long material){return ProjectStockFifoReqDTO.builder().bizType(ProjectBizTypeConstants.MATERIAL_REQUISITION)
            .bizId(biz).bizNo("CONCURRENT-"+biz).projectId(0L).operatorUserId(77L).lines(Collections.singletonList(ProjectStockFifoReqDTO.Line.builder()
                    .bizItemId(biz*10).warehouseId(warehouse).materialId(material).qty(new BigDecimal("3")).build())).build();}
    private void runTogether(Runnable first,Runnable second,int expectedFailures)throws Exception{
        ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch ready=new CountDownLatch(2),go=new CountDownLatch(1);
        try{Future<?> a=pool.submit(()->worker("approve-A",()->{ready.countDown();await(go);first.run();return null;}));
            Future<?> b=pool.submit(()->worker("approve-B",()->{ready.countDown();await(go);second.run();return null;}));
            assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();List<Throwable> failures=new ArrayList<>();collect(a,failures);collect(b,failures);
            assertEquals(expectedFailures,failures.size(),"真实SQL="+trace.errors+"，调用失败="+failures);
            assertTrue(trace.errors.isEmpty(),"SQL失败不能等同库存不足："+trace.errors);
            for(Throwable failure:failures)assertTrue(failure.getMessage().contains("不足"),failure.toString());
        }finally{go.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS));}
    }
    private <T>T worker(String name,Callable<T> work){Thread.currentThread().setName(name);DataPermissionContextHolder.clear();login(1L,7L);
        try{TransactionTemplate transaction=new TransactionTemplate(tx);transaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
            return transaction.execute(status->{assertEquals("REPEATABLE-READ",jdbc.queryForObject("SELECT @@transaction_isolation",String.class));
                jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_ledger",Integer.class);try{return work.call();}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}});
        }finally{DataPermissionContextHolder.clear();TenantContextHolder.clear();SecurityContextHolder.clearContext();}}
    private void await(CountDownLatch latch){try{assertTrue(latch.await(15,TimeUnit.SECONDS));}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
    private void collect(Future<?> future,List<Throwable> failures)throws Exception{try{future.get(30,TimeUnit.SECONDS);}catch(ExecutionException e){failures.add(e.getCause());}}
}
