package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** 原应用保存/确认与真实批次、领料成本及033查询串联；不代表真实履约引擎或HTTP/UI。 */
class ProjectProductInboundBatchMySqlIT extends ProjectProductInboundBatchMySqlSupport {
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void actualSaveConfirmFifoCostAndDetailPreserveEightDigitPrice(String owner) {
        long id=save("3","1.23456789",1);inbound.confirmProductInbound(id,77L);
        decimal("1.23456789",inbound.getProductInboundItemList(id).get(0).getUnitPrice());
        decimal("3.70370367",inbound.getProductInboundItemList(id).get(0).getAmount());
        assertEquals(1,count("project_stock_batch"));assertEquals(1,count("project_stock_ledger"));
        assertEquals("RECORDED",detail.get(id).getBatchStatus());
        decimal("1.23456789",detail.get(id).getItems().get(0).getOriginalUnitPrice());
        assertEquals("77",jdbc.queryForObject("SELECT creator FROM project_stock_ledger",String.class));
        assertEquals("77",jdbc.queryForObject("SELECT creator FROM project_stock_batch",String.class));
        assertEquals(1,count("project_cost_ledger"));assertEquals(1,count("project_company_cost"));
        long requisition=create(owner,item(11,20,"3"));approve(requisition,88);
        decimal("3.70370367",jdbc.queryForObject("SELECT SUM(amount) FROM project_stock_batch_consumption",BigDecimal.class));
        decimal("3.70",jdbc.queryForObject("SELECT amount FROM "+("PROJECT".equals(owner)?"project_cost_ledger":"project_company_cost")+" WHERE source_id=?",BigDecimal.class,requisition));
        assertEquals("RECORDED",detail.get(id).getBatchStatus());
    }
    @Test void threeSourceLinesRoundOnlyAfterFifoWholeDocumentSum() {
        long id=save("1","1.23456789",3);inbound.confirmProductInbound(id,77L);
        assertEquals(3,count("project_stock_batch"));
        decimal("3.70370367",jdbc.queryForObject("SELECT SUM(amount) FROM project_product_inbound_item",BigDecimal.class));
        long req=create("PROJECT",item(11,20,"1"),item(11,20,"1"),item(11,20,"1"));approve(req,88);
        decimal("3.70",jdbc.queryForObject("SELECT amount FROM project_cost_ledger WHERE source_id=?",BigDecimal.class,req));
    }
    @Test void replayPreservesConsumptionAndRevisedPriceWithoutNewRows() {
        long id=save("3","1.5",1);inbound.confirmProductInbound(id,77L);
        long req=create("PROJECT",item(11,20,"1"));approve(req,88);
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1");
        String before=snapshot();inbound.confirmProductInbound(id,99L);assertEquals(before,snapshot());
        decimal("1.5",detail.get(id).getItems().get(0).getOriginalUnitPrice());decimal("2",detail.get(id).getItems().get(0).getEffectiveUnitPrice());
    }
    @Test void historicalConfirmedWithoutBatchIsRejectedWithoutBackfill() {
        long id=save("3","1.5",1);jdbc.update("UPDATE project_product_inbound SET status='confirmed',confirm_user_id=77,confirm_time=NOW() WHERE id=?",id);
        String before=snapshot();assertThrows(ServiceException.class,()->inbound.confirmProductInbound(id,77L));assertEquals(before,snapshot());
    }
    @ParameterizedTest @ValueSource(strings={"batch","audit"})
    void failureAtEndRollsBackStockStatusAndAllBatches(String node) {
        long id=save("1","1.5",2);String before=snapshot();
        if(node.equals("batch"))jdbc.execute("CREATE TRIGGER ph2036d_fail_batch BEFORE INSERT ON project_stock_batch FOR EACH ROW BEGIN IF (SELECT COUNT(*) FROM project_stock_batch)>0 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='second batch failure'; END IF; END");
        else jdbc.execute("CREATE TRIGGER ph2036d_fail_tail BEFORE INSERT ON project_operation_log FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='audit failure'");
        assertThrows(RuntimeException.class,()->inbound.confirmProductInbound(id,77L));assertEquals(before,snapshot());
    }
    @ParameterizedTest @ValueSource(strings={"-1","0.000000001","10000000000000000"})
    void invalidSourcePriceIsRejectedBeforeDraftPersistence(String price) {
        String before=snapshot();assertThrows(ServiceException.class,()->save("1",price,1));assertEquals(before,snapshot());
    }
    @Test void explicitZeroAndNullDefaultRetainExistingRules() {
        long zero=save("1","0",1);inbound.confirmProductInbound(zero,77L);decimal("0",inbound.getProductInboundItemList(zero).get(0).getUnitPrice());
        long fallback=save("1",null,1);inbound.confirmProductInbound(fallback,77L);decimal("999",inbound.getProductInboundItemList(fallback).get(0).getUnitPrice());
    }
    @Test void beanValidationRejectsExcessAndNegativePriceAndAcceptsNullZero() {
        javax.validation.Validator validator=javax.validation.Validation.buildDefaultValidatorFactory().getValidator();
        for(String invalid:Arrays.asList("-1","1.234567891","10000000000000000"))assertFalse(validator.validate(request("1",invalid,1)).isEmpty(),invalid);
        assertTrue(validator.validate(request("1",null,1)).isEmpty());assertTrue(validator.validate(request("1","0",1)).isEmpty());
    }
    @Test void backdatedDocumentOrderIgnoresActualConfirmationTime() {
        ProjectProductInboundSaveReqVO october=request("30","3",1);october.setInboundDate(LocalDate.of(2026,10,1));long later=inbound.createProductInbound(october);inbound.confirmProductInbound(later,77L);
        long earlier=save("20","1.5",1);inbound.confirmProductInbound(earlier,77L);
        long req=create("PROJECT",item(11,20,"30"));approve(req,88);
        decimal("60",jdbc.queryForObject("SELECT amount FROM project_cost_ledger WHERE source_id=?",BigDecimal.class,req));
        decimal("0",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch WHERE source_document_id=?",BigDecimal.class,earlier));
        decimal("20",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch WHERE source_document_id=?",BigDecimal.class,later));
    }
    @Test void otherTenantAndHiddenProjectCannotConfirm() {
        long id=save("1","1.5",1);String before=snapshot();login(2,7);assertThrows(ServiceException.class,()->inbound.confirmProductInbound(id,77L));assertEquals(before,snapshot());
        login(1,7);jdbc.update("UPDATE project_product_inbound SET project_id=200 WHERE id=?",id);String hidden=snapshot();assertThrows(ServiceException.class,()->inbound.confirmProductInbound(id,77L));assertEquals(hidden,snapshot());
    }
    @Test void allMaterialLocksPrecedeFirstStockWrite() {
        ProjectProductInboundSaveReqVO req=request("1","1.5",2);req.getItems().get(0).setMaterialId(21L);
        long id=inbound.createProductInbound(req);trace.sql.clear();inbound.confirmProductInbound(id,77L);
        int firstLedger=-1,materialLocks=0;
        for(int i=0;i<trace.sql.size();i++){String sql=trace.sql.get(i);if(sql.contains("insert into project_stock_ledger")){firstLedger=i;break;}if(sql.contains("from project_material where")&&sql.contains("for update"))materialLocks++;}
        assertTrue(firstLedger>=0&&materialLocks>=2,trace.sql.toString());
    }
    @Test void concurrentConfirmationPostsOnceAndOldRrSnapshotReplays() throws Exception {
        long id=save("1","1.5",1);ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        try{List<Future<?>> futures=new ArrayList<>();for(int i=0;i<2;i++)futures.add(pool.submit(()->{login(1,7);try{start.await();inbound.confirmProductInbound(id,77L);}catch(InterruptedException ex){throw new AssertionError(ex);}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}}));start.countDown();for(Future<?> f:futures)f.get(15,TimeUnit.SECONDS);}
        finally{pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
        assertEquals(1,count("project_stock_batch"));assertEquals(1,count("project_stock_ledger"));
    }
    @Test void outerRrSnapshotBeforeOtherConfirmationUsesCurrentFacts() throws Exception {
        long id=save("1","1.5",1);ExecutorService pool=Executors.newSingleThreadExecutor();TransactionTemplate rr=new TransactionTemplate(tx);rr.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        try{rr.execute(status->{assertEquals(0,count("project_stock_batch"));try{pool.submit(()->{login(1,7);try{inbound.confirmProductInbound(id,77L);}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}}).get(15,TimeUnit.SECONDS);}catch(Exception ex){throw new AssertionError(ex);}inbound.confirmProductInbound(id,88L);return null;});}
        finally{pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}assertEquals(1,count("project_stock_batch"));
    }
    @Test void migrationFirstRunReplayPreserveEveryOldRowAndAttributes() throws Exception {
        jdbc.execute("ALTER TABLE project_product_inbound_item MODIFY unit_price DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '旧价注释',MODIFY amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '旧额注释'");
        save("1","1.25",1);List<Map<String,Object>> before=oldValues();migrate();assertEquals(before,oldValues());migrate();assertEquals(before,oldValues());
        assertEquals("decimal(24,8)",column("unit_price","COLUMN_TYPE"));assertEquals("decimal(42,12)",column("amount","COLUMN_TYPE"));
        assertEquals("旧价注释",column("unit_price","COLUMN_COMMENT"));assertEquals("旧额注释",column("amount","COLUMN_COMMENT"));assertEquals("NO",column("amount","IS_NULLABLE"));decimal("0",column("unit_price","COLUMN_DEFAULT"));
    }
    @Test void migrationRejectsWrongAttributesBeforeAnyAlter() throws Exception {
        jdbc.execute("ALTER TABLE project_product_inbound_item MODIFY unit_price DECIMAL(18,2) NULL DEFAULT 0,MODIFY amount DECIMAL(18,2) NOT NULL DEFAULT 0");
        try{assertThrows(Exception.class,()->migrate());assertEquals("decimal(18,2)",column("amount","COLUMN_TYPE"));}
        finally{jdbc.execute("ALTER TABLE project_product_inbound_item MODIFY unit_price DECIMAL(24,8) NOT NULL DEFAULT 0,MODIFY amount DECIMAL(42,12) NOT NULL DEFAULT 0");}
    }
    private String column(String name,String field){return jdbc.queryForObject("SELECT "+field+" FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_product_inbound_item' AND COLUMN_NAME=?",String.class,name);}
    private List<Map<String,Object>> oldValues(){List<Map<String,Object>> rows=jdbc.queryForList("SELECT * FROM project_product_inbound_item ORDER BY id");for(Map<String,Object> row:rows)for(Map.Entry<String,Object> entry:row.entrySet())if(entry.getValue() instanceof BigDecimal)entry.setValue(((BigDecimal)entry.getValue()).stripTrailingZeros());return rows;}
    private void migrate() throws Exception {Path path=Paths.get("db/project_phase2_product_inbound_precision_20261029.sql");assertTrue(Files.exists(path),"尚未实现专用精度迁移");String sql=new String(Files.readAllBytes(path),StandardCharsets.UTF_8);String delimiter=";";StringBuilder statement=new StringBuilder();for(String line:sql.split("\\r?\\n")){if(line.startsWith("DELIMITER ")){delimiter=line.substring(10).trim();continue;}if(line.trim().startsWith("--")||line.trim().isEmpty())continue;statement.append(line).append('\n');String current=statement.toString().trim();if(current.endsWith(delimiter)){jdbc.execute(current.substring(0,current.length()-delimiter.length()));statement.setLength(0);}}}
    private long save(String qty,String price,int lines){return inbound.createProductInbound(request(qty,price,lines));}
    private ProjectProductInboundSaveReqVO request(String qty,String price,int lines){ProjectProductInboundSaveReqVO req=new ProjectProductInboundSaveReqVO();req.setInboundNo("RK-"+UUID.randomUUID());req.setProjectId(100L);req.setWarehouseId("11");req.setInboundDate(LocalDate.of(2026,9,30));List<ProjectProductInboundSaveReqVO.Item> items=new ArrayList<>();for(int i=0;i<lines;i++){ProjectProductInboundSaveReqVO.Item item=new ProjectProductInboundSaveReqVO.Item();item.setAcceptanceRecordId(700L+i);item.setMaterialId(20L);item.setWarehouseId(11L);item.setProductName("验收物料");item.setSpecModel("SPEC");item.setUnit("件");item.setQty(new BigDecimal(qty));item.setUnitPrice(price==null?null:new BigDecimal(price));items.add(item);}req.setItems(items);return req;}
}
