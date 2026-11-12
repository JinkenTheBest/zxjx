package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectPurchaseInboundDetailQueryMySqlIT extends ProjectPurchaseInboundDetailQueryMySqlSupport {
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void actualSourceBatchPricesAndSpecificationsAreReadOnly(String owner){
        long id=posted(owner);jdbc.update("UPDATE project_material SET spec_model='当前规格' WHERE id=20");
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=1.23456789,price_version=2 WHERE source_document_id=?",id);
        String before=snapshotAll();grant("query");reads.sql.clear();JsonNode result=detail(id);JsonNode line=result.path("items").get(0);
        assertEquals("RECORDED",result.path("batchStatus").asText());assertEquals("当前规格",line.path("specModel").asText());
        assertEquals("确认规格",line.path("batchSpecModel").asText());assertTrue(line.path("batchId").isTextual());
        assertEquals(jdbc.queryForObject("SELECT id FROM project_stock_batch WHERE source_document_id=?",String.class,id),line.path("batchId").asText());
        assertEquals("PROJECT".equals(owner)?101:102,line.path("planItemId").asLong());
        assertEquals("1.23456789",line.path("effectiveUnitPrice").asText());assertEquals(2,line.path("priceVersion").asInt());
        assertEquals(0,new java.math.BigDecimal("PROJECT".equals(owner)?"1.23":"2.35").compareTo(new java.math.BigDecimal(line.path("originalUnitPrice").asText())));
        assertEquals(before,snapshotAll());readOnly();
    }
    @Test void partialBatchFactsCannotMasqueradeAsNoBatchHistory(){
        long id=create("COMPANY",102,103);controller.confirm(id);jdbc.update("DELETE FROM project_stock_batch WHERE purchase_plan_item_id=103");
        String before=snapshotAll();reads.sql.clear();ServiceException error=assertThrows(ServiceException.class,()->controller.get(id));
        assertTrue(error.getMessage().startsWith("采购入库详情查询失败："));assertEquals(before,snapshotAll());readOnly();
    }
    @ParameterizedTest @ValueSource(strings={"draft","confirmed","reversed"})
    void absentBatchesAreExplicitWithoutInventedPrices(String status){
        long id=create("COMPANY",102);jdbc.update("UPDATE project_purchase_inbound SET status=? WHERE id=?",status,id);
        String before=snapshotAll();reads.sql.clear();JsonNode result=detail(id);JsonNode row=result.path("items").get(0);
        assertEquals("draft".equals(status)?"NOT_CONFIRMED":"NO_BATCH_RECORD",result.path("batchStatus").asText());
        for(String name:new String[]{"batchId","batchSpecModel","originalUnitPrice","effectiveUnitPrice","priceVersion"})assertTrue(row.has(name)&&row.path(name).isNull(),name);
        assertEquals(0,new java.math.BigDecimal("2.35").compareTo(row.path("unitPrice").decimalValue()),"当前单据原价保留");
        assertEquals(before,snapshotAll());readOnly();
    }
    @Test void originalAuthorizationAndQueryMenuPrecedeFacts(){
        long id=posted("COMPANY");grant("create");reads.sql.clear();assertThrows(AccessDeniedException.class,()->controller.get(id));noFacts();
        grant();reads.sql.clear();assertThrows(AccessDeniedException.class,()->controller.get(id));noFacts();
        grant("query");scope("none");assertEquals("RECORDED",detail(id).path("batchStatus").asText());
        seedPurchase(700,201L,100,104,1);reads.sql.clear();assertThrows(ServiceException.class,()->controller.get(700L));noFacts();
        login(2L);reads.sql.clear();assertThrows(ServiceException.class,()->controller.get(id));noFacts();
    }
    @Test void splitSourceWarehousesAndLongBatchIdsStayExact(){
        long first=create("COMPANY",102);long second=controller.create(request("COMPANY",null,12,103)).getData();controller.confirm(first);controller.confirm(second);
        jdbc.update("UPDATE project_stock_batch SET id=9007199254740993 WHERE source_document_id=?",first);
        String before=snapshotAll();reads.sql.clear();JsonNode result=detail(first);assertEquals(1,result.path("items").size());
        JsonNode item=result.path("items").get(0);assertEquals("9007199254740993",item.path("batchId").asText());assertEquals(102,item.path("planItemId").asLong());assertEquals(11,item.path("warehouseId").asLong());
        assertFalse(result.toString().contains("consumptions"));assertFalse(result.toString().contains("costAdjustment"));assertEquals(before,snapshotAll());readOnly();
    }
    @ParameterizedTest @ValueSource(strings={
        "UPDATE project_stock_batch SET deleted=1",
        "UPDATE project_stock_batch SET source_type='wrong'",
        "UPDATE project_stock_batch SET source_id=9999",
        "UPDATE project_stock_batch SET source_document_id=9999",
        "UPDATE project_stock_batch SET purchase_plan_item_id=101",
        "UPDATE project_stock_batch SET warehouse_id=12",
        "UPDATE project_stock_batch SET warehouse_code='B'",
        "UPDATE project_stock_batch SET material_id=21",
        "UPDATE project_stock_batch SET stock_ledger_id=9999",
        "UPDATE project_stock_batch SET original_unit_price=9",
        "UPDATE project_stock_batch SET effective_unit_price=-1",
        "UPDATE project_stock_batch SET price_version=-1",
        "UPDATE project_stock_batch SET inbound_qty=9",
        "UPDATE project_stock_batch SET inbound_time='2026-10-01'",
        "UPDATE project_stock_ledger SET deleted=1",
        "UPDATE project_stock_ledger SET project_id=200",
        "UPDATE project_stock_ledger SET amount=9",
        "UPDATE project_purchase_inbound SET status='draft'"})
    void brokenFactsFailWithoutChanges(String corruption){
        long id=posted("COMPANY");jdbc.execute(corruption);String before=snapshotAll();reads.sql.clear();
        assertTrue(assertThrows(ServiceException.class,()->controller.get(id)).getMessage().startsWith("采购入库详情查询失败："));assertEquals(before,snapshotAll());readOnly();
    }
    @Test void deletedLineAndExtraBatchAreNotHidden(){
        long id=create("COMPANY",102,103);controller.confirm(id);jdbc.update("UPDATE project_purchase_inbound_item SET deleted=1 WHERE plan_item_id=103");
        assertThrows(ServiceException.class,()->controller.get(id));jdbc.update("UPDATE project_purchase_inbound_item SET deleted=0 WHERE plan_item_id=103");
        jdbc.update("INSERT INTO project_stock_batch(source_type,source_id,source_document_id,purchase_plan_item_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version,tenant_id) SELECT source_type,9999,source_document_id,purchase_plan_item_id,9999,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version,tenant_id FROM project_stock_batch LIMIT 1");
        String before=snapshotAll();assertThrows(ServiceException.class,()->controller.get(id));assertEquals(before,snapshotAll());
    }
    @Test void reversedDocumentAndNullableSpecificationsRemainReadOnly(){
        jdbc.update("UPDATE project_material SET spec_model=NULL WHERE id=20");long id=posted("COMPANY");
        // 读场景使用原service内部冲销；审批资格的全链路属于已验收B2，不伪称此处执行了真实引擎。
        service.reverse(id,7L,"测试只读已冲销原单");String before=snapshotAll();reads.sql.clear();JsonNode result=detail(id);
        assertEquals("reversed",result.path("status").asText());assertEquals("RECORDED",result.path("batchStatus").asText());
        assertTrue(result.path("items").get(0).path("specModel").isNull());assertTrue(result.path("items").get(0).path("batchSpecModel").isNull());assertEquals(before,snapshotAll());readOnly();
    }
    @Test void actualOtherProjectConsumptionDoesNotLeakOrCauseExtraReads(){
        long id=posted("COMPANY");
        cn.iocoder.yudao.module.project.service.material.ProjectStockFifoReqDTO request=cn.iocoder.yudao.module.project.service.material.ProjectStockFifoReqDTO.builder()
                .bizType(cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.MATERIAL_REQUISITION).bizId(701L).bizNo("LL-701").projectId(201L).operatorUserId(88L)
                .lines(java.util.Collections.singletonList(cn.iocoder.yudao.module.project.service.material.ProjectStockFifoReqDTO.Line.builder().bizItemId(702L).warehouseId(11L).materialId(20L).qty(java.math.BigDecimal.ONE).build())).build();
        assertDecimal("2.35",fifo.consume(request).getTotalAmount());assertEquals(1,count("project_stock_batch_consumption"));
        assertEquals(201L,jdbc.queryForObject("SELECT project_id FROM project_stock_ledger WHERE direction='out'",Long.class));
        String before=snapshotAll();grant("query");reads.sql.clear();JsonNode result=detail(id);
        assertEquals("RECORDED",result.path("batchStatus").asText());assertFalse(result.toString().contains("LL-701"));assertFalse(result.toString().contains("consumptions"));
        assertEquals(before,snapshotAll());readOnly();
    }
    @ParameterizedTest @ValueSource(strings={"draft","confirmed"})
    void normalDraftReplacementKeepsArchivedUnpostedRowsSeparate(String state){
        long id=create("COMPANY",102);
        cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundSaveReqVO edit=request("COMPANY",null,11,102);edit.setId(id);controller.update(edit);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_purchase_inbound_item WHERE inbound_id=? AND deleted=1",Integer.class,id));
        if("confirmed".equals(state))controller.confirm(id);
        String before=snapshotAll();reads.sql.clear();JsonNode result=detail(id);assertEquals(1,result.path("items").size());
        assertEquals("confirmed".equals(state)?"RECORDED":"NOT_CONFIRMED",result.path("batchStatus").asText());assertEquals(before,snapshotAll());readOnly();
    }
    @ParameterizedTest @ValueSource(strings={"confirm","price"})
    void originalHeaderAndFactsUseOneRepeatableReadSnapshot(String change)throws Exception {
        long id="confirm".equals(change)?create("COMPANY",102):posted("COMPANY");reads.pause("project_purchase_inbound");
        ExecutorService executor=Executors.newSingleThreadExecutor(r->new Thread(r,"ph2-029-detail-reader"));
        Future<JsonNode> pending=executor.submit(()->{login(1L);try{return detail(id);}finally{clearLogin();}});
        try{assertTrue(reads.reached.await(10,TimeUnit.SECONDS));
            if("confirm".equals(change))service.confirm(id,7L);else jdbc.update("UPDATE project_stock_batch SET effective_unit_price=9.12345678,price_version=1 WHERE source_document_id=?",id);
            String committed=snapshotAll();reads.release();JsonNode earlier=pending.get(15,TimeUnit.SECONDS);JsonNode later=detail(id);
            if("confirm".equals(change)){assertEquals("draft",earlier.path("status").asText());assertEquals("NOT_CONFIRMED",earlier.path("batchStatus").asText());assertEquals("RECORDED",later.path("batchStatus").asText());}
            else{assertEquals(0,earlier.path("items").get(0).path("priceVersion").asInt());assertEquals("9.12345678",later.path("items").get(0).path("effectiveUnitPrice").asText());assertEquals(1,later.path("items").get(0).path("priceVersion").asInt());}
            assertEquals(committed,snapshotAll());
        }finally{reads.release();executor.shutdownNow();assertTrue(executor.awaitTermination(5,TimeUnit.SECONDS));}
    }
}
