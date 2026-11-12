package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.dao.DataAccessException;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectPurchaseInboundCompanyMySqlIT extends ProjectPurchaseInboundCompanyMySqlSupport {
    @Test void sameApprovedPlanExposesProjectAndCompanyWithRealCapacity() {
        assertEquals(2, service.planProjects(100L).size());
        assertEquals("PROJECT", service.planItems(100L, 200L, "PROJECT").get(0).getOwnerType());
        List<ProjectPurchasePlanItemRespVO> company = service.planItems(100L, null, "COMPANY");
        assertEquals(2, company.size()); assertEquals("COMPANY", company.get(0).getOwnerType());
        assertDecimal("0", company.get(0).getReceivedQty()); assertDecimal("3", company.get(0).getRemainingQty());
    }

    @Test void companyCreateConfirmGetPageKeepsPriceSourceOperatorAndBothCosts() {
        Map<String, List<Map<String, Object>>> before = snapshot("project_plan_purchase_item", "project_cost_ledger", "project_company_cost");
        Long company = service.create(request("COMPANY", null, 11L, 102L), 77L);
        Long project = service.create(request("PROJECT", 200L, 12L, 101L), 77L);
        assertNull(jdbc.queryForObject("SELECT project_id FROM project_purchase_inbound WHERE id=?", Long.class, company));
        assertEquals("COMPANY", owner(service.get(company))); assertEquals("PROJECT", owner(service.get(project)));
        assertEquals("draft", service.get(company).getStatus()); assertEquals(0, count("project_stock_ledger"));
        service.confirm(company, 77L); service.confirm(project, 77L); service.confirm(company, 77L);
        assertEquals("confirmed", service.get(company).getStatus()); assertEquals(77L, service.get(company).getConfirmUserId());
        assertDecimal("2.35", service.get(company).getItems().get(0).getUnitPrice());
        assertDecimal("7.05", service.get(company).getItems().get(0).getAmount());
        assertEquals(2, count("project_stock_ledger"));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE creator='77'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE project_id IS NULL", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger l JOIN project_purchase_inbound_item i ON l.biz_item_id=i.id JOIN project_plan_purchase_item s ON s.id=i.plan_item_id WHERE s.unit_price=i.unit_price AND i.unit_price=l.unit_price AND i.amount=i.qty*s.unit_price AND i.amount=l.amount", Integer.class));
        assertDecimal("3", service.planItems(100L, null, "COMPANY").get(0).getReceivedQty());
        assertDecimal("0", service.planItems(100L, null, "COMPANY").get(0).getRemainingQty());
        ProjectPurchaseInboundPageReqVO page = new ProjectPurchaseInboundPageReqVO(); page.setPageNo(1); page.setPageSize(10);
        assertEquals(2L, service.page(page).getTotal());
        assertTrue(service.page(page).getList().stream().anyMatch(row -> "COMPANY".equals(owner(row)) && row.getProjectId() == null));
        assertEquals(before, snapshot("project_plan_purchase_item", "project_cost_ledger", "project_company_cost"));
        assertEquals(1, count("project_cost_ledger")); assertEquals(1, count("project_company_cost"));
        assertDecimal("12.34", jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger", BigDecimal.class));
        assertDecimal("56.78", jdbc.queryForObject("SELECT SUM(amount) FROM project_company_cost", BigDecimal.class));
    }

    @Test void projectConfirmUsesExplicitOperatorRatherThanThreadLogin() {
        Long id = service.create(request("PROJECT", 200L, 11L, 101L), 77L); service.confirm(id, 77L);
        assertEquals("77", jdbc.queryForObject("SELECT creator FROM project_stock_ledger", String.class));
        assertEquals("PROJECT", owner(service.get(id)));
    }

    @Test void updateFromProjectToCompanyReallyClearsProjectAndKeepsOtherEdits() {
        Long id = service.create(request("PROJECT", 200L, 11L, 101L), 77L);
        ProjectPurchaseInboundSaveReqVO changed = request("COMPANY", null, 11L, 102L);
        changed.setId(id); changed.setRemark("切换为公司采购"); changed.setInboundDate(java.time.LocalDate.of(2026, 10, 26));
        service.update(changed, 77L);
        assertNull(jdbc.queryForObject("SELECT project_id FROM project_purchase_inbound WHERE id=?", Long.class, id));
        ProjectPurchaseInboundRespVO read = service.get(id);
        assertEquals("COMPANY", owner(read)); assertEquals(changed.getInboundNo(), read.getInboundNo());
        assertEquals(changed.getInboundDate(), read.getInboundDate()); assertEquals(changed.getRemark(), read.getRemark());
        assertDecimal("3", read.getTotalQty()); assertEquals(102L, read.getItems().get(0).getPlanItemId());
        service.confirm(id, 77L); assertEquals(1, count("project_stock_ledger"));
    }

    @ParameterizedTest @NullSource @ValueSource(strings = {"", "company", "OTHER"})
    void rejectsMissingOrUnknownExplicitOwner(String owner) {
        ProjectPurchaseInboundSaveReqVO req = request(owner, 200L, 11L, 101L);
        assertTrue(assertThrows(ServiceException.class, () -> service.create(req, 77L)).getMessage().contains("归属"));
        assertEquals(0, count("project_purchase_inbound"));
    }

    @ParameterizedTest @ValueSource(strings = {"project-null", "company-project", "project-invalid", "company-project-source", "project-company-source", "other-source"})
    void rejectsIllegalOwnershipOrSource(String scenario) {
        ProjectPurchaseInboundSaveReqVO req;
        switch (scenario) {
            case "project-null": req = request("PROJECT", null, 11L, 101L); break;
            case "company-project": req = request("COMPANY", 200L, 11L, 102L); break;
            case "project-invalid": req = request("PROJECT", 999L, 11L, 101L); break;
            case "company-project-source": req = request("COMPANY", null, 11L, 101L); break;
            case "project-company-source": req = request("PROJECT", 200L, 11L, 102L); break;
            default: req = request("COMPANY", null, 11L, 901L);
        }
        assertThrows(ServiceException.class, () -> service.create(req, 77L));
        assertEquals(0, count("project_purchase_inbound")); assertEquals(0, count("project_stock_ledger"));
    }

    @ParameterizedTest @NullSource @ValueSource(strings = {"0", "-1"})
    void companyRejectsMissingOrNonPositiveApprovedPrice(String price) {
        jdbc.update("UPDATE project_plan_purchase_item SET unit_price=? WHERE id=102", price);
        ServiceException error = assertThrows(ServiceException.class, () -> service.planItems(100L, null, "COMPANY"));
        assertTrue(error.getMessage().contains("定价"));
        assertThrows(ServiceException.class, () -> service.create(request("COMPANY", null, 11L, 102L), 77L));
        assertEquals(0, count("project_purchase_inbound"));
    }

    @ParameterizedTest @ValueSource(strings = {"1", "1.5", "0"})
    void companyRejectsPartialOrFractionalSourceQuantity(String quantity) {
        ProjectPurchaseInboundSaveReqVO req = request("COMPANY", null, 11L, 102L); req.getItems().get(0).setQty(new BigDecimal(quantity));
        assertThrows(ServiceException.class, () -> service.create(req, 77L)); assertEquals(0, count("project_purchase_inbound"));
    }

    @Test void companyRejectsDuplicateSourceLinesAndUnapprovedPlan() {
        assertThrows(ServiceException.class, () -> service.create(request("COMPANY", null, 11L, 102L, 102L), 77L));
        jdbc.update("UPDATE project_plan_approval SET status='draft' WHERE id=100");
        assertThrows(ServiceException.class, () -> service.create(request("COMPANY", null, 11L, 102L), 77L));
        assertEquals(0, count("project_purchase_inbound"));
    }

    @Test void companyDraftsDoNotReserveButConfirmationAndFurtherCreationRejectRepeat() {
        Long first = service.create(request("COMPANY", null, 11L, 102L), 77L);
        Long second = service.create(request("COMPANY", null, 12L, 102L), 77L);
        assertDecimal("0", service.planItems(100L, null, "COMPANY").get(0).getReceivedQty());
        service.confirm(first, 77L);
        assertTrue(assertThrows(ServiceException.class, () -> service.confirm(second, 77L)).getMessage().contains("重复入库"));
        assertThrows(ServiceException.class, () -> service.create(request("COMPANY", null, 12L, 102L), 77L));
        assertEquals("draft", service.get(second).getStatus()); assertEquals(1, count("project_stock_ledger"));
    }

    @Test void concurrentCrossWarehouseConfirmSerializesPlanAndPostsSourceOnlyOnce() throws Exception {
        Long first = service.create(request("COMPANY", null, 11L, 102L), 77L);
        Long second = service.create(request("COMPANY", null, 12L, 102L), 77L);
        trace.pauseFirstPosting(); ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> winner = pool.submit(() -> { Thread.currentThread().setName("ph2-029-winner"); login(1L); service.confirm(first, 77L); });
            assertTrue(trace.firstPosting.await(10, TimeUnit.SECONDS));
            Future<Throwable> contender = pool.submit(() -> { Thread.currentThread().setName("ph2-029-contender"); login(1L);
                try { service.confirm(second, 88L); return null; } catch (Throwable failure) { return failure; } });
            assertTrue(trace.secondPlanLock.await(10, TimeUnit.SECONDS)); trace.release(); winner.get(15, TimeUnit.SECONDS);
            Throwable rejected = contender.get(15, TimeUnit.SECONDS); assertTrue(rejected instanceof ServiceException);
            assertTrue(rejected.getMessage().contains("重复入库")); assertEquals(1, count("project_stock_ledger"));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_purchase_inbound WHERE status='confirmed'", Integer.class));
            assertDecimal("3", jdbc.queryForObject("SELECT SUM(current_qty) FROM project_stock_balance", BigDecimal.class));
        } finally { trace.release(); pool.shutdownNow(); }
    }

    @Test void laterRealLedgerSqlFailureRollsBackAllEarlierStockAndDocumentWrites() {
        Long id = service.create(request("COMPANY", null, 11L, 102L, 103L), 77L);
        Map<String, List<Map<String, Object>>> before = snapshot(TABLES.toArray(new String[0]));
        jdbc.execute("CREATE TRIGGER ph2029_fail_second_ledger BEFORE INSERT ON project_stock_ledger FOR EACH ROW BEGIN IF NEW.material_id=21 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-029 second ledger failure'; END IF; END");
        assertThrows(DataAccessException.class, () -> service.confirm(id, 77L));
        assertEquals(before, snapshot(TABLES.toArray(new String[0]))); assertEquals("draft", service.get(id).getStatus());
        assertTrue(trace.sql.stream().anyMatch(sql -> sql.startsWith("insert into project_stock_ledger")));
    }

    @Test void companyInternalReverseKeepsOriginalRecordsAndRestoresCapacity() {
        Long id = service.create(request("COMPANY", null, 11L, 102L), 77L); service.confirm(id, 77L);
        List<Map<String, Object>> original = jdbc.queryForList("SELECT * FROM project_stock_ledger ORDER BY id");
        service.reverse(id, 88L, "隔离验证内部冲销"); service.reverse(id, 88L, "隔离验证内部冲销");
        assertEquals("reversed", service.get(id).getStatus()); assertEquals(2, count("project_stock_ledger"));
        assertEquals(original, jdbc.queryForList("SELECT * FROM project_stock_ledger WHERE reverse_flag=0 ORDER BY id"));
        assertEquals("88", jdbc.queryForObject("SELECT creator FROM project_stock_ledger WHERE reverse_flag=1", String.class));
        assertDecimal("0", jdbc.queryForObject("SELECT SUM(current_qty) FROM project_stock_balance", BigDecimal.class));
        assertDecimal("3", service.planItems(100L, null, "COMPANY").get(0).getRemainingQty());
    }

    @Test void tenantIsolationCoversCompanyDocumentAndCapacity() {
        Long id = service.create(request("COMPANY", null, 11L, 102L), 77L); service.confirm(id, 77L);
        login(2L);
        assertThrows(ServiceException.class, () -> service.get(id)); assertThrows(ServiceException.class, () -> service.confirm(id, 77L));
        assertTrue(inbounds.selectConfirmedByPlanProject(100L, null).isEmpty());
        assertThrows(ServiceException.class, () -> service.planItems(100L, null, "COMPANY"));
        login(1L); assertEquals(1, inbounds.selectConfirmedByPlanProject(100L, null).size());
    }

    @Test void companyDraftDeleteDoesNotWriteStock() {
        Long id = service.create(request("COMPANY", null, 11L, 102L), 77L); service.delete(id, 77L);
        assertThrows(ServiceException.class, () -> service.get(id)); assertEquals(0, count("project_stock_ledger"));
        assertDecimal("3", service.planItems(100L, null, "COMPANY").get(0).getRemainingQty());
    }

    @Test void migrationPreservesOldProjectQuantityMoneyAndIsRepeatable() throws Exception {
        assertTrue(Files.exists(Paths.get(MIGRATION)), "PH2-029迁移尚未实现");
        jdbc.execute("ALTER TABLE project_purchase_inbound MODIFY project_id BIGINT NOT NULL");
        Long old = service.create(request("PROJECT", 200L, 11L, 101L), 77L);
        Map<String, List<Map<String, Object>>> before = snapshot(TABLES.toArray(new String[0]));
        script(MIGRATION); script(MIGRATION);
        assertEquals(before, snapshot(TABLES.toArray(new String[0])));
        assertEquals("YES", nullable()); assertEquals(200L, service.get(old).getProjectId());
        assertDecimal("2.46", service.get(old).getItems().get(0).getAmount());
        Long company = service.create(request("COMPANY", null, 11L, 102L), 77L);
        assertNull(service.get(company).getProjectId());
        Map<String, List<Map<String, Object>>> withCompany = snapshot(TABLES.toArray(new String[0]));
        assertThrows(DataAccessException.class, () -> script(ROLLBACK));
        assertEquals("YES", nullable()); assertEquals(withCompany, snapshot(TABLES.toArray(new String[0])));
    }

    @Test void migrationRejectsMismatchedColumnWithoutDataChangesAndRollbackWithoutCompanyWorks() throws Exception {
        assertTrue(Files.exists(Paths.get(MIGRATION)), "PH2-029迁移尚未实现");
        jdbc.execute("ALTER TABLE project_purchase_inbound MODIFY project_id BIGINT UNSIGNED NULL");
        Map<String, List<Map<String, Object>>> before = snapshot(TABLES.toArray(new String[0]));
        assertThrows(DataAccessException.class, () -> script(MIGRATION)); assertEquals(before, snapshot(TABLES.toArray(new String[0])));
        jdbc.execute("ALTER TABLE project_purchase_inbound MODIFY project_id BIGINT NULL");
        script(ROLLBACK); script(ROLLBACK); assertEquals("NO", nullable());
        assertEquals(before, snapshot(TABLES.toArray(new String[0])));
    }

    private String nullable() { return jdbc.queryForObject("SELECT IS_NULLABLE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_purchase_inbound' AND COLUMN_NAME='project_id'", String.class); }
}
