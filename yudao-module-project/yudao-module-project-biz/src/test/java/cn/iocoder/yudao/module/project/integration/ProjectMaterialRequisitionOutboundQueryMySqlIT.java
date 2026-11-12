package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** 先在原Controller get/page上观察业务红；有效事实由真实B批准链产生。 */
class ProjectMaterialRequisitionOutboundQueryMySqlIT extends ProjectMaterialRequisitionOutboundQueryMySqlSupport {
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void existingDetailAndPageExposeRealFifoSummary(String owner){
        batches();long id=create(owner,item(11,20,"30"));service.approveMaterialRequisition(id,77L);
        String before=snapshot();trace.sql.clear();
        JsonNode detail=JSON.valueToTree(controller.getMaterialRequisition(id).getData());
        JsonNode summary=detail.path("outboundSummary");
        assertEquals("POSTED",summary.path("resultStatus").asText());assertEquals("60.00",summary.path("originalBookingAmount").asText());
        assertEquals("60.00",summary.path("effectiveAmount").asText());assertEquals("2026-11-02",summary.path("costDate").asText());
        JsonNode page=JSON.valueToTree(controller.getMaterialRequisitionPage(new ProjectMaterialRequisitionPageReqVO()).getData());
        assertEquals(summary,page.path("list").get(0).path("outboundSummary"));
        assertEquals(summary,JSON.valueToTree(controller.getMaterialRequisitionVersionChain(id).getData()).get(0).path("outboundSummary"));
        assertEquals(summary,JSON.valueToTree(mobile.getMyMaterialRequisition(id).getData()).path("outboundSummary"));
        assertEquals(summary,JSON.valueToTree(mobile.getMyMaterialRequisitionPage(new ProjectMaterialRequisitionPageReqVO()).getData()).path("list").get(0).path("outboundSummary"));
        assertEquals(summary,JSON.valueToTree(mobile.getMyMaterialRequisitionVersionChain(id).getData()).get(0).path("outboundSummary"));
        assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void existingDetailRejectsPartialNewFactsInsteadOfShowingQuote(){
        batches();long id=create("PROJECT",item(11,20,"30"));service.approveMaterialRequisition(id,77L);
        jdbc.update("DELETE FROM project_stock_batch_consumption WHERE batch_id=501");
        String before=snapshot();trace.sql.clear();
        ServiceException error=assertThrows(ServiceException.class,()->controller.getMaterialRequisition(id));
        assertTrue(error.getMessage().startsWith("领料出库查询失败："));
        assertTrue(assertThrows(ServiceException.class,()->mobile.getMyMaterialRequisition(id)).getMessage().startsWith("领料出库查询失败："));
        assertEquals(before,snapshot());assertReadOnlySql();
    }
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void currentCostAndBatchPriceRemainSeparateFromOriginalSnapshots(String owner){
        batches();long id=create(owner,item(11,20,"30"));service.approveMaterialRequisition(id,77L);
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1 WHERE id=501");
        jdbc.update("UPDATE "+("PROJECT".equals(owner)?"project_cost_ledger":"project_company_cost")+" SET amount=70 WHERE source_id=?",id);
        String before=snapshot();trace.sql.clear();ProjectMaterialRequisitionOutboundRespVO result=outbound(id,null);
        assertEquals("60.00",result.getSummary().getOriginalBookingAmount());assertEquals("70.00",result.getSummary().getEffectiveAmount());
        assertEquals("2026-11-02T16:00:00",result.getSummary().getOutboundTime());assertEquals("2026-11-02",result.getSummary().getCostDate());
        ProjectMaterialRequisitionOutboundRespVO.Allocation first=result.getWarehouses().get(0).getItems().get(0).getAllocations().get(0);
        decimal("1.5",first.getConsumedUnitPrice());decimal("30",first.getConsumedAmount());decimal("2",first.getEffectiveUnitPrice());decimal("40",first.getEffectiveAmount());
        assertEquals(0,first.getConsumedPriceVersion());assertEquals(1,first.getEffectivePriceVersion());assertEquals("stock_initialization",first.getSourceType());assertEquals("2026-09-01T00:00:00",first.getInboundTime());
        JsonNode json=JSON.valueToTree(result);assertTrue(json.path("requisitionId").isTextual());assertTrue(json.path("warehouses").get(0).path("warehouseId").isTextual());
        assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void fullPrecisionLongIdsAndWholeDocumentRounding(){
        batch(9007199254740993L,11,20,"2","1.23456789","2026-09-01");batch(9007199254740994L,12,20,"1","1.23456789","2026-09-01");
        long id=create("COMPANY",item(11,20,"1"),item(11,20,"1"),item(12,20,"1"));service.approveMaterialRequisition(id,77L);
        ProjectMaterialRequisitionOutboundRespVO result=outbound(id,null);assertEquals("3.70",result.getSummary().getOriginalBookingAmount());
        assertEquals(2,result.getWarehouses().size());assertEquals(2,result.getWarehouses().get(0).getItems().size());
        ProjectMaterialRequisitionOutboundRespVO.Allocation allocation=result.getWarehouses().get(0).getItems().get(0).getAllocations().get(0);
        assertEquals("9007199254740993",allocation.getBatchId());decimal("1.23456789",allocation.getConsumedAmount());decimal("2.46913578",result.getWarehouses().get(0).getOriginalAmount());
    }
    @Test void warehouseAmountsAreNotRoundedBeforeBooking(){
        batch(501,11,20,"1","0.005","2026-09-01");batch(502,12,20,"1","0.005","2026-09-01");
        long id=create("PROJECT",item(11,20,"1"),item(12,20,"1"));service.approveMaterialRequisition(id,77L);
        ProjectMaterialRequisitionOutboundRespVO result=outbound(id,11L);assertEquals("0.01",result.getSummary().getOriginalBookingAmount());assertEquals(1,result.getWarehouses().size());
        decimal("0.005",result.getWarehouses().get(0).getOriginalAmount());decimal("0.005",result.getWarehouses().get(0).getEffectiveAmount());
    }
    @Test void zeroPriceAndTinyProductsRemainExact(){
        batch(501,11,20,"1","0","2026-09-01");batch(502,12,20,"1","1.23456789","2026-09-01");
        long id=create("COMPANY",item(11,20,"1"),item(12,20,"0.0001"));service.approveMaterialRequisition(id,77L);
        ProjectMaterialRequisitionOutboundRespVO result=outbound(id,null);assertEquals("0.00",result.getSummary().getEffectiveAmount());
        decimal("0",result.getWarehouses().get(0).getItems().get(0).getAllocations().get(0).getConsumedAmount());
        decimal("0.000123456789",result.getWarehouses().get(1).getItems().get(0).getAllocations().get(0).getConsumedAmount());
    }
    @Test void originalAuthorizationPrecedesFactsAndUniRemainsOwnOnly(){
        batches();long id=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(id,77L);
        jdbc.update("UPDATE project_material_requisition SET applicant_user_id=8,creator='8' WHERE id=?",id);
        assertEquals("POSTED",outbound(id,null).getSummary().getResultStatus());
        trace.sql.clear();assertThrows(ServiceException.class,()->mobile.getMyMaterialRequisitionOutbound(id));assertNoFacts();
        restrictDepartments(9L);trace.sql.clear();assertThrows(ServiceException.class,()->outbound(id,null));assertNoFacts();
        restrictDepartments(8L);login(2L,7L);trace.sql.clear();assertThrows(ServiceException.class,()->outbound(id,null));assertNoFacts();
    }
    @Test void warehousePageGroupsSourceOnceAndFiltersBeforePagination(){
        batch(501,11,20,"20","1.5","2026-09-01");batch(502,12,20,"20","3","2026-09-01");
        long first=create("PROJECT",item(11,20,"1"),item(11,20,"2"),item(12,20,"1"));service.approveMaterialRequisition(first,77L);
        long second=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(second,77L);
        long hidden=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(hidden,77L);jdbc.update("UPDATE project_material_requisition SET applicant_dept_id=9 WHERE id=?",hidden);
        ProjectMaterialRequisitionOutboundPageReqVO request=new ProjectMaterialRequisitionOutboundPageReqVO();request.setWarehouseId(11L);request.setPageSize(1);request.setPageNo(1);
        String before=snapshot();trace.sql.clear();cn.iocoder.yudao.framework.common.pojo.PageResult<ProjectMaterialRequisitionOutboundRespVO> page=controller.getMaterialRequisitionOutboundPage(request).getData();
        assertEquals(2L,page.getTotal());assertEquals(String.valueOf(second),page.getList().get(0).getRequisitionId());
        request.setPageNo(2);page=controller.getMaterialRequisitionOutboundPage(request).getData();assertEquals(2L,page.getTotal());assertEquals(String.valueOf(first),page.getList().get(0).getRequisitionId());
        assertEquals(1,page.getList().get(0).getWarehouses().size());assertEquals("11",page.getList().get(0).getWarehouses().get(0).getWarehouseId());assertEquals(2,page.getList().get(0).getWarehouses().get(0).getItems().size());
        request.setPageNo(1);request.setWarehouseId(12L);page=controller.getMaterialRequisitionOutboundPage(request).getData();assertEquals(1L,page.getTotal());assertEquals("12",page.getList().get(0).getWarehouses().get(0).getWarehouseId());
        request.setRequisitionNo("NOT-MATCHING");assertEquals(0L,controller.getMaterialRequisitionOutboundPage(request).getData().getTotal());assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void summariesReadFactsInBatchesAndAllowStoppedWarehouseHistory(){
        batches();for(int i=0;i<3;i++){long id=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(id,77L);}
        jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=11");trace.sql.clear();
        assertEquals(3,controller.getMaterialRequisitionPage(new ProjectMaterialRequisitionPageReqVO()).getData().getList().size());
        assertEquals(1,trace.sql.stream().filter(sql->sql.contains("select * from project_stock_batch_consumption")).count());assertReadOnlySql();
    }
    @ParameterizedTest @ValueSource(strings={"processing","rejected","confirmed"})
    void unpostedAndLegacyHaveNoInventedMoneyOrTime(String status){
        long id=create("PROJECT",item(11,20,"1"));jdbc.update("UPDATE project_material_requisition SET approval_status=? WHERE id=?",status,id);
        ProjectMaterialRequisitionOutboundRespVO result=outbound(id,null);assertEquals("confirmed".equals(status)?"LEGACY_NO_FIFO":"NOT_POSTED",result.getSummary().getResultStatus());
        assertNull(result.getSummary().getEffectiveAmount());assertNull(result.getSummary().getOriginalBookingAmount());assertNull(result.getSummary().getOutboundTime());assertNull(result.getSummary().getCostDate());assertTrue(result.getWarehouses().isEmpty());
    }
    @ParameterizedTest @ValueSource(strings={
        "DELETE FROM project_stock_batch_consumption WHERE batch_id=501",
        "DELETE FROM project_stock_ledger WHERE id=(SELECT stock_ledger_id FROM project_stock_batch_consumption WHERE batch_id=501)",
        "UPDATE project_stock_batch_consumption SET deleted=1 WHERE batch_id=501",
        "UPDATE project_stock_ledger SET deleted=1 WHERE direction='out'",
        "UPDATE project_stock_batch SET deleted=1 WHERE id=501",
        "UPDATE project_material_requisition_item SET deleted=1",
        "UPDATE project_cost_ledger SET deleted=1 WHERE cost_type='material'",
        "UPDATE project_cost_ledger SET occur_date='2026-10-31' WHERE cost_type='material'",
        "UPDATE project_cost_ledger SET source_document_id=-1 WHERE cost_type='material'",
        "UPDATE project_cost_ledger SET amount=-1 WHERE cost_type='material'",
        "UPDATE project_stock_ledger SET project_id=999 WHERE direction='out'",
        "UPDATE project_stock_ledger SET warehouse_code='B' WHERE direction='out'",
        "UPDATE project_stock_batch_consumption SET unit_price=9 WHERE batch_id=501",
        "UPDATE project_stock_ledger SET biz_type='wrong' WHERE direction='out'",
        "UPDATE project_stock_batch_consumption SET biz_id=-1 WHERE batch_id=501",
        "UPDATE project_stock_batch SET source_type='wrong' WHERE id=501",
        "UPDATE project_stock_batch SET effective_unit_price=-1 WHERE id=501",
        "UPDATE project_stock_batch SET price_version=-1 WHERE id=501",
        "UPDATE project_stock_batch_consumption SET biz_item_id=9999 WHERE batch_id=501",
        "UPDATE project_material_requisition_item SET qty=31",
        "UPDATE project_material_requisition SET approval_status='processing'"})
    void damagedFactsRejectWithoutWriting(String corruption){
        batches();long id=create("PROJECT",item(11,20,"30"));service.approveMaterialRequisition(id,77L);jdbc.execute(corruption);
        String before=snapshot();trace.sql.clear();ServiceException error=assertThrows(ServiceException.class,()->outbound(id,null));
        assertTrue(error.getMessage().startsWith("领料出库查询失败："),error.getMessage());assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void sourceAndSummaryStayInOneSnapshotAcrossApproval()throws Exception{
        batches();long id=create("COMPANY",item(11,20,"30"));trace.pauseAfterHeader();
        ExecutorService executor=Executors.newSingleThreadExecutor(r->new Thread(r,"ph2032-query-reader"));
        Future<JsonNode> pending=executor.submit(()->{login(1L,7L);try{return JSON.valueToTree(controller.getMaterialRequisition(id).getData());}finally{cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();org.springframework.security.core.context.SecurityContextHolder.clearContext();}});
        try{assertTrue(trace.headerRead.await(10,TimeUnit.SECONDS));service.approveMaterialRequisition(id,77L);trace.release();
            JsonNode before=pending.get(15,TimeUnit.SECONDS);assertEquals("processing",before.path("approvalStatus").asText());assertEquals("NOT_POSTED",before.path("outboundSummary").path("resultStatus").asText());
            assertEquals("POSTED",JSON.valueToTree(controller.getMaterialRequisition(id).getData()).path("outboundSummary").path("resultStatus").asText());
        }finally{trace.release();executor.shutdownNow();assertTrue(executor.awaitTermination(5,TimeUnit.SECONDS));}
    }
    @ParameterizedTest @ValueSource(longs={12,999}) void postedSourceWithoutRequestedWarehouseFails(Long warehouse){
        batches();long id=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(id,77L);String before=snapshot();trace.sql.clear();
        assertEquals("领料出库查询失败：原单在指定仓库无出库记录",assertThrows(ServiceException.class,()->outbound(id,warehouse)).getMessage());assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void hiddenWarehouseCorruptionRejectsEvenFilteredDetail(){
        batch(501,11,20,"2","1.5","2026-09-01");batch(502,12,20,"2","3","2026-09-01");long id=create("PROJECT",item(11,20,"1"),item(12,20,"1"));service.approveMaterialRequisition(id,77L);
        jdbc.update("UPDATE project_stock_batch_consumption SET amount=999 WHERE batch_id=502");String before=snapshot();trace.sql.clear();
        assertTrue(assertThrows(ServiceException.class,()->outbound(id,11L)).getMessage().startsWith("领料出库查询失败："));assertEquals(before,snapshot());assertReadOnlySql();
    }
    @ParameterizedTest @ValueSource(strings={
        "DELETE FROM project_company_cost WHERE source_type='MATERIAL_REQUISITION'",
        "UPDATE project_company_cost SET deleted=1 WHERE source_type='MATERIAL_REQUISITION'",
        "UPDATE project_company_cost SET occur_date='2026-10-31' WHERE source_type='MATERIAL_REQUISITION'",
        "UPDATE project_company_cost SET source_document_id=-1 WHERE source_type='MATERIAL_REQUISITION'",
        "INSERT INTO project_company_cost(occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,tenant_id) SELECT occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,tenant_id FROM project_company_cost WHERE source_type='MATERIAL_REQUISITION'"})
    void companyCostMissingDeletedWrongOrDuplicateRejects(String corruption){
        batches();long id=create("COMPANY",item(11,20,"30"));service.approveMaterialRequisition(id,77L);jdbc.execute(corruption);String before=snapshot();trace.sql.clear();
        assertTrue(assertThrows(ServiceException.class,()->outbound(id,null)).getMessage().startsWith("领料出库查询失败："));assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void additionalProjectCostForDocumentRejects(){
        batches();long id=create("PROJECT",item(11,20,"30"));service.approveMaterialRequisition(id,77L);
        jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,source_document_id,cost_type,amount,occur_date,tenant_id) VALUES(100,'material_requisition',-1,?,'material',60,'2026-11-02',1)",id);
        String before=snapshot();trace.sql.clear();assertEquals("领料出库查询失败：项目成本事实缺失或重复",assertThrows(ServiceException.class,()->outbound(id,null)).getMessage());assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void twoInboundSourcesAndPersistedRevisionsPreserveOriginalSixtyAndCurrentSeventy(){
        batches();inboundSource(501,"project_purchase_inbound","CG-RK-501");inboundSource(502,"product_inbound","YS-RK-502");
        long id=create("PROJECT",item(11,20,"30"));service.approveMaterialRequisition(id,77L);
        JsonNode original=JSON.valueToTree(outbound(id,null));assertEquals("60.00",original.path("summary").path("effectiveAmount").asText());
        JsonNode originalRows=original.path("warehouses").get(0).path("items").get(0).path("allocations");
        assertEquals("CG-RK-501",originalRows.get(0).path("sourceDocumentNo").asText());assertEquals("YS-RK-502",originalRows.get(1).path("sourceDocumentNo").asText());
        assertTrue(originalRows.get(0).path("priceRevisions").isArray());assertEquals(0,originalRows.get(0).path("priceRevisions").size());
        revision(9007199254740993L,501,1,"1.5","2",1);jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1 WHERE id=501");jdbc.update("UPDATE project_cost_ledger SET amount=70 WHERE source_id=?",id);
        String before=snapshot();trace.sql.clear();JsonNode changed=JSON.valueToTree(outbound(id,null));
        assertEquals("60.00",changed.path("summary").path("originalBookingAmount").asText());assertEquals("70.00",changed.path("summary").path("effectiveAmount").asText());
        JsonNode rows=changed.path("warehouses").get(0).path("items").get(0).path("allocations");
        for(int i=0;i<2;i++){assertEquals(originalRows.get(i).path("qty"),rows.get(i).path("qty"));assertEquals(originalRows.get(i).path("consumedAmount"),rows.get(i).path("consumedAmount"));}
        JsonNode history=rows.get(0).path("priceRevisions");assertEquals(1,history.size());assertEquals("9007199254740993",history.get(0).path("revisionId").asText());assertEquals(1,history.get(0).path("version").asInt());
        assertEquals("9007199254740993",history.get(0).path("costAdjustmentId").asText());decimal("1.5",history.get(0).path("beforeUnitPrice").asText());decimal("2",history.get(0).path("afterUnitPrice").asText());
        assertEquals("价格确认",history.get(0).path("reason").asText());assertEquals("77",history.get(0).path("operatorUserId").asText());assertEquals("操作人77",history.get(0).path("operatorName").asText());assertEquals("2026-11-03 09:10:11",history.get(0).path("operateTime").asText());
        assertFalse(history.get(0).has("beforeAmount"));assertFalse(history.get(0).has("qty"));assertEquals(0,rows.get(1).path("priceRevisions").size());assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void initializationHasNoInventedDocumentAndRevisionOrderPreservesEightPlacesAndZero(){
        batch(501,11,20,"1","1.23456789","2026-09-01");long id=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(id,77L);
        revision(801,501,2,"2.87654321","0",1);revision(802,501,1,"1.23456789","2.87654321",1);revision(803,501,1,"9","8",2);
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=0,price_version=2 WHERE id=501");jdbc.update("UPDATE project_company_cost SET amount=0 WHERE source_id=?",id);
        String before=snapshot();trace.sql.clear();JsonNode row=allocationJson(id);
        assertTrue(row.has("sourceDocumentNo"));assertTrue(row.path("sourceDocumentNo").isNull());assertEquals("stock_initialization",row.path("sourceType").asText());
        JsonNode history=row.path("priceRevisions");assertEquals(2,history.size());assertEquals(1,history.get(0).path("version").asInt());assertEquals(2,history.get(1).path("version").asInt());
        assertEquals("1.23456789",history.get(0).path("beforeUnitPrice").asText());assertEquals("2.87654321",history.get(0).path("afterUnitPrice").asText());decimal("0",history.get(1).path("afterUnitPrice").asText());
        decimal("1.23456789",row.path("consumedAmount").asText());decimal("0",row.path("effectiveAmount").asText());assertEquals(before,snapshot());assertReadOnlySql();
    }
    @ParameterizedTest @ValueSource(strings={"deleted=1","tenant_id=2","inbound_no=''"})
    void unavailableSourceCannotBecomeEmptyDocumentNumber(String corruption){
        batches();inboundSource(501,"project_purchase_inbound","CG-501");long id=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(id,77L);
        jdbc.update("UPDATE project_purchase_inbound SET "+corruption+" WHERE id=501");String before=snapshot();trace.sql.clear();
        assertEquals("领料出库查询失败：入库批次来源记录异常",assertThrows(ServiceException.class,()->outbound(id,null)).getMessage());assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void revisionReadFailureDoesNotReturnSuccessfulEmptyHistory(){
        batches();long id=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(id,77L);revision(801,501,1,"1.5","2",1);
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1 WHERE id=501");String before=snapshot();
        jdbc.execute("RENAME TABLE project_stock_batch_price_revision TO ph2033_revision_unavailable");
        try{trace.sql.clear();assertEquals("领料出库查询失败：出库事实读取未完成，请重试或联系管理员核对",assertThrows(ServiceException.class,()->outbound(id,null)).getMessage());assertReadOnlySql();}
        finally{jdbc.execute("RENAME TABLE ph2033_revision_unavailable TO project_stock_batch_price_revision");}
        assertEquals(before,snapshot());
    }
    @ParameterizedTest @ValueSource(strings={"deleted=1","after_unit_price=-1","version=0"})
    void invalidExistingHistoryCannotBecomeEmptySuccess(String corruption){
        batches();long id=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(id,77L);revision(801,501,1,"1.5","2",1);
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1 WHERE id=501");jdbc.update("UPDATE project_stock_batch_price_revision SET "+corruption+" WHERE id=801");
        String before=snapshot();trace.sql.clear();assertEquals("领料出库查询失败：批次当前价格或版本异常",assertThrows(ServiceException.class,()->outbound(id,null)).getMessage());assertEquals(before,snapshot());assertReadOnlySql();
    }
    @Test void sourceAndHistoryUseSnapshotEstablishedBeforeConcurrentPriceChange()throws Exception{
        batches();inboundSource(501,"project_purchase_inbound","CG-ORIGINAL");long id=create("COMPANY",item(11,20,"1"));service.approveMaterialRequisition(id,77L);trace.pauseAfterHeader();
        ExecutorService executor=Executors.newSingleThreadExecutor(r->new Thread(r,"ph2032-query-reader"));
        Future<JsonNode> pending=executor.submit(()->{login(1L,7L);try{return allocationJson(id);}finally{cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();org.springframework.security.core.context.SecurityContextHolder.clearContext();}});
        try{assertTrue(trace.headerRead.await(10,TimeUnit.SECONDS));
            new org.springframework.transaction.support.TransactionTemplate(tx).execute(status->{revision(801,501,1,"1.5","2",1);jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1 WHERE id=501");jdbc.update("UPDATE project_purchase_inbound SET inbound_no='CG-CHANGED' WHERE id=501");jdbc.update("UPDATE project_company_cost SET amount=2 WHERE source_id=?",id);return null;});
            trace.release();JsonNode old=pending.get(15,TimeUnit.SECONDS);assertTrue(trace.headerReadInsideTransaction);assertEquals("CG-ORIGINAL",old.path("sourceDocumentNo").asText());assertEquals(0,old.path("priceRevisions").size());decimal("1.5",old.path("effectiveUnitPrice").asText());
            JsonNode current=allocationJson(id);assertEquals("CG-CHANGED",current.path("sourceDocumentNo").asText());assertEquals(1,current.path("priceRevisions").size());decimal("2",current.path("effectiveUnitPrice").asText());
        }finally{trace.release();executor.shutdownNow();assertTrue(executor.awaitTermination(5,TimeUnit.SECONDS));}
    }
    JsonNode allocationJson(long id){return JSON.valueToTree(outbound(id,null)).path("warehouses").get(0).path("items").get(0).path("allocations").get(0);}
    void inboundSource(long batch,String type,String no){
        if("project_purchase_inbound".equals(type))jdbc.update("INSERT INTO project_purchase_inbound(id,inbound_no,project_id,plan_approval_id,plan_no,inbound_date,total_qty,status,tenant_id) VALUES(?,?,200,1,'PLAN','2026-09-01',20,'confirmed',1)",batch,no);
        else jdbc.update("INSERT INTO project_product_inbound(id,inbound_no,project_id,inbound_date,status,tenant_id) VALUES(?,?,200,'2026-09-01','confirmed',1)",batch,no);
        jdbc.update("UPDATE project_stock_batch SET source_type=?,source_document_id=? WHERE id=?",type,batch,batch);
    }
    void revision(long id,long batch,int version,String before,String after,long tenant){
        jdbc.update("INSERT INTO project_stock_batch_price_revision(id,batch_id,version,cost_adjustment_id,before_unit_price,after_unit_price,reason,creator,create_time,tenant_id) VALUES(?,?,?,?,?,?,'价格确认','77','2026-11-03 09:10:11',?)",id,batch,version,id,new java.math.BigDecimal(before),new java.math.BigDecimal(after),tenant);
    }
    ProjectMaterialRequisitionOutboundRespVO outbound(long id,Long warehouse){return controller.getMaterialRequisitionOutbound(id,warehouse).getData();}
    void assertNoFacts(){assertTrue(trace.sql.stream().noneMatch(sql->sql.contains("project_stock_batch")||sql.contains("project_stock_ledger")||sql.contains("project_cost_ledger")||sql.contains("project_company_cost")),trace.sql.toString());}
    void assertReadOnlySql(){assertTrue(trace.sql.stream().noneMatch(sql->sql.contains("for update")||sql.contains("for share")||sql.matches(".*\\|(insert|update|delete|alter|create|drop) .*")),trace.sql.toString());}
}
