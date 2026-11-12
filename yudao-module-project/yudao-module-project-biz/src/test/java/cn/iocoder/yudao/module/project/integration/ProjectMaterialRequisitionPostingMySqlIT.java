package cn.iocoder.yudao.module.project.integration;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectMaterialRequisitionPostingMySqlIT extends ProjectMaterialRequisitionPostingMySqlSupport {
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void actualFifoAndPersistedOutboundDateDetermineSingleOwnerCost(String owner){
        batches();long id=create(owner,item(11,20,"30"));approve(id,77);
        assertEquals("confirmed",jdbc.queryForObject("SELECT approval_status FROM project_material_requisition WHERE id=?",String.class,id));
        assertEquals(2,count("project_stock_batch_consumption"));assertEquals(2,count("project_stock_ledger"));
        decimal("0",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch WHERE id=501",java.math.BigDecimal.class));
        decimal("20",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch WHERE id=502",java.math.BigDecimal.class));
        decimal("60",jdbc.queryForObject("SELECT SUM(amount) FROM project_stock_batch_consumption",java.math.BigDecimal.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE creator='77' AND project_id=?",Integer.class,"PROJECT".equals(owner)?100:0));
        String table="PROJECT".equals(owner)?"project_cost_ledger":"project_company_cost";
        Map<String,Object> cost=jdbc.queryForMap("SELECT * FROM "+table+" WHERE source_id=?",id);
        decimal("60",cost.get("amount"));assertEquals("2026-11-02",cost.get("occur_date").toString());assertEquals("77",cost.get("creator"));
        assertEquals("material",cost.get("cost_type"));assertEquals(id,((Number)cost.get("source_document_id")).longValue());
        if("PROJECT".equals(owner)){assertEquals(100L,((Number)cost.get("project_id")).longValue());assertEquals(1,count("project_company_cost"));decimal("72.34",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=100",java.math.BigDecimal.class));decimal("27.66",jdbc.queryForObject("SELECT profit_amount FROM project_base WHERE id=100",java.math.BigDecimal.class));}
        else{assertNull(jdbc.queryForObject("SELECT project_id FROM project_material_requisition WHERE id=?",Long.class,id));assertEquals(77L,((Number)cost.get("operator_user_id")).longValue());assertEquals(1,count("project_cost_ledger"));decimal("12.34",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=100",java.math.BigDecimal.class));}
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE biz_id=? AND action_type='material_requisition_approve'",Integer.class,id));
        String before=snapshot();approve(id,88);service.approveMaterialRequisition(id,99L);assertEquals(before,snapshot());
    }
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void threeLinesAcrossWarehousesRoundOnlyWholeDocument(String owner){
        batch(501,11,20,"2","1.23456789","2026-09-01");batch(502,12,20,"1","1.23456789","2026-09-02");
        long id=create(owner,item(11,20,"1"),item(11,20,"1"),item(12,20,"1"));approve(id,77);
        decimal("3.70370367",jdbc.queryForObject("SELECT SUM(amount) FROM project_stock_batch_consumption",java.math.BigDecimal.class));
        String table="PROJECT".equals(owner)?"project_cost_ledger":"project_company_cost";
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE source_id=?",Integer.class,id));decimal("3.70",jdbc.queryForObject("SELECT amount FROM "+table+" WHERE source_id=?",java.math.BigDecimal.class,id));
    }
    @Test void lastPersistedLedgerDateWinsAndReplayIgnoresNewDayAndChangedPrices(){
        batches();long id=create("PROJECT",item(11,20,"30"));jdbc.execute("DROP TRIGGER ph2032_outbound_date");
        jdbc.execute("CREATE TRIGGER ph2032_outbound_date BEFORE INSERT ON project_stock_ledger FOR EACH ROW SET NEW.create_time=IF(NEW.unit_price=1.5,'2026-11-01 23:59:59','2026-11-02 00:00:01')");approve(id,77);
        assertEquals("2026-11-02",jdbc.queryForObject("SELECT occur_date FROM project_cost_ledger WHERE source_id=?",String.class,id));
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=9.87654321,price_version=1 WHERE id=501");
        jdbc.update("UPDATE project_cost_ledger SET amount=70 WHERE source_id=?",id); // 后续调价持久化事实夹具；不声称调价入口已接通。
        jdbc.update("UPDATE project_material SET status=1 WHERE id=20");jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=11");
        jdbc.execute("DROP TRIGGER ph2032_outbound_date");jdbc.execute("CREATE TRIGGER ph2032_outbound_date BEFORE INSERT ON project_stock_ledger FOR EACH ROW SET NEW.create_time='2026-11-03 12:00:00'");
        String before=snapshot();approve(id,88);service.approveMaterialRequisition(id,99L);assertEquals(before,snapshot());
    }
    @Test void laterLineShortageNeverBorrowsOtherWarehouseOrPartiallyPosts(){
        batches();batch(503,12,20,"2","3","2026-09-03");long id=create("PROJECT",item(11,20,"3"),item(12,20,"3"));failsUnchanged(()->approve(id,77));
    }
    @Test void oldConfirmedWithoutFifoFactsRemainsHistoricalWithoutBackfill(){
        long id=create("PROJECT",item(11,20,"3"));jdbc.update("UPDATE project_material_requisition SET approval_status='confirmed' WHERE id=?",id);jdbc.update("UPDATE ph2032_bpm_fixture SET status='approved' WHERE id=?",id);
        String before=snapshot();approve(id,77);service.approveMaterialRequisition(id,88L);assertEquals(before,snapshot());assertEquals(0,count("project_stock_ledger"));assertEquals(1,count("project_cost_ledger"));
    }
    @ParameterizedTest @ValueSource(strings={"consumption","ledger","item","project_cost","company_cost","date","owner","extra_company_cost"})
    void confirmedReplayRejectsIncompleteOrConflictingFactsWithoutRepair(String damage){
        batches();boolean company=damage.contains("company");long id=create(company?"COMPANY":"PROJECT",item(11,20,"30"));approve(id,77);
        switch(damage){
            case "consumption":jdbc.update("DELETE FROM project_stock_batch_consumption ORDER BY id DESC LIMIT 1");break;
            case "ledger":jdbc.update("DELETE FROM project_stock_ledger ORDER BY id DESC LIMIT 1");break;
            case "item":jdbc.update("UPDATE project_stock_ledger SET biz_item_id=NULL ORDER BY id DESC LIMIT 1");break;
            case "project_cost":jdbc.update("DELETE FROM project_cost_ledger WHERE source_id=?",id);break;
            case "company_cost":jdbc.update("DELETE FROM project_company_cost WHERE source_id=?",id);break;
            case "date":jdbc.update("UPDATE project_cost_ledger SET occur_date='2026-10-31' WHERE source_id=?",id);break;
            case "owner":jdbc.update("UPDATE project_cost_ledger SET project_id=200 WHERE source_id=?",id);break;
            default:jdbc.update("INSERT INTO project_company_cost(occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,tenant_id) SELECT occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,tenant_id FROM project_company_cost WHERE source_id=?",id);
        }
        failsUnchanged(()->approve(id,88));failsUnchanged(()->service.approveMaterialRequisition(id,99L));
    }
    @ParameterizedTest @ValueSource(strings={"consumption","ledger","project_cost","company_cost","status","stats","approval_log"})
    void realTailSqlFailureRollsBackStockCostsStatsStatusAndApprovalLog(String node){
        batches();long id=create("company_cost".equals(node)?"COMPANY":"PROJECT",item(11,20,"30"));
        String table,operation="INSERT",condition="TRUE";
        switch(node){
            case "consumption":table="project_stock_batch_consumption";condition="NEW.batch_id=502";break;
            case "ledger":table="project_stock_ledger";condition="NEW.unit_price=3";break;
            case "project_cost":table="project_cost_ledger";break;
            case "company_cost":table="project_company_cost";break;
            case "status":table="project_material_requisition";operation="UPDATE";condition="NEW.approval_status='confirmed'";break;
            case "stats":table="project_base";operation="UPDATE";condition="NEW.total_cost_amount<>OLD.total_cost_amount";break;
            default:table="project_operation_log";condition="NEW.action_type='material_requisition_approve'";
        }
        jdbc.execute("CREATE TRIGGER ph2032_fail_tail BEFORE "+operation+" ON "+table+" FOR EACH ROW BEGIN IF "+condition+" THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-032真实尾部写失败'; END IF; END");
        failsUnchanged(()->approve(id,77));assertTrue(trace.errors.stream().anyMatch(s->s.contains("SQLState=45000")&&s.contains(table)),trace.errors.toString());
    }
    @Test void companyApplicantDepartmentAndTenantScopeRemainEffective(){
        batches();long id=create("COMPANY",item(11,20,"3"));restrictDepartments(99L);failsUnchanged(()->approve(id,77));login(2L,7L);failsUnchanged(()->approve(id,77));
    }
    @ParameterizedTest @ValueSource(longs={0,-1})
    void invalidActualOperatorNeverPosts(long operator){batches();long id=create("PROJECT",item(11,20,"3"));failsUnchanged(()->approve(id,operator));}
    @Tag("repair") @ParameterizedTest @ValueSource(strings={"legacy_ledger","existing_fifo","project_cost","company_cost"})
    void firstApprovalRejectsVisiblePriorFactsWithoutRepairOrAdditionalPosting(String fact) {
        batches();long id=create("company_cost".equals(fact)?"COMPANY":"PROJECT",item(11,20,"3"));
        if("existing_fifo".equals(fact)) {
            approve(id,77);jdbc.update("UPDATE project_material_requisition SET approval_status='processing' WHERE id=?",id);
            jdbc.update("UPDATE ph2032_bpm_fixture SET status='processing' WHERE id=?",id);
        } else if("legacy_ledger".equals(fact)) {
            long line=jdbc.queryForObject("SELECT id FROM project_material_requisition_item WHERE requisition_id=?",Long.class,id);
            jdbc.update("INSERT INTO project_stock_ledger(material_id,project_id,biz_type,biz_id,biz_item_id,direction,warehouse_code,change_qty,before_qty,after_qty,unit_price,amount,tenant_id) VALUES(20,100,'material_requisition',?,?,'out','A',-3,50,47,2,6,1)",id,line);
        } else if("project_cost".equals(fact)) {
            jdbc.update("INSERT INTO project_cost_ledger(project_id,source_type,source_id,source_document_id,cost_type,amount,occur_date,tenant_id) VALUES(100,'material_requisition',?,?,'material',4.5,'2026-11-02',1)",id,id);
        } else {
            jdbc.update("INSERT INTO project_company_cost(occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,tenant_id) VALUES('2026-11-02','material',4.5,'MATERIAL_REQUISITION',?,?,77,1)",id,id);
        }
        failsUnchanged(()->approve(id,77));failsUnchanged(()->service.approveMaterialRequisition(id,77L));
    }
    @Tag("repair") @Test void firstApprovalUsesWrittenIdsWithoutLockingMissingSourceRanges() {
        batches();long id=create("COMPANY",item(11,20,"30"));trace.sql.clear();approve(id,77);
        List<String> factLocks=new ArrayList<>();
        for(String sql:trace.sql) if(sql.contains("|select") && sql.contains("for update")
                && (sql.contains("from project_stock_ledger ") || sql.contains("from project_stock_batch_consumption ") || sql.contains("from project_company_cost "))) factLocks.add(sql);
        assertFalse(factLocks.isEmpty(),"首建应按实际生成ID当前读核验");
        assertTrue(factLocks.stream().allMatch(sql->sql.matches(".*\\bid\\s*=\\s*\\?.*")),factLocks.toString());
        assertTrue(factLocks.stream().anyMatch(sql->sql.contains("from project_stock_batch_consumption ")),factLocks.toString());
        assertTrue(factLocks.stream().anyMatch(sql->sql.contains("from project_company_cost ")),factLocks.toString());
    }

    @Tag("repair") @ParameterizedTest @ValueSource(strings={"project_stock_batch_consumption","project_stock_ledger"})
    void confirmedReplayRejectsLogicallyDeletedNewFactsWithoutRepair(String table) {
        batches();long id=create("PROJECT",item(11,20,"30"));approve(id,77);
        jdbc.update("UPDATE "+table+" SET deleted=1 ORDER BY id DESC LIMIT 1");
        for(Runnable replay:Arrays.<Runnable>asList(()->approve(id,88),()->service.approveMaterialRequisition(id,99L))) {
            String before=snapshot();
            cn.iocoder.yudao.framework.common.exception.ServiceException failure=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,replay::run);
            assertEquals("批次FIFO出库失败：原FIFO耗用或库存流水已删除，禁止重放或补录",failure.getMessage());
            assertEquals(before,snapshot());
        }
    }

}
