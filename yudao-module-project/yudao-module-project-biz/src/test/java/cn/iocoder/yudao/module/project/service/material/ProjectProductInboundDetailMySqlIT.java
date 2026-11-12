package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PRODUCT_INBOUND;

/** 原来源/确认/余额/流水/批次领域真实MySQL；履约及外围日志替身，不代表确认已自动接批次。 */
class ProjectProductInboundDetailMySqlIT extends ProjectProductInboundDetailMySqlSupport {
    @ParameterizedTest @ValueSource(strings={"0","1.25"})
    void realSourceBatchKeepsOriginalAndEightDigitEffectivePrice(String price)throws Exception{
        long id=create(price);confirmWithBatch(id);
        jdbc.update("UPDATE project_stock_batch SET id=9007199254740993,effective_unit_price=1.23456789,price_version=2 WHERE source_document_id=?",id);
        jdbc.update("UPDATE project_material SET spec_model='当前档案规格' WHERE id=20");
        String before=snapshot();trace.sql.clear();JsonNode result=get(id);
        assertEquals("RECORDED",result.path("batchStatus").asText());JsonNode row=result.path("items").get(0);
        assertEquals("9007199254740993",row.path("batchId").asText());assertTrue(row.path("batchId").isTextual());
        assertEquals("原入库规格",row.path("specModel").asText());assertEquals("原入库规格",row.path("batchSpecModel").asText());
        assertDecimal(price,new BigDecimal(row.path("originalUnitPrice").asText()));assertTrue(row.path("originalUnitPrice").isTextual());
        assertEquals("1.23456789",row.path("effectiveUnitPrice").asText());assertEquals(2,row.path("priceVersion").asInt());
        assertEquals("YS-301",row.path("acceptanceNo").asText());assertEquals("本人项目",result.path("projectName").asText());
        assertReadOnly();assertEquals(before,snapshot());
    }
    @ParameterizedTest @ValueSource(strings={"draft","confirmed","reversed"})
    void completeAbsenceHasNeutralStatusAndLeavesOldRoundedAmount(String status)throws Exception{
        ProjectProductInboundSaveReqVO req=request("1.25");req.getItems().get(0).setQty(new BigDecimal("0.1234"));
        long id=inbound.createProductInbound(req);
        if(!"draft".equals(status))inbound.confirmProductInbound(id,30L);
        if("reversed".equals(status))inbound.reverseProductInbound(id,30L,"原单冲销");
        String before=snapshot();trace.sql.clear();JsonNode result=get(id);
        assertEquals("draft".equals(status)?"NOT_CONFIRMED":"NO_BATCH_RECORD",result.path("batchStatus").asText());
        JsonNode row=result.path("items").get(0);for(String field:Arrays.asList("batchId","batchSpecModel","originalUnitPrice","effectiveUnitPrice","priceVersion"))assertTrue(row.path(field).isNull(),field);
        assertDecimal("0.15",new BigDecimal(row.path("amount").asText()));assertReadOnly();assertEquals(before,snapshot());
    }
    @ParameterizedTest @ValueSource(booleans={false,true})
    void realDraftEditUsesCurrentItemsAndPreservesDeletedHistory(boolean confirm)throws Exception{
        long id=create("1.25");ProjectProductInboundSaveReqVO edit=request("2.50");edit.setId(id);inbound.updateProductInbound(edit);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_product_inbound_item WHERE inbound_id=? AND deleted=1",Integer.class,id));
        if(confirm)confirmWithBatch(id);String before=snapshot();trace.sql.clear();JsonNode result=get(id);
        assertEquals(confirm?"RECORDED":"NOT_CONFIRMED",result.path("batchStatus").asText());assertEquals(1,result.path("items").size());
        assertDecimal("2.50",new BigDecimal(result.path("items").get(0).path("unitPrice").asText()));assertReadOnly();assertEquals(before,snapshot());
    }
    @ParameterizedTest @ValueSource(strings={"deleted=1","source_type='wrong'","source_id=9999","source_document_id=9999","purchase_plan_item_id=777","stock_ledger_id=9999","warehouse_id=12","warehouse_code='B'","material_id=21","inbound_qty=4","original_unit_price=9","effective_unit_price=-1","price_version=-1","inbound_time='2000-01-01'","spec_model='错误规格'","unit='错误单位'"})
    void rejectsDamagedBatchWithoutChangingFacts(String corruption)throws Exception{
        long id=create("1.25");confirmWithBatch(id);jdbc.update("UPDATE project_stock_batch SET "+corruption);
        rejectUnchanged(id);
    }
    @ParameterizedTest @ValueSource(strings={"deleted=1","project_id=102","amount=99","biz_type='wrong'","biz_id=9999","biz_item_id=9999"})
    void rejectsDamagedOriginalLedger(String corruption)throws Exception{
        long id=create("1.25");confirmWithBatch(id);jdbc.update("UPDATE project_stock_ledger SET "+corruption);rejectUnchanged(id);
    }
    @Test void missingOneBatchAndDeletedOriginalLineAreNotEmptySuccess()throws Exception{
        ProjectProductInboundSaveReqVO req=request("1.25");req.setItems(Arrays.asList(req.getItems().get(0),request("2.50").getItems().get(0)));
        long id=inbound.createProductInbound(req);confirmWithBatch(id);jdbc.update("DELETE FROM project_stock_batch ORDER BY id LIMIT 1");rejectUnchanged(id);
        jdbc.update("UPDATE project_product_inbound_item SET deleted=1 WHERE id=(SELECT source_id FROM project_stock_batch LIMIT 1)");rejectUnchanged(id);
    }
    @Test void extraBatchAndDraftWithBatchFail()throws Exception{
        long id=create("1.25");confirmWithBatch(id);
        jdbc.update("INSERT INTO project_stock_batch(source_type,source_id,source_document_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_code,material_name,spec_model,unit,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version,tenant_id) SELECT source_type,9999,source_document_id,9999,warehouse_id,warehouse_code,warehouse_name,material_id,material_code,material_name,spec_model,unit,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version,tenant_id FROM project_stock_batch LIMIT 1");rejectUnchanged(id);
        jdbc.update("DELETE FROM project_stock_batch WHERE source_id=9999");jdbc.update("UPDATE project_product_inbound SET status='draft' WHERE id=?",id);rejectUnchanged(id);
    }
    @Test void hiddenProjectNoProjectScopeAndOtherTenantRejectBeforeBatchRead(){
        long id=create("1.25");confirmWithBatch(id);
        for(int mode=0;mode<3;mode++){
            login(mode==2?2:1,mode==1?31:30);jdbc.update("UPDATE project_product_inbound SET project_id=? WHERE id=?",mode==0?102:101,id);
            trace.sql.clear();assertThrows(ServiceException.class,()->controller.getProductInbound(id));
            assertTrue(trace.sql.stream().noneMatch(s->s.contains("project_stock_batch")),trace.sql.toString());
        }
    }
    @ParameterizedTest @ValueSource(booleans={false,true})
    void originalHeaderAndBatchAreFromOneRepeatableReadSnapshot(boolean priceChange)throws Exception{
        long id=create("1.25");if(priceChange)confirmWithBatch(id);
        ExecutorService pool=Executors.newSingleThreadExecutor(r->new Thread(r,"ph2-033-detail-reader"));trace.pause("ph2-033-detail-reader");
        Future<JsonNode> result=pool.submit(()->{login(1);try{return get(id);}finally{cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();org.springframework.security.core.context.SecurityContextHolder.clearContext();}});
        try{
            assertTrue(trace.reached.await(10,TimeUnit.SECONDS),"原单真实SELECT后应停住");
            if(priceChange)jdbc.update("UPDATE project_stock_batch SET effective_unit_price=8.76543210,price_version=1 WHERE source_document_id=?",id);else confirmWithBatch(id);
            trace.release();JsonNode first=result.get(15,TimeUnit.SECONDS);
            assertEquals(priceChange?"RECORDED":"NOT_CONFIRMED",first.path("batchStatus").asText());
            if(priceChange)assertDecimal("1.25",new BigDecimal(first.path("items").get(0).path("effectiveUnitPrice").asText()));
            JsonNode next=get(id);assertEquals("RECORDED",next.path("batchStatus").asText());
            if(priceChange)assertEquals("8.76543210",next.path("items").get(0).path("effectiveUnitPrice").asText());
        }finally{trace.release();pool.shutdownNow();}
    }
    @Test void recordedReversedDocumentStillReturnsOriginalFacts()throws Exception{
        long id=create("0");confirmWithBatch(id);inbound.reverseProductInbound(id,30L,"只测原单事实");
        String before=snapshot();trace.sql.clear();assertEquals("RECORDED",get(id).path("batchStatus").asText());assertReadOnly();assertEquals(before,snapshot());
    }
    private void rejectUnchanged(long id)throws Exception{String before=snapshot();trace.sql.clear();ServiceException ex=assertThrows(ServiceException.class,()->controller.getProductInbound(id));assertTrue(ex.getMessage().startsWith("验收入库详情查询失败："),ex.getMessage());assertReadOnly();assertEquals(before,snapshot());}
    private JsonNode get(long id){return json.valueToTree(controller.getProductInbound(id).getCheckedData());}
    private long create(String price){return inbound.createProductInbound(request(price));}
    private void confirmWithBatch(long id){read(()->{inbound.confirmProductInbound(id,30L);service.createForInbound(PRODUCT_INBOUND,id,11L);return null;});}
    private ProjectProductInboundSaveReqVO request(String price){
        ProjectProductInboundSaveReqVO req=new ProjectProductInboundSaveReqVO();req.setInboundNo("YSRK-033");req.setProjectId(101L);req.setInboundDate(LocalDate.of(2026,10,29));req.setWarehouseId("11");
        ProjectProductInboundSaveReqVO.Item item=new ProjectProductInboundSaveReqVO.Item();item.setAcceptanceRecordId(301L);item.setMaterialId(20L);item.setWarehouseId(11L);item.setProductName("验收入库原名称");item.setSpecModel("原入库规格");item.setUnit("件");item.setQty(new BigDecimal("3"));item.setUnitPrice(new BigDecimal(price));req.setItems(Collections.singletonList(item));return req;
    }
}
