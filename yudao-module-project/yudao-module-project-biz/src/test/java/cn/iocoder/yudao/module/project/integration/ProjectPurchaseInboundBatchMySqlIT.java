package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundSaveReqVO;
import cn.iocoder.yudao.module.project.service.material.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;

/** 真实采购应用确认→原流水→批次→独立FIFO/追溯；调价只用明确SQL事实，不代表调价入口已实现。 */
class ProjectPurchaseInboundBatchMySqlIT extends ProjectPurchaseInboundCompanyMySqlSupport {
    @ParameterizedTest @ValueSource(strings = {"PROJECT", "COMPANY"})
    void confirmationCreatesExactSourceBatchesAndNeverBooksCosts(String owner) {
        boolean company = "COMPANY".equals(owner);
        Map<String, List<Map<String, Object>>> original = snapshot("project_plan_purchase_item", "project_cost_ledger", "project_company_cost");
        assertEquals(1, count("project_cost_ledger")); assertEquals(1, count("project_company_cost"));
        assertDecimal("12.34", jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger", BigDecimal.class));
        assertDecimal("56.78", jdbc.queryForObject("SELECT SUM(amount) FROM project_company_cost", BigDecimal.class));
        ProjectPurchaseInboundSaveReqVO req = company ? request(owner, null, 11, 102, 103) : request(owner, 200L, 11, 101);
        req.setInboundDate(LocalDate.of(2026, 9, 30));
        long id = service.create(req, 77L); service.confirm(id, 77L);
        assertExactBatches(id, company ? 2 : 1, company ? null : 200L, 77L, "2026-09-30");
        Map<String, List<Map<String, Object>>> facts = allFacts();
        service.confirm(id, 88L);
        assertEquals(facts, allFacts(), "确认重放不能更新确认人、时间、原流水或批次");
        assertEquals(original, snapshot("project_plan_purchase_item", "project_cost_ledger", "project_company_cost"));
    }

    @Test void differentCompleteSourceLinesCanEnterDifferentWarehouses() {
        long first = service.create(request("COMPANY", null, 11, 102), 77L); service.confirm(first, 77L);
        long second = service.create(request("COMPANY", null, 12, 103), 88L); service.confirm(second, 88L);
        assertExactBatches(first, 1, null, 77L, "2026-10-27"); assertExactBatches(second, 1, null, 88L, "2026-10-27");
        assertEquals(Arrays.asList(11L, 12L), jdbc.queryForList("SELECT warehouse_id FROM project_stock_batch ORDER BY id", Long.class));
    }

    @Test void actualFifoConsumptionAndPriceRevisionFactsSurviveConfirmationReplay() {
        long id = service.create(request("COMPANY", null, 11, 102), 77L); service.confirm(id, 77L);
        assertExactBatches(id, 1, null, 77L, "2026-10-27");
        ProjectStockFifoReqDTO consume = ProjectStockFifoReqDTO.builder().bizType(MATERIAL_REQUISITION).bizId(701L)
                .bizNo("LL-701").projectId(200L).operatorUserId(88L).lines(Collections.singletonList(
                        ProjectStockFifoReqDTO.Line.builder().bizItemId(702L).warehouseId(11L).materialId(20L).qty(BigDecimal.ONE).build())).build();
        assertDecimal("2.35", fifo.consume(consume).getTotalAmount());
        long batch = jdbc.queryForObject("SELECT id FROM project_stock_batch", Long.class);
        assertDecimal("2", jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch", BigDecimal.class));
        assertEquals(1, batchTrace.traceBusinessLine(11L, MATERIAL_REQUISITION, 701L, 702L).size());
        assertEquals(batch, batchTrace.tracePurchasePlanItem(11L, 102L).get(0).getBatch().getId());
        // 后续调价领域未接线：只建立版本事实，用于验证确认重放不覆盖已存在的变化。
        jdbc.update("INSERT INTO project_stock_batch_price_revision(batch_id,version,cost_adjustment_id,before_unit_price,after_unit_price,reason,creator,tenant_id) VALUES(?,1,801,2.35,3.45678901,'重放测试既有调价事实','88',1)", batch);
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=3.45678901,price_version=1 WHERE id=?", batch);
        Map<String, List<Map<String, Object>>> before = allFacts();
        service.confirm(id, 99L); assertEquals(before, allFacts());
        ProjectStockBatchTraceDTO traced = batchTrace.traceBatch(11L, batch);
        assertDecimal("2.35", traced.getBatch().getOriginalUnitPrice()); assertDecimal("3.45678901", traced.getBatch().getEffectiveUnitPrice());
        assertEquals(1, traced.getBatch().getPriceVersion()); assertEquals(1, traced.getPriceRevisions().size());
        assertEquals(1, traced.getConsumptions().size()); assertDecimal("2.35", traced.getConsumptions().get(0).getAmount());
    }

    @ParameterizedTest @ValueSource(strings = {"PROJECT", "COMPANY"})
    void confirmedHistoricalDocumentWithoutBatchIsRejectedWithoutAnyWrite(String owner) {
        long id = service.create("COMPANY".equals(owner) ? request(owner, null, 11, 102) : request(owner, 200L, 11, 101), 77L);
        service.confirm(id, 77L);
        // 仅专库模拟旧confirmed无批次事实；禁止在生产路径补造历史。
        jdbc.update("DELETE FROM project_stock_batch WHERE source_document_id=?", id);
        Map<String, List<Map<String, Object>>> before = allFacts();
        ServiceException failure = assertThrows(ServiceException.class, () -> service.confirm(id, 99L));
        assertTrue(failure.getMessage().contains("原单缺少已建立批次"), failure.getMessage());
        assertEquals(before, allFacts()); assertEquals(0, count("project_stock_batch"));
    }

    @Test void secondBatchSqlFailureRollsBackConfirmationAuditAllPostingAndNonzeroCosts() {
        long id = service.create(request("COMPANY", null, 11, 102, 103), 77L);
        Map<String, List<Map<String, Object>>> before = allFacts();
        jdbc.execute("CREATE TRIGGER ph2029_fail_second_batch BEFORE INSERT ON project_stock_batch FOR EACH ROW BEGIN IF NEW.material_id=21 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-029 second batch failure'; END IF; END");
        ServiceException failure = assertThrows(ServiceException.class, () -> service.confirm(id, 77L));
        assertTrue(failure.getMessage().startsWith("入库来源批次生成失败："), failure.getMessage());
        assertTrue(trace.sqlFailures.stream().anyMatch(value -> value.contains("SQLSTATE=45000 code=1644")), trace.sqlFailures.toString());
        assertEquals(before, allFacts()); assertEquals("draft", service.get(id).getStatus());
        assertNull(service.get(id).getConfirmUserId()); assertNull(service.get(id).getConfirmTime());
        assertEquals(0, count("project_stock_batch")); assertEquals(0, count("project_stock_ledger")); assertEquals(0, count("project_stock_balance"));
    }

    @ParameterizedTest @ValueSource(ints = {1, 2})
    void firstConfirmationRejectsPartialOrCompleteExistingBatchesByUniqueConstraint(int existingCount) {
        long id = service.create(request("COMPANY", null, 11, 102, 103), 77L);
        // 专库异常事实：草稿已有部分/全部来源批次；不得接纳为正常重放或补齐后提交。
        List<Long> lines = jdbc.queryForList("SELECT id FROM project_purchase_inbound_item WHERE inbound_id=? ORDER BY id", Long.class, id);
        for (int index = 0; index < existingCount; index++) insertDraftBatchFact(id, lines.get(index), 900L + index);
        Map<String, List<Map<String, Object>>> before = allFacts();
        ServiceException failure = assertThrows(ServiceException.class, () -> service.confirm(id, 77L));
        assertTrue(failure.getMessage().startsWith("入库来源批次生成失败："), failure.getMessage());
        assertEquals(before, allFacts(), "原草稿和既有批次必须原样保留，确认审计/库存/成本全部回滚");
        assertTrue(trace.sqlFailures.stream().anyMatch(value -> value.contains("SQLSTATE=23000 code=1062")), trace.sqlFailures.toString());
    }

    @Test void firstConfirmationRejectsExtraBatchFactAndRollsBackAllNewFacts() {
        long id = service.create(request("COMPANY", null, 11, 102, 103), 77L);
        insertDraftBatchFact(id, 9999L, 9999L);
        // 已删除的额外事实也不能被首建全量核对遗漏。
        jdbc.update("UPDATE project_stock_batch SET deleted=1 WHERE source_document_id=?", id);
        Map<String, List<Map<String, Object>>> before = allFacts(); trace.sql.clear();
        ServiceException failure = assertThrows(ServiceException.class, () -> service.confirm(id, 77L));
        assertTrue(failure.getMessage().contains("首建批次与原单实际批次集合不一致"), failure.getMessage());
        assertEquals(before, allFacts());
        assertTrue(trace.sql.stream().anyMatch(sql -> sql.startsWith("insert into project_stock_batch ")), trace.sql.toString());
    }

    @Test void firstConfirmationReadsInsertedBatchesByIdWithoutLockingSourceRange() {
        long id = service.create(request("COMPANY", null, 11, 102, 103), 77L); trace.sql.clear();
        service.confirm(id, 77L);
        assertExactBatches(id, 2, null, 77L, "2026-10-27");
        assertFalse(trace.sql.stream().anyMatch(sql -> sql.contains("from project_stock_batch ")
                && sql.contains("source_document_id") && sql.contains("for update")), trace.sql.toString());
        assertTrue(trace.sql.stream().anyMatch(sql -> sql.contains("from project_stock_batch where tenant_id = ? and id = ?")
                && sql.contains("for update")), trace.sql.toString());
        assertTrue(trace.sql.stream().anyMatch(sql -> sql.contains("from project_stock_batch ")
                && sql.contains("source_document_id") && !sql.contains("for update") && !sql.contains("deleted")), trace.sql.toString());
    }

    private void insertDraftBatchFact(long document, long source, long ledger) {
        jdbc.update("INSERT INTO project_stock_batch(source_type,source_id,source_document_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,tenant_id) VALUES(?,?,?, ?,11,'A','甲仓',20,'既有异常批次','2026-10-27',3,3,2.35,2.35,1)", PURCHASE_INBOUND, source, document, ledger);
    }

    @Test void concurrentDifferentDocumentsForSameSourceCreateOnlyOneBatch() throws Exception {
        long first = service.create(request("COMPANY", null, 11, 102), 77L);
        long second = service.create(request("COMPANY", null, 12, 102), 77L);
        trace.pauseFirstPosting(); ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Throwable> winner = pool.submit(() -> confirmInThread(first, "ph2-029-winner"));
            assertTrue(trace.firstPosting.await(15, TimeUnit.SECONDS), "首事务未进入真实流水写入");
            Future<Throwable> contender = pool.submit(() -> confirmInThread(second, "ph2-029-contender"));
            assertTrue(trace.secondPlanLock.await(15, TimeUnit.SECONDS), "第二事务未进入计划锁");
            trace.release(); assertNull(winner.get(20, TimeUnit.SECONDS));
            Throwable rejected = contender.get(20, TimeUnit.SECONDS);
            assertTrue(rejected instanceof ServiceException, String.valueOf(rejected)); assertTrue(rejected.getMessage().contains("重复入库"));
            assertExactBatches(first, 1, null, 77L, "2026-10-27");
            assertEquals("draft", service.get(second).getStatus()); assertEquals(1, count("project_stock_ledger")); assertEquals(1, count("project_stock_batch"));
        } finally { trace.release(); pool.shutdownNow(); assertTrue(pool.awaitTermination(20, TimeUnit.SECONDS)); }
    }

    @Test void repeatableReadOldSnapshotReplaySeesCommittedBatchAndDoesNotWrite() throws Exception {
        long id = service.create(request("COMPANY", null, 11, 102), 77L);
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            repeatableRead().execute(status -> {
                assertEquals(0, count("project_stock_batch"));
                try { assertNull(worker.submit(() -> confirmInThread(id, "ph2-029-snapshot-writer")).get(20, TimeUnit.SECONDS)); }
                catch (Exception failure) { throw new AssertionError("独立确认事务未成功", failure); }
                service.confirm(id, 88L); return null;
            });
            assertExactBatches(id, 1, null, 77L, "2026-10-27"); assertEquals(1, count("project_stock_ledger"));
        } finally { worker.shutdownNow(); assertTrue(worker.awaitTermination(20, TimeUnit.SECONDS)); }
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void differentPlansAndMaterialsConfirmUnderRepeatableReadWithoutRangeLockDeadlock(boolean neighbor) throws Exception {
        if (neighbor) {
            jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,tenant_id) VALUES(22,'M22','相邻物料','件',0,0,1)");
            jdbc.update("INSERT INTO project_plan_purchase_item(id,plan_approval_id,material_id,owner_type,project_id,material_name,unit,qty,unit_price,tenant_id) VALUES(105,100,22,'COMPANY',NULL,'相邻物料','件',1,1.11,1)");
            long old = service.create(request("COMPANY", null, 11, 105), 77L); service.confirm(old, 77L);
            assertExactBatches(old, 1, null, 77L, "2026-10-27");
        }
        jdbc.update("INSERT INTO project_plan_approval(id,plan_no,plan_type,status,applicant_user_id,tenant_id) VALUES(110,'CG-110','purchase','approved',7,1)");
        jdbc.update("INSERT INTO project_plan_purchase_item(id,plan_approval_id,material_id,owner_type,project_id,material_name,unit,qty,unit_price,tenant_id) VALUES(112,110,21,'COMPANY',NULL,'物料乙','件',4,3.45,1)");
        long first = service.create(request("COMPANY", null, 11, 102), 77L);
        ProjectPurchaseInboundSaveReqVO req = request("COMPANY", null, 11, 112); req.setPlanApprovalId(110L);
        long second = service.create(req, 77L);
        // 两条既存零余额隔离首次余额插入锁；两个计划、物料、余额行均不同。
        jdbc.update("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,locked_qty,unit,version,tenant_id) VALUES(20,0,'A','甲仓',0,0,0,'件',0,1),(21,0,'A','甲仓',0,0,0,'件',0,1)");
        Map<String, List<Map<String, Object>>> costs = snapshot("project_cost_ledger", "project_company_cost");
        trace.pauseConfirmUpdates(); trace.sqlFailures.clear(); ExecutorService workers = Executors.newFixedThreadPool(2);
        List<Throwable> failures = new ArrayList<>(); int success = 0;
        try {
            Future<Throwable> one = workers.submit(() -> confirmInThread(first, "ph2-029-batch-first"));
            Future<Throwable> two = workers.submit(() -> confirmInThread(second, "ph2-029-batch-second"));
            assertTrue(trace.confirmUpdates.await(15, TimeUnit.SECONDS), "两事务未完成真实流水并进入主单UPDATE，不将栅栏超时当死锁");
            trace.release();
            for (Future<Throwable> result : Arrays.asList(one, two)) {
                Throwable failure = result.get(60, TimeUnit.SECONDS);
                if (failure == null) success++; else failures.add(failure);
            }
        } finally { trace.release(); workers.shutdownNow(); assertTrue(workers.awaitTermination(20, TimeUnit.SECONDS), "并发事务未清理完成"); }
        System.out.println("PH2-029批次Service并发：RR，已有相邻批次=" + neighbor + "，成功=" + success + "，SQL=" + trace.sqlFailures + "，业务异常=" + failures);
        assertEquals(2, success, "不同来源均应成功；真实SQL=" + trace.sqlFailures + "，其他失败=" + failures);
        assertTrue(trace.sqlFailures.isEmpty()); assertTrue(failures.isEmpty());
        assertExactBatches(first, 1, null, 77L, "2026-10-27"); assertExactBatches(second, 1, null, 77L, "2026-10-27");
        assertEquals(neighbor ? 3 : 2, count("project_stock_batch")); assertEquals(neighbor ? 3 : 2, count("project_stock_ledger"));
        assertDecimal("3", jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE material_id=20", BigDecimal.class));
        assertDecimal("4", jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE material_id=21", BigDecimal.class));
        assertEquals(costs, snapshot("project_cost_ledger", "project_company_cost"));
    }

    private Throwable confirmInThread(long id, String name) {
        Thread.currentThread().setName(name); DataPermissionContextHolder.clear(); login(1L);
        try {
            repeatableRead().execute(status -> {
                Connection connection = DataSourceUtils.getConnection(jdbc.getDataSource());
                try { assertEquals(Connection.TRANSACTION_REPEATABLE_READ, connection.getTransactionIsolation()); }
                catch (java.sql.SQLException failure) { throw new AssertionError("无法核验真实连接隔离", failure); }
                finally { DataSourceUtils.releaseConnection(connection, jdbc.getDataSource()); }
                assertEquals("REPEATABLE-READ", jdbc.queryForObject("SELECT @@transaction_isolation", String.class));
                service.confirm(id, 77L); return null;
            }); return null;
        } catch (Throwable failure) { return failure; }
        finally { DataPermissionContextHolder.clear(); TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }
    }
    private TransactionTemplate repeatableRead() {
        TransactionTemplate template = new TransactionTemplate(tx); template.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ); return template;
    }
    private Map<String, List<Map<String, Object>>> allFacts() { return snapshot(TABLES.toArray(new String[0])); }
    private void assertExactBatches(long document, int expected, Long project, long operator, String date) {
        assertEquals(expected, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_batch WHERE source_type=? AND source_document_id=?", Integer.class, PURCHASE_INBOUND, document), "真实采购确认必须创建完整来源批次");
        // 原表与批次表排序规则不同；关联字符串按原字节精确比较，不修改数据库排序规则。
        assertEquals(expected, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_batch b JOIN project_purchase_inbound_item i ON i.id=b.source_id JOIN project_purchase_inbound d ON d.id=i.inbound_id JOIN project_plan_purchase_item p ON p.id=i.plan_item_id JOIN project_stock_ledger l ON l.id=b.stock_ledger_id WHERE d.id=? AND b.tenant_id=d.tenant_id AND i.tenant_id=d.tenant_id AND l.tenant_id=d.tenant_id AND b.source_type=? AND b.source_document_id=d.id AND b.purchase_plan_item_id=p.id AND HEX(l.biz_type)=HEX(b.source_type) AND l.biz_id=d.id AND l.biz_item_id=i.id AND l.project_id <=> d.project_id AND b.warehouse_id=i.warehouse_id AND HEX(b.warehouse_code)=HEX(i.warehouse_code) AND HEX(l.warehouse_code)=HEX(i.warehouse_code) AND b.material_id=i.material_id AND l.material_id=i.material_id AND b.inbound_qty=i.qty AND b.remaining_qty=i.qty AND b.original_unit_price=p.unit_price AND b.effective_unit_price=p.unit_price AND b.price_version=0 AND i.unit_price=p.unit_price AND l.unit_price=p.unit_price AND i.amount=p.qty*p.unit_price AND l.amount=i.amount AND l.change_qty=i.qty AND b.inbound_time=d.inbound_date AND b.creator=? AND l.creator=? AND d.confirm_user_id=? AND d.confirm_time IS NOT NULL AND d.status='confirmed'", Integer.class, document, PURCHASE_INBOUND, String.valueOf(operator), String.valueOf(operator), operator));
        assertEquals(project, jdbc.queryForObject("SELECT project_id FROM project_purchase_inbound WHERE id=?", Long.class, document));
        assertEquals(date, jdbc.queryForObject("SELECT DATE_FORMAT(MIN(inbound_time),'%Y-%m-%d') FROM project_stock_batch WHERE source_document_id=?", String.class, document));
    }
}
