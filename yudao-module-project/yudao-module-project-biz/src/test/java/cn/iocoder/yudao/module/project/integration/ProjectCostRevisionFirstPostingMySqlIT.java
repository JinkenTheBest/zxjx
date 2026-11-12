package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostRevisionReqDTO;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** 既有公共修订真MySQL回归；不宣称完整返工BPM/月费流程验收。 */
class ProjectCostRevisionFirstPostingMySqlIT extends ProjectStockCostAdjustmentPostingMySqlSupport {
    ProjectCostRevisionReqDTO request(String key,String before,String after){return ProjectCostRevisionReqDTO.builder().projectId(100L).ledgerId(2000L).revisionKey(key).expectedAmount(d(before)).amount(d(after)).reason("原公共修订回归").build();}
    Long revise(ProjectCostRevisionReqDTO request){return DataPermissionUtils.executeIgnore(()->revisions.revise(request));}
    @Test void originalReviseReplayDoesNotResetLaterAmount(){
        assertEquals(2000L,revise(request("old-one","230","240")));assertEquals(2000L,revise(request("old-two","240","260")));Map<String,Object> before=snapshot();
        assertEquals(2000L,revise(request("old-one","230","240")));assertEquals(before,snapshot());
    }
    @Test void originalReviseCurrentReadWorksWithEarlyRrSnapshot()throws Exception{
        ExecutorService pool=Executors.newSingleThreadExecutor();CountDownLatch snapshotReady=new CountDownLatch(1),committed=new CountDownLatch(1);
        try{Future<Long> result=pool.submit(()->{login(1);TransactionTemplate t=new TransactionTemplate(tx);t.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
            return t.execute(s->{assertRr();jdbc.queryForObject("SELECT COUNT(*) FROM project_cost_revision",Integer.class);snapshotReady.countDown();ProjectStockCostAdjustmentPostingConcurrencyMySqlIT.await(committed);return revise(request("old-rr","230","240"));});});
            assertTrue(snapshotReady.await(10,TimeUnit.SECONDS));revise(request("old-rr","230","240"));Map<String,Object> before=snapshot();committed.countDown();assertEquals(2000L,result.get(15,TimeUnit.SECONDS));assertEquals(before,snapshot());
        }finally{committed.countDown();pool.shutdownNow();}
    }
    @Test void existingReworkAmountAndDateRevisionAndReplayRemainIntact(){
        jdbc.update("UPDATE project_cost_ledger SET source_type='rework_labor',cost_type='labor' WHERE id=2000");
        ProjectCostRevisionReqDTO first=request("rework-one","230","250");first.setExpectedOccurDate(LocalDate.of(2025,12,31));first.setOccurDate(LocalDate.of(2026,10,29));
        ProjectCostRevisionReqDTO second=request("rework-two","250","270");second.setExpectedOccurDate(LocalDate.of(2026,10,29));second.setOccurDate(LocalDate.of(2026,11,1));
        revise(first);revise(second);Map<String,Object> before=snapshot();revise(first);assertEquals(before,snapshot());
        assertEquals("2026-11-01",jdbc.queryForObject("SELECT CAST(occur_date AS CHAR) FROM project_cost_ledger WHERE id=2000",String.class));
        assertEquals("2025-12-31",jdbc.queryForObject("SELECT CAST(before_occur_date AS CHAR) FROM project_cost_revision WHERE revision_key='rework-one'",String.class));
        amount("270","SELECT total_cost_amount FROM project_base WHERE id=100");
    }
}
