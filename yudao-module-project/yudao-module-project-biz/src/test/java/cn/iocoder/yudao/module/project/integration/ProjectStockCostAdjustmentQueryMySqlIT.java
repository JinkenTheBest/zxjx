package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.*;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectStockCostAdjustmentQueryMySqlIT extends ProjectStockCostAdjustmentQueryMySqlSupport {
    @Test void completePostedDetailIncludesProjectCompanyAndOriginalMonth(){
        post(1,0);Detail d=query.get(1L,8L);assertEquals("posted",d.getStatus());assertEquals("已入账",d.getStatusName());assertEquals(2,d.getVouchers().size());assertEquals(2,d.getImpacts().size());
        assertEquals("-100.0000",d.getVouchers().get(0).getQuantity());assertEquals("-1000.000000000000",d.getVouchers().get(0).getAmount());
        assertEquals("2025-12-31",d.getImpacts().get(0).getOccurDate());assertEquals("历史已完成项目",d.getImpacts().get(0).getProjectName());assertNull(d.getImpacts().get(1).getProjectId());
        assertEquals(Arrays.asList("21","22"),d.getLogs().get(0).getAfterSnapshot().get("affectedRequisitionIds"));assertFalse(d.isCanUpdate());assertFalse(d.isCanSubmit());
    }
    @Test void permissionDenialPrecedesAnyFactQuery(){
        when(permissions.hasAnyPermissions(anyLong(),anyString())).thenReturn(false);trace.sql.clear();ServiceException e=assertThrows(ServiceException.class,()->query.get(1L,8L));assertTrue(e.getMessage().contains("没有成本调整查看权限"));assertTrue(trace.sql.isEmpty());
    }
    @Test void tenantCannotReadOtherAdjustmentOrLog(){login(2);assertThrows(ServiceException.class,()->query.get(1L,8L));ProjectStockCostAdjustmentPageReqVO q=new ProjectStockCostAdjustmentPageReqVO();q.setPageNo(1);q.setPageSize(10);assertEquals(0L,query.page(q,8L).getTotal());}
    @Test void detailsExposeExactStringsAndExplicitNullWithoutWrites()throws Exception{
        jdbc.update("UPDATE project_stock_cost_adjustment SET id=9007199254740993,target_unit_price=1.23456789,process_instance_id=NULL WHERE id=1");Map<String,Object> before=snapshot();Detail d=query.get(9007199254740993L,8L);
        assertEquals(jdbc.queryForObject("SELECT request_key FROM project_stock_cost_adjustment WHERE id=9007199254740993",String.class),d.getRequestKey());
        JsonNode json=new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(d));assertEquals("9007199254740993",json.get("id").textValue());assertEquals("1.23456789",json.get("targetUnitPrice").textValue());assertTrue(json.has("financeTime"));assertTrue(json.get("financeTime").isNull());assertEquals(before,snapshot());
    }
    @Test void missingOrExtraImpactFailsInsteadOfShowingPartialHistory(){post(1,0);jdbc.update("DELETE FROM project_stock_cost_impact WHERE requisition_id=22");ServiceException e=assertThrows(ServiceException.class,()->query.get(1L,8L));assertTrue(e.getMessage().contains("影响集合缺失"));}
    @Test void missingPostingLogAndBrokenJsonAreExplicitFailures(){post(1,0);jdbc.update("DELETE FROM project_operation_log");assertTrue(assertThrows(ServiceException.class,()->query.get(1L,8L)).getMessage().contains("操作审计缺失"));}
    @Test void detailKeepsHistoricalValuesAfterLaterLegitimateAdjustment(){post(1,0);adjustment(2,10,"11",1,"12");post(2,1);Detail d=query.get(1L,8L);assertEquals("12.00000000",d.getTargetUnitPrice());assertEquals("11.00000000",d.getCurrentUnitPrice());assertEquals("270.00",d.getImpacts().get(0).getAfterAmount());}
    @Test void sourceCandidatesKeepOriginalProjectDataScope(){
        ProjectStockCostAdjustmentPageReqVO q=new ProjectStockCostAdjustmentPageReqVO();q.setPageNo(1);q.setPageSize(10);
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=1.23456789 WHERE id=10");
        cn.iocoder.yudao.framework.common.pojo.PageResult<Source> company=query.sources(q,8L);
        assertEquals(1L,company.getTotal(),"原公司NULL来源沿既有采购权限可见");assertEquals(1,company.getList().size());
        Source source=company.getList().get(0);assertEquals("10",source.getSourceDocumentId());assertEquals("IN10",source.getSourceDocumentNo());assertEquals("10",source.getBatchId());
        assertEquals("10.00000000",source.getOriginalUnitPrice());assertEquals("1.23456789",source.getCurrentUnitPrice());assertEquals("100.0000",source.getInboundQty());assertEquals("40.0000",source.getCurrentRemainingQty());
        assertEquals(1,jdbc.update("UPDATE project_purchase_inbound SET project_id=100 WHERE id=10"));
        assertEquals(0L,query.sources(q,8L).getTotal(),"原项目范围不可见的来源不能借新create权限泄漏");
        // 本对象query授权明确允许查看完整已保存申请和受影响项目，并不反向开放原采购入口。
        assertEquals("1",query.get(1L,8L).getId());
    }
    @Test void concurrentRealPostingProducesOneConsistentReadSnapshot()throws Exception{
        ExecutorService pool=Executors.newSingleThreadExecutor();CountDownLatch snapshotReady=new CountDownLatch(1),written=new CountDownLatch(1);
        try{Future<Detail> read=pool.submit(()->{login(1);TransactionTemplate t=new TransactionTemplate(tx);return t.execute(s->{
            assertRr();jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_adjustment",Integer.class);snapshotReady.countDown();try{assertTrue(written.await(15,TimeUnit.SECONDS));}catch(InterruptedException e){throw new IllegalStateException(e);}return query.get(1L,8L);});});
            assertTrue(snapshotReady.await(10,TimeUnit.SECONDS));post(1,0);written.countDown();Detail old=read.get(15,TimeUnit.SECONDS);assertEquals("finance_pending",old.getStatus());assertTrue(old.getVouchers().isEmpty());assertTrue(old.getImpacts().isEmpty());assertEquals("posted",query.get(1L,8L).getStatus());
        }finally{written.countDown();pool.shutdownNow();}
    }
    @Test void invalidPageAndUnknownStatusAreNotSilentEmptyPages(){ProjectStockCostAdjustmentPageReqVO q=new ProjectStockCostAdjustmentPageReqVO();q.setPageNo(1);q.setPageSize(10);q.setStatus("approved");assertThrows(ServiceException.class,()->query.page(q,8L));q.setStatus(null);q.setWarehouseId("1e2");assertThrows(ServiceException.class,()->query.page(q,8L));}
    @Test void realJsonNullSnapshotsFailWhileEmptyObjectsAndExactNestedValuesRemainValid(){
        jdbc.update("INSERT INTO project_operation_log(id,object_code,biz_id,action_type,action_name,operator_user_id,before_snapshot,after_snapshot,tenant_id) VALUES(99,'project_stock_cost_adjustment',1,'warehouse_check','仓库核对',8,'{}','{}',1)");
        Detail empty=query.get(1L,8L);assertTrue(empty.getLogs().get(0).getBeforeSnapshot().isEmpty());assertTrue(empty.getLogs().get(0).getAfterSnapshot().isEmpty());
        jdbc.update("UPDATE project_operation_log SET before_snapshot='null' WHERE id=99");
        assertEquals("NULL",jdbc.queryForObject("SELECT JSON_TYPE(before_snapshot) FROM project_operation_log WHERE id=99",String.class));
        assertEquals("库存成本调整查询失败：原操作日志快照不可读取",assertThrows(ServiceException.class,()->query.get(1L,8L)).getMessage());
        jdbc.update("UPDATE project_operation_log SET before_snapshot='{}',after_snapshot='null' WHERE id=99");
        assertEquals("库存成本调整查询失败：原操作日志快照不可读取",assertThrows(ServiceException.class,()->query.get(1L,8L)).getMessage());
        jdbc.update("UPDATE project_operation_log SET after_snapshot='[]' WHERE id=99");assertThrows(ServiceException.class,()->query.get(1L,8L));
        jdbc.update("UPDATE project_operation_log SET after_snapshot=? WHERE id=99","{\"id\":9007199254740993,\"values\":[1.23456789,true,null]}");
        Map<String,Object> saved=query.get(1L,8L).getLogs().get(0).getAfterSnapshot();assertEquals("9007199254740993",saved.get("id"));assertEquals(Arrays.asList("1.23456789",true,null),saved.get("values"));
    }
}
