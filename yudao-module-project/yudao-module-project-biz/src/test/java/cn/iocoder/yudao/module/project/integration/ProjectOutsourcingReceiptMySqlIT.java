package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOutputCostAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptCommandValidator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptDedupCoordinator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptDraftPersistence;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptFrozenFactValidator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptPostingPlannerImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptSnapshotAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingConsumptionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReceiptCostPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/**
 * O12-T6 MySQL acceptance skeleton. The fixture builders intentionally remain RED until the
 * receipt domain types and one-transaction posting implementation exist.
 */
@Import({ProjectOutsourcingReceiptServiceImpl.class, ProjectOutsourcingReceiptPostingPlannerImpl.class,
        ProjectOutsourcingReceiptDedupCoordinator.class, ProjectOutsourcingReceiptCommandValidator.class,
        ProjectOutsourcingReceiptDraftPersistence.class, ProjectOutsourcingReceiptSnapshotAssembler.class,
        ProjectOutsourcingReceiptFrozenFactValidator.class, ProjectOutsourcingReceiptCostPolicy.class,
        ProjectOutsourcingAllocationServiceImpl.class, ProjectStockBatchPostingServiceImpl.class,
        ProjectOutsourcingStatePolicy.class, ProjectOutsourcingRequestHasher.class,
        ProjectOutsourcingReceiptMySqlIT.TenantDatabaseTestConfiguration.class})
class ProjectOutsourcingReceiptMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 960077L;
    private static final Long OPERATOR_ID = 960001L;
    private static final String TARGET_WAREHOUSE = "A01";
    private static final AtomicLong IDS = new AtomicLong(9_600_000_000L);

    @Resource private ProjectOutsourcingReceiptService receiptService;
    @Resource private ProjectOutsourcingReceiptMapper receiptMapper;
    @Resource private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Resource private ProjectOutsourcingVirtualOutflowAllocationMapper allocationMapper;
    @Resource private ProjectOutsourcingOutputCostAllocationMapper outputCostMapper;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @SpyBean private RecordingOperationLogService operationLogService;

    @BeforeEach
    void setTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void testCreateReceipt_tenantUniqueNumberAndCrossTenantIsolation() {
        ReceiptScenario scenario = givenDraftReceipt("tenant-a");
        ProjectOutsourcingReceiptDO tenantAReceipt = receiptService.getReceipt(scenario.receiptId);
        assertNotNull(tenantAReceipt);
        assertEquals(TENANT_ID, tenantAReceipt.getTenantId());

        TenantContextHolder.setTenantId(TENANT_ID + 1);
        try {
            assertNull(receiptService.getReceipt(scenario.receiptId));
            assertEquals(0, receiptService.getReceiptItems(scenario.receiptId).size());
            assertThrows(ServiceException.class, () -> receiptService.confirmReceipt(
                    scenario.receiptId, action("cross-confirm", "cross tenant"), OPERATOR_ID));
            assertThrows(ServiceException.class, () -> receiptService.reverseReceipt(
                    scenario.receiptId, action("cross-reverse", "cross tenant"), OPERATOR_ID));
            assertEquals(0, rowCount("project_outsourcing_receipt", scenario.receiptId));

            ReceiptScenario tenantB = seedScenario("tenant-b", "5.0000", "10.00");
            Long tenantBIssueItemId = addConfirmedIssue(tenantB, "3.0000", "20.00",
                    LocalDateTime.of(2026, 7, 28, 8, 0));
            ProjectOutsourcingReceiptCreateDTO sameNumber = receiptRequest(tenantB,
                    scenario.createRequest.getReceiptNo(), "1.0000",
                    quantities(tenantBIssueItemId, "1.0000"));
            assertNotNull(receiptService.createReceipt(sameNumber, OPERATOR_ID));
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }

        assertEquals("DRAFT", receiptService.getReceipt(scenario.receiptId).getStatus());
        assertEquals(0, receiptLedgerCount(scenario.receiptId));
    }

    @Test
    void testConfirmReceipt_twoIssuesAllocateVirtualOutflowFifo() {
        ReceiptScenario scenario = givenReceiptAgainstTwoConfirmedIssues(
                "fifo", "3.0000", "5.0000", "6.0000");

        receiptService.confirmReceipt(scenario.receiptId,
                action("fifo-confirm", "consume oldest issue first"), OPERATOR_ID);

        List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations =
                allocationMapper.selectListByOutflow("OUTSOURCING_RECEIPT", scenario.receiptId);
        assertEquals(2, allocations.size());
        assertEquals(scenario.firstIssueItemId, allocations.get(0).getSourceIssueItemId());
        assertMoney("3.0000", allocations.get(0).getQuantity());
        assertEquals(scenario.secondIssueItemId, allocations.get(1).getSourceIssueItemId());
        assertMoney("3.0000", allocations.get(1).getQuantity());
        assertMoney("2.0000", virtualBalance(scenario));
        assertEquals(1, commandCount("fifo-confirm", "CONFIRM_RECEIPT"));
    }

    @Test
    void testConfirmReceipt_partialReceiptsUseCumulativeAmountDelta() {
        ReceiptScenario scenario = givenReleasedOrderForPartialReceipts("partial");
        Long firstReceiptId = createOutputReceipt(scenario, "R-partial-1", "1.0000");
        Long secondReceiptId = createOutputReceipt(scenario, "R-partial-2", "2.0000");

        receiptService.confirmReceipt(firstReceiptId,
                action("partial-confirm-1", "first partial"), OPERATOR_ID);
        receiptService.confirmReceipt(secondReceiptId,
                action("partial-confirm-2", "final partial"), OPERATOR_ID);

        ProjectOutsourcingOutputCostAllocationDO first = onlyOutputCost(firstReceiptId);
        ProjectOutsourcingOutputCostAllocationDO second = onlyOutputCost(secondReceiptId);
        assertMoney("6.00", first.getServiceGrossAmount());
        assertMoney("5.31", first.getServiceNetAmount());
        assertMoney("0.69", first.getServiceTaxAmount());
        assertMoney("12.00", second.getServiceGrossAmount());
        assertMoney("10.62", second.getServiceNetAmount());
        assertMoney("1.38", second.getServiceTaxAmount());
        assertMoney("18.00", first.getServiceGrossAmount().add(second.getServiceGrossAmount()));
        assertMoney("15.93", first.getServiceNetAmount().add(second.getServiceNetAmount()));
        assertMoney("2.07", first.getServiceTaxAmount().add(second.getServiceTaxAmount()));
    }

    @Test
    void testConfirmAndReverseReceipt_splitsOneVirtualAllocationAcrossTwoOutputs() {
        ReceiptScenario scenario = seedScenario("split-output", "2.0000", "0.00");
        scenario.firstIssueItemId = addConfirmedIssue(scenario, "2.0000", "0.01",
                LocalDateTime.of(2026, 7, 28, 8, 0));
        scenario.createRequest = splitOutputReceiptRequest(scenario, "R-" + token("split-output"));
        scenario.receiptId = receiptService.createReceipt(scenario.createRequest, OPERATOR_ID);

        receiptService.confirmReceipt(scenario.receiptId,
                action("split-output-confirm", "split one issue lot across outputs"), OPERATOR_ID);

        List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations =
                allocationMapper.selectListByOutflow("OUTSOURCING_RECEIPT", scenario.receiptId);
        List<ProjectOutsourcingOutputCostAllocationDO> costs =
                outputCostMapper.selectListByReceiptId(scenario.receiptId);
        assertEquals(1, allocations.size());
        assertEquals(2, costs.size());
        assertEquals(allocations.get(0).getId(), costs.get(0).getConsumptionAllocationId());
        assertEquals(allocations.get(0).getId(), costs.get(1).getConsumptionAllocationId());
        assertEquals(2, costs.stream().map(ProjectOutsourcingOutputCostAllocationDO::getOutputReceiptItemId)
                .distinct().count());
        assertMoney("2.0000", costs.stream()
                .map(ProjectOutsourcingOutputCostAllocationDO::getAllocatedInputQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney("0.02", costs.stream()
                .map(ProjectOutsourcingOutputCostAllocationDO::getAllocatedInputCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney("0.0000", virtualBalance(scenario));

        receiptService.reverseReceipt(scenario.receiptId,
                action("split-output-reverse", "reverse split output receipt"), OPERATOR_ID);

        assertEquals("REVERSED", receiptService.getReceipt(scenario.receiptId).getStatus());
        assertMoney("2.0000", virtualBalance(scenario));
        assertEquals(3, jdbc().queryForObject("SELECT COUNT(*) FROM project_stock_ledger "
                        + "WHERE tenant_id=? AND reverse_flag=1 AND biz_type='OUTSOURCING_RECEIPT' "
                        + "AND biz_id=?", Integer.class,
                TenantContextHolder.getRequiredTenantId(), scenario.receiptId));
    }

    @Test
    void testConfirmReceipt_failureRollsBackAndSameRequestCanRetry() {
        ReceiptScenario scenario = givenConfirmableReceipt("retry");
        ProjectOutsourcingActionDTO action = action("retry-confirm", "retry after log recovery");
        doThrow(new IllegalStateException("operation log failed")).when(operationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        assertThrows(IllegalStateException.class,
                () -> receiptService.confirmReceipt(scenario.receiptId, action, OPERATOR_ID));
        assertEquals("DRAFT", receiptService.getReceipt(scenario.receiptId).getStatus());
        assertEquals(0, receiptLedgerCount(scenario.receiptId));
        assertEquals(0, allocationCount(scenario.receiptId));
        assertEquals(0, commandCount("retry-confirm", "CONFIRM_RECEIPT"));

        reset(operationLogService);
        receiptService.confirmReceipt(scenario.receiptId, action, OPERATOR_ID);
        assertEquals("CONFIRMED", receiptService.getReceipt(scenario.receiptId).getStatus());
        assertEquals(1, commandCount("retry-confirm", "CONFIRM_RECEIPT"));
        assertEquals(scenario.expectedLedgerCount, receiptLedgerCount(scenario.receiptId));
        assertEquals(scenario.expectedAllocationCount, allocationCount(scenario.receiptId));
    }

    @Test
    void testReverseReceipt_requiresStrictLifoAndRestoresFrozenFacts() {
        ReceiptScenario scenario = givenTwoConfirmedReceipts("lifo");
        BigDecimal confirmedVirtualQty = virtualBalance(scenario);
        int confirmedLedgerCount = receiptLedgerCount(scenario.firstReceiptId)
                + receiptLedgerCount(scenario.secondReceiptId);

        assertThrows(ServiceException.class, () -> receiptService.reverseReceipt(
                scenario.firstReceiptId, action("reverse-old", "must reject older receipt"), OPERATOR_ID));
        assertEquals("CONFIRMED", receiptService.getReceipt(scenario.firstReceiptId).getStatus());
        assertMoney(confirmedVirtualQty.toPlainString(), virtualBalance(scenario));
        assertEquals(confirmedLedgerCount, receiptLedgerCount(scenario.firstReceiptId)
                + receiptLedgerCount(scenario.secondReceiptId));

        receiptService.reverseReceipt(scenario.secondReceiptId,
                action("reverse-new", "reverse latest receipt"), OPERATOR_ID);
        receiptService.reverseReceipt(scenario.firstReceiptId,
                action("reverse-old-retry", "reverse remaining receipt"), OPERATOR_ID);

        assertEquals("REVERSED", receiptService.getReceipt(scenario.firstReceiptId).getStatus());
        assertEquals("REVERSED", receiptService.getReceipt(scenario.secondReceiptId).getStatus());
        assertMoney(scenario.initialVirtualQty, virtualBalance(scenario));
        assertEquals(scenario.expectedReverseLedgerCount, reverseLedgerCount(scenario));
        assertEquals(scenario.expectedAllocationCount,
                allocationCount(scenario.firstReceiptId) + allocationCount(scenario.secondReceiptId));
    }

    private ReceiptScenario givenDraftReceipt(String name) {
        ReceiptScenario scenario = seedScenario(name, "5.0000", "10.00");
        scenario.firstIssueItemId = addConfirmedIssue(scenario, "3.0000", "20.00",
                LocalDateTime.of(2026, 7, 28, 8, 0));
        scenario.createRequest = receiptRequest(scenario, "R-" + token(name), "1.0000",
                quantities(scenario.firstIssueItemId, "1.0000"));
        scenario.receiptId = receiptService.createReceipt(scenario.createRequest, OPERATOR_ID);
        return scenario;
    }

    private ReceiptScenario givenReceiptAgainstTwoConfirmedIssues(String name, String firstIssueQty,
                                                                   String secondIssueQty, String consumeQty) {
        ReceiptScenario scenario = seedScenario(name, "10.0000", "10.00");
        scenario.firstIssueItemId = addConfirmedIssue(scenario, firstIssueQty, "20.00",
                LocalDateTime.of(2026, 7, 28, 8, 0));
        scenario.secondIssueItemId = addConfirmedIssue(scenario, secondIssueQty, "30.00",
                LocalDateTime.of(2026, 7, 28, 9, 0));
        BigDecimal firstConsumption = new BigDecimal(firstIssueQty).min(new BigDecimal(consumeQty));
        BigDecimal secondConsumption = new BigDecimal(consumeQty).subtract(firstConsumption);
        Map<Long, String> quantities = new LinkedHashMap<>();
        quantities.put(scenario.firstIssueItemId, firstConsumption.toPlainString());
        if (secondConsumption.signum() > 0) {
            quantities.put(scenario.secondIssueItemId, secondConsumption.toPlainString());
        }
        scenario.createRequest = receiptRequest(
                scenario, "R-" + token(name), consumeQty, quantities);
        scenario.receiptId = receiptService.createReceipt(scenario.createRequest, OPERATOR_ID);
        scenario.expectedLedgerCount = 2;
        scenario.expectedAllocationCount = quantities.size();
        return scenario;
    }

    private ReceiptScenario givenReleasedOrderForPartialReceipts(String name) {
        ReceiptScenario scenario = seedScenario(name, "3.0000", "6.00");
        scenario.firstIssueItemId = addConfirmedIssue(scenario, "3.0000", "20.00",
                LocalDateTime.of(2026, 7, 28, 8, 0));
        return scenario;
    }

    private ReceiptScenario givenConfirmableReceipt(String name) {
        ReceiptScenario scenario = seedScenario(name, "5.0000", "10.00");
        scenario.firstIssueItemId = addConfirmedIssue(scenario, "3.0000", "20.00",
                LocalDateTime.of(2026, 7, 28, 8, 0));
        scenario.createRequest = receiptRequest(scenario, "R-" + token(name), "2.0000",
                quantities(scenario.firstIssueItemId, "2.0000"));
        scenario.receiptId = receiptService.createReceipt(scenario.createRequest, OPERATOR_ID);
        scenario.expectedLedgerCount = 2;
        scenario.expectedAllocationCount = 1;
        return scenario;
    }

    private ReceiptScenario givenTwoConfirmedReceipts(String name) {
        ReceiptScenario scenario = seedScenario(name, "4.0000", "8.00");
        scenario.firstIssueItemId = addConfirmedIssue(scenario, "4.0000", "20.00",
                LocalDateTime.of(2026, 7, 28, 8, 0));
        scenario.initialVirtualQty = "4.0000";
        scenario.firstReceiptId = createOutputReceipt(scenario, "R-" + token(name + "-1"), "1.0000");
        receiptService.confirmReceipt(scenario.firstReceiptId,
                action(token(name + "-confirm-1"), "confirm first receipt"), OPERATOR_ID);
        scenario.secondReceiptId = createOutputReceipt(scenario, "R-" + token(name + "-2"), "1.0000");
        receiptService.confirmReceipt(scenario.secondReceiptId,
                action(token(name + "-confirm-2"), "confirm second receipt"), OPERATOR_ID);
        scenario.expectedAllocationCount = 2;
        scenario.expectedReverseLedgerCount = 4;
        return scenario;
    }

    private Long createOutputReceipt(ReceiptScenario scenario, String receiptNo, String quantity) {
        return receiptService.createReceipt(receiptRequest(scenario, receiptNo, quantity,
                quantities(scenario.firstIssueItemId, quantity)), OPERATOR_ID);
    }

    private ReceiptScenario seedScenario(String name, String settlementQuantity, String unitPrice) {
        String value = token(name);
        ReceiptScenario scenario = new ReceiptScenario();
        scenario.projectId = nextId();
        scenario.orderId = nextId();
        scenario.inputMaterialId = nextId();
        scenario.outputMaterialId = nextId();
        scenario.inputOrderItemId = nextId();
        scenario.outputOrderItemId = nextId();
        scenario.vendorId = nextId();
        scenario.virtualWarehouseCode = "outsourcing:" + scenario.vendorId;
        scenario.targetWarehouseCode = TARGET_WAREHOUSE;
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        jdbc().update("INSERT INTO project_material "
                        + "(id, material_code, material_name, unit, reference_price, status, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?)",
                scenario.inputMaterialId, "IN-" + value, "Input " + value, "piece",
                new BigDecimal("20.00"), 0, tenantId);
        jdbc().update("INSERT INTO project_material "
                        + "(id, material_code, material_name, unit, reference_price, status, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?)",
                scenario.outputMaterialId, "OUT-" + value, "Output " + value, "piece",
                BigDecimal.ZERO, 0, tenantId);
        jdbc().update("INSERT INTO project_outsourcing_order "
                        + "(id, order_no, project_id, plan_approval_id, vendor_id, vendor_code_snapshot, "
                        + "vendor_name_snapshot, order_type, currency, status, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                scenario.orderId, "O-" + value, scenario.projectId, nextId(), scenario.vendorId,
                "V-" + value, "Vendor " + value, "PROCESSING", "CNY", "IN_PROGRESS", tenantId);
        insertOrderItem(scenario.inputOrderItemId, scenario.orderId, "INPUT", scenario.inputMaterialId,
                "IN-" + value, "Input " + value, "10.0000", "FIXED", "10.0000", "0.00", tenantId);
        insertOrderItem(scenario.outputOrderItemId, scenario.orderId, "OUTPUT", scenario.outputMaterialId,
                "OUT-" + value, "Output " + value, settlementQuantity, "PROCESSED_OUTPUT",
                settlementQuantity, unitPrice, tenantId);
        jdbc().update("INSERT INTO project_stock_balance "
                        + "(id, material_id, project_id, warehouse_code, warehouse_name, current_qty, "
                        + "available_qty, locked_qty, unit, version, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                nextId(), scenario.inputMaterialId, scenario.projectId, TARGET_WAREHOUSE,
                "Main warehouse", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "piece", 0, tenantId);
        return scenario;
    }

    private void insertOrderItem(Long id, Long orderId, String role, Long materialId,
            String materialCode, String materialName, String plannedQuantity, String settlementBasis,
            String settlementQuantity, String unitPrice, Long tenantId) {
        jdbc().update("INSERT INTO project_outsourcing_order_item "
                        + "(id, order_id, item_role, material_id, material_code_snapshot, "
                        + "material_name_snapshot, unit_snapshot, planned_quantity, cancelled_quantity, "
                        + "settlement_basis, settlement_quantity, tax_included_unit_price, tax_rate, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                id, orderId, role, materialId, materialCode, materialName, "piece",
                new BigDecimal(plannedQuantity), BigDecimal.ZERO, settlementBasis,
                new BigDecimal(settlementQuantity), new BigDecimal(unitPrice), new BigDecimal("13.0000"), tenantId);
    }

    private Long addConfirmedIssue(ReceiptScenario scenario, String quantity, String unitCost,
                                   LocalDateTime confirmedAt) {
        Long issueId = nextId();
        Long issueItemId = nextId();
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        jdbc().update("INSERT INTO project_outsourcing_issue "
                        + "(id, issue_no, order_id, project_id, status, request_id, confirmed_by, confirmed_at, "
                        + "tenant_id) VALUES (?,?,?,?,?,?,?,?,?)",
                issueId, "I-" + token("issue"), scenario.orderId, scenario.projectId, "CONFIRMED",
                token("issue-confirm"), OPERATOR_ID, confirmedAt, tenantId);
        jdbc().update("INSERT INTO project_outsourcing_issue_item "
                        + "(id, issue_id, order_item_id, material_id, material_code_snapshot, "
                        + "material_name_snapshot, unit_snapshot, quantity, inventory_unit_cost, "
                        + "source_warehouse_code, target_warehouse_code, target_warehouse_name, "
                        + "source_stock_ledger_id, target_stock_ledger_id, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                issueItemId, issueId, scenario.inputOrderItemId, scenario.inputMaterialId,
                "IN-" + scenario.inputMaterialId, "Input material", "piece", new BigDecimal(quantity),
                new BigDecimal(unitCost), "SOURCE", scenario.virtualWarehouseCode, "Virtual vendor",
                nextId(), nextId(), tenantId);
        int updated = jdbc().update("UPDATE project_stock_balance SET current_qty=current_qty+?, "
                        + "available_qty=available_qty+? WHERE material_id=? AND project_id=? "
                        + "AND warehouse_code=? AND tenant_id=? AND deleted=0",
                new BigDecimal(quantity), new BigDecimal(quantity), scenario.inputMaterialId,
                scenario.projectId, scenario.virtualWarehouseCode, tenantId);
        if (updated == 0) {
            jdbc().update("INSERT INTO project_stock_balance "
                            + "(id, material_id, project_id, warehouse_code, warehouse_name, current_qty, "
                            + "available_qty, locked_qty, unit, version, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    nextId(), scenario.inputMaterialId, scenario.projectId, scenario.virtualWarehouseCode,
                    "Virtual vendor", new BigDecimal(quantity), new BigDecimal(quantity), BigDecimal.ZERO,
                    "piece", 0, tenantId);
        }
        return issueItemId;
    }

    private ProjectOutsourcingReceiptCreateDTO receiptRequest(ReceiptScenario scenario, String receiptNo,
            String outputQuantity, Map<Long, String> consumptionQuantities) {
        List<ProjectOutsourcingConsumptionDTO> consumptions = new ArrayList<>();
        BigDecimal consumed = BigDecimal.ZERO;
        for (Map.Entry<Long, String> entry : consumptionQuantities.entrySet()) {
            ProjectOutsourcingConsumptionDTO consumption = new ProjectOutsourcingConsumptionDTO();
            consumption.setIssueItemId(entry.getKey());
            consumption.setQuantity(new BigDecimal(entry.getValue()));
            consumptions.add(consumption);
            consumed = consumed.add(consumption.getQuantity());
        }
        ProjectOutsourcingReceiptItemDTO output = new ProjectOutsourcingReceiptItemDTO();
        output.setOrderItemId(scenario.outputOrderItemId);
        output.setItemType("PROCESSED_OUTPUT");
        output.setQuantity(new BigDecimal(outputQuantity));
        output.setTargetWarehouseCode(scenario.targetWarehouseCode);
        output.setConsumptions(consumptions);
        ProjectOutsourcingReceiptItemDTO input = new ProjectOutsourcingReceiptItemDTO();
        input.setOrderItemId(scenario.inputOrderItemId);
        input.setItemType("INPUT_CONSUMPTION");
        input.setQuantity(consumed);
        ProjectOutsourcingReceiptCreateDTO request = new ProjectOutsourcingReceiptCreateDTO();
        request.setReceiptNo(receiptNo);
        request.setOrderId(scenario.orderId);
        request.setRequestId(token("receipt-create"));
        request.setRemark("receipt " + receiptNo);
        request.setItems(Arrays.asList(output, input));
        return request;
    }

    private ProjectOutsourcingReceiptCreateDTO splitOutputReceiptRequest(
            ReceiptScenario scenario, String receiptNo) {
        ProjectOutsourcingReceiptItemDTO firstOutput = new ProjectOutsourcingReceiptItemDTO();
        firstOutput.setOrderItemId(scenario.outputOrderItemId);
        firstOutput.setItemType("PROCESSED_OUTPUT");
        firstOutput.setQuantity(new BigDecimal("1.0000"));
        firstOutput.setTargetWarehouseCode(scenario.targetWarehouseCode);
        firstOutput.setConsumptions(Arrays.asList(consumption(scenario.firstIssueItemId, "0.5000")));
        ProjectOutsourcingReceiptItemDTO secondOutput = new ProjectOutsourcingReceiptItemDTO();
        secondOutput.setOrderItemId(scenario.outputOrderItemId);
        secondOutput.setItemType("PROCESSED_OUTPUT");
        secondOutput.setQuantity(new BigDecimal("1.0000"));
        secondOutput.setTargetWarehouseCode(scenario.targetWarehouseCode);
        secondOutput.setConsumptions(Arrays.asList(consumption(scenario.firstIssueItemId, "1.5000")));
        ProjectOutsourcingReceiptItemDTO input = new ProjectOutsourcingReceiptItemDTO();
        input.setOrderItemId(scenario.inputOrderItemId);
        input.setItemType("INPUT_CONSUMPTION");
        input.setQuantity(new BigDecimal("2.0000"));
        ProjectOutsourcingReceiptCreateDTO request = new ProjectOutsourcingReceiptCreateDTO();
        request.setReceiptNo(receiptNo);
        request.setOrderId(scenario.orderId);
        request.setRequestId(token("split-receipt-create"));
        request.setRemark("split output receipt");
        request.setItems(Arrays.asList(firstOutput, secondOutput, input));
        return request;
    }

    private ProjectOutsourcingConsumptionDTO consumption(Long issueItemId, String quantity) {
        ProjectOutsourcingConsumptionDTO value = new ProjectOutsourcingConsumptionDTO();
        value.setIssueItemId(issueItemId);
        value.setQuantity(new BigDecimal(quantity));
        return value;
    }

    private Map<Long, String> quantities(Long issueItemId, String quantity) {
        Map<Long, String> values = new LinkedHashMap<>();
        values.put(issueItemId, quantity);
        return values;
    }

    private Long nextId() {
        return IDS.incrementAndGet();
    }

    private String token(String value) {
        String prefix = value.substring(0, Math.min(10, value.length()));
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private ProjectOutsourcingOutputCostAllocationDO onlyOutputCost(Long receiptId) {
        List<ProjectOutsourcingReceiptItemDO> items = receiptService.getReceiptItems(receiptId);
        ProjectOutsourcingReceiptItemDO output = items.stream()
                .filter(item -> "PROCESSED_OUTPUT".equals(item.getItemType()))
                .findFirst().orElseThrow(() -> new AssertionError("missing processed output item"));
        List<ProjectOutsourcingOutputCostAllocationDO> rows =
                outputCostMapper.selectListByOutputReceiptItemId(output.getId());
        assertEquals(1, rows.size());
        return rows.get(0);
    }

    private ProjectOutsourcingActionDTO action(String requestId, String reason) {
        ProjectOutsourcingActionDTO dto = new ProjectOutsourcingActionDTO();
        dto.setRequestId(requestId);
        dto.setReason(reason);
        return dto;
    }

    private int rowCount(String table, Long id) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM " + table
                        + " WHERE id=? AND tenant_id=? AND deleted=0",
                Integer.class, id, TenantContextHolder.getRequiredTenantId());
    }

    private int commandCount(String requestId, String action) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_outsourcing_command_dedup "
                        + "WHERE tenant_id=? AND request_id=? AND action=?",
                Integer.class, TenantContextHolder.getRequiredTenantId(), requestId, action);
    }

    private int receiptLedgerCount(Long receiptId) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_stock_ledger "
                        + "WHERE tenant_id=? AND biz_type='OUTSOURCING_RECEIPT' AND biz_id=?",
                Integer.class, TenantContextHolder.getRequiredTenantId(), receiptId);
    }

    private int allocationCount(Long receiptId) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_outsourcing_virtual_outflow_allocation "
                        + "WHERE tenant_id=? AND outflow_type='OUTSOURCING_RECEIPT' AND outflow_id=? AND deleted=0",
                Integer.class, TenantContextHolder.getRequiredTenantId(), receiptId);
    }

    private BigDecimal virtualBalance(ReceiptScenario scenario) {
        return jdbc().queryForObject("SELECT current_qty FROM project_stock_balance "
                        + "WHERE tenant_id=? AND material_id=? AND project_id=? AND warehouse_code=? AND deleted=0",
                BigDecimal.class, TenantContextHolder.getRequiredTenantId(), scenario.inputMaterialId,
                scenario.projectId, scenario.virtualWarehouseCode);
    }

    private int reverseLedgerCount(ReceiptScenario scenario) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_stock_ledger "
                        + "WHERE tenant_id=? AND reverse_flag=1 AND biz_type='OUTSOURCING_RECEIPT' "
                        + "AND biz_id IN (?, ?)", Integer.class,
                TenantContextHolder.getRequiredTenantId(), scenario.firstReceiptId, scenario.secondReceiptId);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private JdbcTemplate jdbc() {
        return new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantDatabaseTestConfiguration {
        @Bean
        TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }

        @Bean
        RecordingOperationLogService operationLogService() {
            return new RecordingOperationLogService();
        }
    }

    static final class RecordingOperationLogService implements ProjectOperationLogService {
        @Override
        public Long createOperationLog(ProjectOperationLogCreateReqDTO request) {
            return 1L;
        }

        @Override
        public PageResult<ProjectOperationLogDO> getOperationLogPage(
                ProjectOperationLogPageReqVO pageReqVO) {
            return new PageResult<>(new ArrayList<>(), 0L);
        }

        @Override
        public PageResult<ProjectOperationLogDO> getProjectOperationLogPage(Long projectId, PageParam pageParam) {
            return new PageResult<>(new ArrayList<>(), 0L);
        }

        @Override
        public PageResult<ProjectOperationLogDO> getContractOperationLogPage(Long contractId, PageParam pageParam) {
            return new PageResult<>(new ArrayList<>(), 0L);
        }
    }

    private static final class ReceiptScenario {
        private Long receiptId;
        private Long firstReceiptId;
        private Long secondReceiptId;
        private Long firstIssueItemId;
        private Long secondIssueItemId;
        private Long outputOrderItemId;
        private Long inputOrderItemId;
        private Long orderId;
        private Long projectId;
        private Long vendorId;
        private Long inputMaterialId;
        private Long outputMaterialId;
        private String targetWarehouseCode;
        private String virtualWarehouseCode;
        private String initialVirtualQty;
        private int expectedLedgerCount;
        private int expectedAllocationCount;
        private int expectedReverseLedgerCount;
        private ProjectOutsourcingReceiptCreateDTO createRequest;
    }
}
