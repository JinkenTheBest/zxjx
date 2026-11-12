package cn.iocoder.yudao.module.project.integration;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentPostingDTO.*;

class ProjectStockCostAdjustmentPostingConcurrencyMySqlIT extends ProjectStockCostAdjustmentPostingMySqlSupport {
    @Test void oldOuterRrSnapshotReplaySeesCommittedFacts()throws Exception {
        ExecutorService pool=Executors.newSingleThreadExecutor();CountDownLatch snapshot=new CountDownLatch(1),posted=new CountDownLatch(1);
        try{Future<Result> result=pool.submit(()->{login(1);TransactionTemplate t=new TransactionTemplate(tx);t.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);return t.execute(s->{jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class);snapshot.countDown();await(posted);return core.postInTransaction(command(1,0));});});
            assertTrue(snapshot.await(10,TimeUnit.SECONDS));post(1,0);Map<String,Object> before=snapshot();posted.countDown();assertEquals(Result.REPLAYED,result.get(15,TimeUnit.SECONDS));assertEquals(before,snapshot());
        }finally{posted.countDown();pool.shutdownNow();}
    }
    @Test void concurrentSameBatchRequiresRecheckForSecondApplication()throws Exception {
        adjustment(2,10,"11",0,"10");ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch go=new CountDownLatch(1);
        try{Future<Result> first=pool.submit(()->{login(1);await(go);return post(1,0);});Future<Result> second=pool.submit(()->{login(1);await(go);return post(2,0);});go.countDown();
            Set<Result> results=new HashSet<>(Arrays.asList(first.get(15,TimeUnit.SECONDS),second.get(15,TimeUnit.SECONDS)));assertEquals(new HashSet<>(Arrays.asList(Result.POSTED,Result.RECHECK_REQUIRED)),results);
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_batch_price_revision",Integer.class));
        }finally{go.countDown();pool.shutdownNow();}
    }
    @Test void independentProjectsWithEmptyRevisionTableBothCommit()throws Exception {
        seed(100,false);trace.gate("insert into project_cost_revision",2);ExecutorService pool=Executors.newFixedThreadPool(2);
        try{Future<Result> first=pool.submit(()->{Thread.currentThread().setName("A2-first");login(1);assertRr();return post(1,0);});Future<Result> second=pool.submit(()->{Thread.currentThread().setName("A2-second");login(1);assertRr();return post(101,0);});
            assertTrue(trace.arrived.await(10,TimeUnit.SECONDS),"两个真实事务必须同时到达首次修订INSERT");trace.release();
            List<Throwable> errors=new ArrayList<>();for(Future<Result> f:Arrays.asList(first,second)){try{assertEquals(Result.POSTED,f.get(15,TimeUnit.SECONDS));}catch(ExecutionException e){errors.add(e.getCause());}}
            assertTrue(errors.isEmpty(),"独立项目首次修订失败："+errors);assertEquals(2,trace.rrProof.size());System.out.println("真实事务隔离证明："+trace.rrProof);assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_revision",Integer.class));
        }finally{trace.release();pool.shutdownNow();}
    }
    @Test void newFifoConsumptionChangesScopeAndRetriesWholeTransactionOnce()throws Exception{
        Trace.Gate gate=new Trace.Gate();trace.materialGates.add(gate);ExecutorService pool=Executors.newSingleThreadExecutor();
        try{Future<Result> result=pool.submit(()->{Thread.currentThread().setName("A2-scope-once");login(1);assertRr();return post(1,0);});
            assertTrue(gate.arrived.await(10,TimeUnit.SECONDS));approveNewCompany(50,"1");gate.go.countDown();
            assertEquals(Result.POSTED,result.get(20,TimeUnit.SECONDS));amount("12","SELECT amount FROM project_company_cost WHERE source_id=50");amount("39","SELECT remaining_qty FROM project_stock_batch WHERE id=10");
            assertEquals(2,trace.sql.stream().filter(s->s.startsWith("select * from project_stock_cost_adjustment where")).count());
            assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_impact",Integer.class));
        }finally{gate.go.countDown();pool.shutdownNow();}
    }
    @Test void scopeChangingTwiceStopsAfterTwoWholeAttempts()throws Exception{
        Trace.Gate first=new Trace.Gate(),second=new Trace.Gate();trace.materialGates.add(first);trace.materialGates.add(second);ExecutorService pool=Executors.newSingleThreadExecutor();
        try{Future<Result> result=pool.submit(()->{Thread.currentThread().setName("A2-scope-twice");login(1);return post(1,0);});
            assertTrue(first.arrived.await(10,TimeUnit.SECONDS));approveNewCompany(50,"1");first.go.countDown();
            assertTrue(second.arrived.await(10,TimeUnit.SECONDS));approveNewCompany(51,"1");second.go.countDown();
            ExecutionException error=assertThrows(ExecutionException.class,()->result.get(20,TimeUnit.SECONDS));assertInstanceOf(cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentStatePolicy.AffectedScopeChangedException.class,error.getCause());
            assertEquals(2,trace.sql.stream().filter(s->s.startsWith("select * from project_stock_cost_adjustment where")).count());
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_revision",Integer.class));
            amount("38","SELECT remaining_qty FROM project_stock_batch WHERE id=10");amount("230","SELECT amount FROM project_cost_ledger WHERE id=2000");
        }finally{first.go.countDown();second.go.countDown();pool.shutdownNow();}
    }
    @Test void existingApprovalTransactionRollsBackWithScopeChangeWithoutRetry()throws Exception{
        Trace.Gate gate=new Trace.Gate();trace.materialGates.add(gate);ExecutorService pool=Executors.newSingleThreadExecutor();
        try{Future<Result> result=pool.submit(()->{Thread.currentThread().setName("A2-scope-outer");login(1);TransactionTemplate outer=new TransactionTemplate(tx);return outer.execute(s->{
            assertRr();jdbc.update("UPDATE project_base SET received_amount=12345 WHERE id=100");return core.postInTransaction(command(1,0));});});
            assertTrue(gate.arrived.await(10,TimeUnit.SECONDS));approveNewCompany(50,"1");gate.go.countDown();
            ExecutionException error=assertThrows(ExecutionException.class,()->result.get(20,TimeUnit.SECONDS));assertInstanceOf(cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentStatePolicy.AffectedScopeChangedException.class,error.getCause());
            assertEquals(1,trace.sql.stream().filter(s->s.startsWith("select * from project_stock_cost_adjustment where")).count());
            amount("1000","SELECT received_amount FROM project_base WHERE id=100");amount("39","SELECT remaining_qty FROM project_stock_batch WHERE id=10");
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_revision",Integer.class));
        }finally{gate.go.countDown();pool.shutdownNow();}
    }
    @Test void oppositeBatchRequestsLockWholeMultiWarehouseRequisitionInStableOrder()throws Exception{
        secondWarehouseAndPurchaseBatch();adjustment(2,11,"4",0,"3");trace.lockOrder.clear();ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch go=new CountDownLatch(1);
        try{Future<Result> left=pool.submit(()->{Thread.currentThread().setName("A2-left");login(1);await(go);return post(1,0);});Future<Result> right=pool.submit(()->{Thread.currentThread().setName("A2-right");login(1);await(go);return post(2,0);});go.countDown();
            assertEquals(Result.POSTED,left.get(20,TimeUnit.SECONDS));assertEquals(Result.POSTED,right.get(20,TimeUnit.SECONDS));amount("280","SELECT amount FROM project_cost_ledger WHERE id=2000");
            for(String name:Arrays.asList("A2-left","A2-right")){List<String> actual=new ArrayList<>();for(String entry:trace.lockOrder)if(entry.startsWith(name+":"))actual.add(entry.substring(name.length()+1));assertEquals(Arrays.asList("warehouse:11","warehouse:12","material:20","material:21"),actual);}
        }finally{go.countDown();pool.shutdownNow();}
    }
    static void await(CountDownLatch latch){try{assertTrue(latch.await(10,TimeUnit.SECONDS));}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
}
