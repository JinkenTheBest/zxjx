package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** 真实仓库档案、MyBatis租户SQL、Spring事务和MySQL行锁的组合验证，无业务mock。 */
@Import({ProjectStockBalanceServiceImpl.class, ProjectStockBatchPostingServiceImpl.class,
        ProjectUnifiedStockService.class, ProjectWarehouseServiceImpl.class,
        ProjectStockMySqlTestSupport.Configuration.class, JacksonAutoConfiguration.class})
@MapperScan(basePackageClasses = {ProjectMaterialMapper.class, ProjectWarehouseMapper.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13335/ph2_035_balance?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "SELECT 1", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectStockWarehouseMySqlIT extends ProjectStockMySqlTestSupport {
    @Test void selectedWarehousePostingPreservesQuantitiesAmountsAndOperator() {
        ProjectStockAdjustReqDTO incoming = adjust(warehouseA, "amount-in", "3.1250");
        incoming.setUnitPrice(new BigDecimal("1.23"));
        incoming.setAmount(new BigDecimal("3.84"));
        stock.increaseStock(incoming);
        stock.decreaseStock(adjust(warehouseB, "amount-out", "4.2500"));
        assertBalance(MATERIAL, TENANT, warehouseA, "13.1250");
        assertBalance(MATERIAL, TENANT, warehouseB, "15.7500");
        assertTotal(MATERIAL, TENANT, "28.8750");
        ProjectStockLedgerDO ledger = ledgers.selectByIdempotencyKey("amount-in");
        assertDecimal("1.23", ledger.getUnitPrice());
        assertDecimal("3.84", ledger.getAmount());
        assertDecimal("10", ledger.getBeforeQty());
        assertDecimal("13.125", ledger.getAfterQty());
        assertDecimal("33.125", ledger.getTotalAfterQty());
        assertEquals("MySQL仓库A", ledger.getWarehouseName());
        assertEquals("warehouse", ledger.getQuantityScope());
        assertEquals("993507", ledger.getCreator());
        assertEquals(TENANT, ledger.getTenantId().longValue());
        assertEquals(2, ledgerCount(TENANT));
    }

    @Test void insufficientSelectedWarehouseCannotBorrowFromOtherWarehouse() {
        ServiceException single = assertThrows(ServiceException.class,
                () -> stock.decreaseStock(adjust(warehouseA, "short-single", "15")));
        assertTrue(single.getMessage().contains("所选仓库库存不足"));
        ServiceException grouped = assertThrows(ServiceException.class, () -> batch.postBatch(request("short-batch",
                mutation(MATERIAL, warehouseA, "short-batch", "out", "15", 300L))));
        assertTrue(grouped.getMessage().contains("所选仓库库存不足"));
        assertInitialState();
    }

    @Test void repeatedPayloadIsIdempotentAndChangedWarehouseOrAmountIsRejected() {
        stock.increaseStock(adjust(warehouseA, "single-repeat", "3"));
        stock.increaseStock(adjust(warehouseA, "single-repeat", "3.0000"));
        assertThrows(ServiceException.class, () -> stock.increaseStock(adjust(warehouseB, "single-repeat", "3")));
        ProjectStockBatchPostReqDTO first = request("batch-repeat",
                mutation(MATERIAL, warehouseB, "batch-repeat", "in", "2", 400L));
        ProjectStockBatchPostResultDTO initial = batch.postBatch(first);
        assertEquals(initial.getLedgerIds(), batch.postBatch(request("batch-repeat",
                mutation(MATERIAL, warehouseB, "batch-repeat", "in", "2.0000", 400L))).getLedgerIds());
        ProjectStockMutationDTO altered = mutation(MATERIAL, warehouseB, "batch-repeat", "in", "2", 400L);
        altered.setAmount(new BigDecimal("3"));
        assertThrows(ServiceException.class, () -> batch.postBatch(request("batch-repeat", altered)));
        assertBalance(MATERIAL, TENANT, warehouseA, "13");
        assertBalance(MATERIAL, TENANT, warehouseB, "22");
        assertTotal(MATERIAL, TENANT, "35");
        assertEquals(2, ledgerCount(TENANT));
    }

    @Test void nullProjectIdRemainsNullAndIdenticalRetryWritesOnlyOneLedger() {
        ProjectStockAdjustReqDTO first = adjust(warehouseA, "null-project-repeat", "3");
        first.setProjectId(null);
        stock.increaseStock(first);
        ProjectStockLedgerDO persisted = ledgers.selectByIdempotencyKey("null-project-repeat");
        assertNull(persisted.getProjectId());
        ProjectStockAdjustReqDTO retry = adjust(warehouseA, "null-project-repeat", "3");
        retry.setProjectId(null);
        stock.increaseStock(retry);
        assertEquals(persisted.getId(), ledgers.selectByIdempotencyKey("null-project-repeat").getId());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE tenant_id=? AND idempotency_key=? AND project_id IS NULL",
                Integer.class, TENANT, "null-project-repeat"));
        assertEquals(1, ledgerCount(TENANT));
        assertBalance(MATERIAL, TENANT, warehouseA, "13");
        assertBalance(MATERIAL, TENANT, warehouseB, "20");
        assertTotal(MATERIAL, TENANT, "33");
    }

    @Test void realWarehouseCatalogRejectsMissingDisabledVirtualAndForeignChoices() {
        jdbc.update("UPDATE project_warehouse SET status=1 WHERE code=? AND tenant_id=?", warehouseA, TENANT);
        login(OTHER);
        String foreignWarehouse = createWarehouse("其他租户仓库");
        login(TENANT);
        int index = 0;
        for (String code : Arrays.asList(null, " ", "default", "missing", "outsourcing:7", warehouseA, foreignWarehouse)) {
            String key = "invalid-" + index++;
            assertThrows(ServiceException.class, () -> stock.increaseStock(adjust(code, key, "1")));
            assertThrows(ServiceException.class, () -> batch.postBatch(request(key,
                    mutation(MATERIAL, code, key, "in", "1", 200L))));
        }
        assertInitialState();
        assertEquals(0, ledgerCount(OTHER));
    }

    @Test void realTenantInterceptorIsolatesMaterialBalancesAndLedgers() {
        login(OTHER);
        String otherWarehouse = createWarehouse("租户乙真实仓库");
        seedMaterial(OTHER_MATERIAL, OTHER, "5");
        seedBalance(OTHER_MATERIAL, OTHER, otherWarehouse, "5");
        ProjectStockAdjustReqDTO own = adjust(otherWarehouse, "tenant-repeat", "2");
        own.setMaterialId(OTHER_MATERIAL);
        stock.increaseStock(own);
        assertNull(materials.selectById(MATERIAL));
        assertThrows(ServiceException.class, () -> stock.increaseStock(adjust(otherWarehouse, "foreign-material", "1")));
        ProjectStockAdjustReqDTO foreignWarehouse = adjust(warehouseA, "foreign-warehouse", "1");
        foreignWarehouse.setMaterialId(OTHER_MATERIAL);
        assertThrows(ServiceException.class, () -> stock.increaseStock(foreignWarehouse));
        login(TENANT);
        assertNull(ledgers.selectByIdempotencyKey("tenant-repeat"));
        stock.increaseStock(adjust(warehouseA, "tenant-repeat", "1"));
        assertEquals(TENANT, ledgers.selectByIdempotencyKey("tenant-repeat").getTenantId().longValue());
        assertBalance(OTHER_MATERIAL, OTHER, otherWarehouse, "7");
        assertTotal(OTHER_MATERIAL, OTHER, "7");
        assertBalance(MATERIAL, TENANT, warehouseA, "11");
        assertBalance(MATERIAL, TENANT, warehouseB, "20");
        assertTotal(MATERIAL, TENANT, "31");
        assertEquals(1, ledgerCount(TENANT));
        assertEquals(1, ledgerCount(OTHER));
    }

    @Test void multiMaterialBatchUsesCompanyBalancesAndRetainsBusinessProjects() {
        seedMaterial(SECOND_MATERIAL, TENANT, "0");
        ProjectStockMutationDTO newScope = mutation(SECOND_MATERIAL, warehouseA, "new-scope", "in", "2.5000", 800L);
        newScope.setUnitPrice(new BigDecimal("9.87"));
        newScope.setAmount(new BigDecimal("24.68"));
        ProjectStockBatchPostResultDTO result = batch.postBatch(request("multi",
                mutation(MATERIAL, warehouseB, "multi-in", "in", "3", 200L), newScope,
                mutation(MATERIAL, warehouseA, "multi-out", "out", "4", 300L)));
        assertEquals(3, result.getLedgerIds().size());
        assertBalance(MATERIAL, TENANT, warehouseA, "6");
        assertBalance(MATERIAL, TENANT, warehouseB, "23");
        assertTotal(MATERIAL, TENANT, "29");
        assertBalance(SECOND_MATERIAL, TENANT, warehouseA, "2.5");
        assertTotal(SECOND_MATERIAL, TENANT, "2.5");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_balance WHERE tenant_id=? AND project_id<>0", Integer.class, TENANT));
        assertEquals(300L, ledgers.selectByIdempotencyKey("multi-out").getProjectId().longValue());
        assertDecimal("24.68", ledgers.selectByIdempotencyKey("new-scope").getAmount());
        assertEquals("MySQL仓库A", result.getWarehouseNameByIdempotencyKey().get("new-scope"));
    }

    @Test void realLedgerInsertFailureRollsBackSinglePosting() {
        jdbc.execute("CREATE TRIGGER ph2035_test_ledger_failure BEFORE INSERT ON project_stock_ledger FOR EACH ROW "
                + "BEGIN IF NEW.tenant_id=" + TENANT + " AND NEW.idempotency_key='single-fail' THEN "
                + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2035 single ledger write rejected'; END IF; END");
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> stock.increaseStock(adjust(warehouseA, "single-fail", "3")));
        assertCauseContains(failure, "PH2035 single ledger write rejected");
        assertInitialState();
    }

    @Test void realBatchTailFailureRollsBackEarlierLedgerBalancesAndMaterialTotals() {
        List<String> codes = sortedWarehouses();
        jdbc.execute("CREATE TRIGGER ph2035_test_ledger_failure BEFORE INSERT ON project_stock_ledger FOR EACH ROW "
                + "BEGIN IF NEW.tenant_id=" + TENANT + " AND NEW.idempotency_key='tail-fail' THEN "
                + "IF EXISTS (SELECT 1 FROM project_stock_ledger WHERE tenant_id=" + TENANT + " AND idempotency_key='tail-first') THEN "
                + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2035 tail rejected after first ledger'; "
                + "ELSE SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2035 first ledger missing'; END IF; END IF; END");
        RuntimeException failure = assertThrows(RuntimeException.class, () -> batch.postBatch(request("tail",
                mutation(MATERIAL, codes.get(1), "tail-fail", "in", "4", 200L),
                mutation(MATERIAL, codes.get(0), "tail-first", "in", "3", 300L))));
        assertCauseContains(failure, "PH2035 tail rejected after first ledger");
        assertInitialState();
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_balance WHERE tenant_id=? AND version=1", Integer.class, TENANT));
    }

    @Test void concurrentReverseInputOrderUsesSameRealLocksWithoutLostUpdates() throws Exception {
        seedMaterial(SECOND_MATERIAL, TENANT, "12");
        seedBalance(SECOND_MATERIAL, TENANT, warehouseA, "5");
        seedBalance(SECOND_MATERIAL, TENANT, warehouseB, "7");
        lockTrace.startConcurrentCapture();
        AtomicInteger names = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2,
                action -> new Thread(action, "ph2035-lock-" + names.incrementAndGet()));
        try {
            Future<?> first = executor.submit(() -> concurrentBatch("parallel-1", false));
            Future<?> second = executor.submit(() -> concurrentBatch("parallel-2", true));
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS), "并发测试线程未退出");
        }
        List<String> codes = sortedWarehouses();
        List<String> expected = Arrays.asList("material[" + MATERIAL + "]", "material[" + SECOND_MATERIAL + "]",
                "balance[" + MATERIAL + ", 0, " + codes.get(0) + "]", "balance[" + MATERIAL + ", 0, " + codes.get(1) + "]",
                "balance[" + SECOND_MATERIAL + ", 0, " + codes.get(0) + "]", "balance[" + SECOND_MATERIAL + ", 0, " + codes.get(1) + "]");
        Map<String, List<String>> traces = lockTrace.snapshot();
        assertEquals(2, traces.size());
        for (Map.Entry<String, List<String>> entry : traces.entrySet()) {
            assertTrue(entry.getValue().size() >= expected.size());
            assertEquals(expected, entry.getValue().subList(0, expected.size()));
            System.out.println("PH2-035 MySQL真实锁请求 " + entry.getKey() + " " + entry.getValue().subList(0, expected.size()));
        }
        assertBalance(MATERIAL, TENANT, warehouseA, "12");
        assertBalance(MATERIAL, TENANT, warehouseB, "22");
        assertTotal(MATERIAL, TENANT, "34");
        assertBalance(SECOND_MATERIAL, TENANT, warehouseA, "7");
        assertBalance(SECOND_MATERIAL, TENANT, warehouseB, "9");
        assertTotal(SECOND_MATERIAL, TENANT, "16");
        assertEquals(8, ledgerCount(TENANT));
    }

    private void concurrentBatch(String key, boolean reverse) {
        login(TENANT);
        try {
            List<ProjectStockMutationDTO> mutations = new ArrayList<>(Arrays.asList(
                    mutation(MATERIAL, warehouseA, key + "-1", "in", "1", 200L),
                    mutation(MATERIAL, warehouseB, key + "-2", "in", "1", 200L),
                    mutation(SECOND_MATERIAL, warehouseA, key + "-3", "in", "1", 300L),
                    mutation(SECOND_MATERIAL, warehouseB, key + "-4", "in", "1", 300L)));
            if (reverse) Collections.reverse(mutations);
            assertEquals(4, batch.postBatch(request(key, mutations.toArray(new ProjectStockMutationDTO[0]))).getLedgerIds().size());
        } finally {
            logout();
        }
    }

    private ProjectStockAdjustReqDTO adjust(String code, String key, String quantity) {
        return ProjectStockAdjustReqDTO.builder().materialId(MATERIAL).projectId(200L).warehouseCode(code)
                .warehouseName("不可信客户端名称").unit("件").qty(new BigDecimal(quantity)).unitPrice(BigDecimal.ONE)
                .amount(new BigDecimal(quantity).setScale(2, java.math.RoundingMode.HALF_UP))
                .bizType("PH2035_MYSQL").bizId(7L).bizItemId(1L).bizNo("MYSQL").idempotencyKey(key).build();
    }

    private ProjectStockMutationDTO mutation(long material, String code, String key, String direction, String quantity, Long project) {
        return ProjectStockMutationDTO.builder().materialId(material).projectId(project).warehouseCode(code)
                .warehouseName("不可信客户端名称").unit("件").direction(direction).quantity(new BigDecimal(quantity))
                .unitPrice(BigDecimal.ONE).amount(new BigDecimal(quantity).setScale(2, java.math.RoundingMode.HALF_UP)).idempotencyKey(key).build();
    }

    private ProjectStockBatchPostReqDTO request(String key, ProjectStockMutationDTO... mutations) {
        return ProjectStockBatchPostReqDTO.builder().requestId(key).action("POST").bizType("PH2035_MYSQL")
                .bizId(7L).mutations(Arrays.asList(mutations)).build();
    }

    private List<String> sortedWarehouses() {
        List<String> result = new ArrayList<>(Arrays.asList(warehouseA, warehouseB));
        Collections.sort(result);
        return result;
    }

    private void assertCauseContains(Throwable failure, String text) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null && cause.getMessage().contains(text)) return;
        }
        fail("缺少真实MySQL失败原因：" + text, failure);
    }
}
