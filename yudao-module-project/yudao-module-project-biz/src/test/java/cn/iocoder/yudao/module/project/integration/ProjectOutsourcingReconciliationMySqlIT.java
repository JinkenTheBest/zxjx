package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptCommandValidator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptDedupCoordinator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptDraftPersistence;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptPostingPlannerImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptSnapshotAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationDedupCoordinator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationLedgerCoordinator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationPostingPlanner;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationSnapshotAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

@Import({ProjectOutsourcingReconciliationServiceImpl.class,
        ProjectOutsourcingReconciliationDedupCoordinator.class,
        ProjectOutsourcingReconciliationPostingPlanner.class,
        ProjectOutsourcingReconciliationLedgerCoordinator.class,
        ProjectOutsourcingReconciliationSnapshotAssembler.class,
        ProjectOutsourcingReconciliationPolicy.class,
        ProjectOutsourcingSettlementCalculator.class,
        ProjectOutsourcingReceiptServiceImpl.class,
        ProjectOutsourcingReceiptPostingPlannerImpl.class,
        ProjectOutsourcingReceiptDedupCoordinator.class,
        ProjectOutsourcingReceiptCommandValidator.class,
        ProjectOutsourcingReceiptDraftPersistence.class,
        ProjectOutsourcingReceiptSnapshotAssembler.class,
        ProjectOutsourcingAllocationServiceImpl.class,
        ProjectStockBatchPostingServiceImpl.class,
        ProjectCostLedgerPostingServiceImpl.class,
        ProjectOperationLogServiceImpl.class,
        ProjectOutsourcingStatePolicy.class,
        ProjectOutsourcingRequestHasher.class,
        ProjectOutsourcingReconciliationMySqlIT.TenantDatabaseTestConfiguration.class})
class ProjectOutsourcingReconciliationMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 970077L;
    private static final Long OPERATOR_ID = 970001L;
    private static final String PHYSICAL_WAREHOUSE = "A01";
    private static final AtomicLong IDS = new AtomicLong(9_700_000_000L);

    @Resource private ProjectOutsourcingReconciliationService reconciliationService;
    @Resource private ProjectOutsourcingReceiptService receiptService;
    @Resource private ProjectStockBatchPostingService stockPostingService;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @SpyBean private ProjectOperationLogServiceImpl operationLogService;

    @BeforeEach
    void setTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void createDelete_enforcesTenantActiveSlotAndDeleteReleasesIt() {
        Scenario scenario = seedOrder("active-slot", "PARTIALLY_RECEIVED");
        Long firstId = reconciliationService.createReconciliation(
                request(scenario, "RC-active-1", "create-active-1",
                        losses(loss(scenario, "1.0000", "COMPANY")), "1.00"), OPERATOR_ID);

        assertEquals(1, count("project_outsourcing_reconciliation",
                "order_id=? AND active_slot=1 AND deleted=0", scenario.orderId));
        ProjectOutsourcingReconciliationLossDO draftLoss = onlyLoss(firstId);
        assertMoney("0.00", draftLoss.getUnitCost());
        assertMoney("0.00", draftLoss.getAmount());
        assertEquals("adjustment reason", onlyCharge(firstId).getRemark());
        assertThrows(ServiceException.class, () -> reconciliationService.createReconciliation(
                request(scenario, "RC-active-2", "create-active-2",
                        losses(loss(scenario, "1.0000", "COMPANY")), "1.00"), OPERATOR_ID));

        reconciliationService.deleteReconciliation(firstId,
                action("delete-active-1", "release active slot"), OPERATOR_ID);
        assertNull(reconciliationService.getReconciliation(firstId));
        assertEquals(0, count("project_outsourcing_reconciliation",
                "order_id=? AND active_slot=1 AND deleted=0", scenario.orderId));
        Long secondId = reconciliationService.createReconciliation(
                request(scenario, "RC-active-2", "create-active-2-retry",
                        losses(loss(scenario, "1.0000", "COMPANY")), "1.00"), OPERATOR_ID);
        assertNotNull(reconciliationService.getReconciliation(secondId));
    }

    @Test
    void confirm_persistsExactSettlementAndClosesInputEquation() {
        Scenario scenario = exactScenario("exact-settlement");
        assertFixtureReferencesAndBalances(scenario);
        Long reconciliationId = createExactReconciliation(scenario, "exact");

        reconciliationService.confirmReconciliation(reconciliationId,
                action("confirm-exact", "confirm exact settlement"), OPERATOR_ID);

        ProjectOutsourcingReconciliationDO confirmed = reconciliationService.getReconciliation(reconciliationId);
        assertEquals("CONFIRMED", confirmed.getStatus());
        assertMoney("67.80", confirmed.getServiceGrossAmount());
        assertMoney("60.00", confirmed.getServiceNetAmount());
        assertMoney("7.80", confirmed.getServiceTaxAmount());
        assertMoney("40.00", confirmed.getCompanyLossCost());
        assertMoney("40.00", confirmed.getVendorLossDeduction());
        assertMoney("-5.00", confirmed.getAdjustmentAmount());
        assertMoney("22.80", confirmed.getPayableAmount());
        assertMoney("0.0000", virtualBalance(scenario));

        List<ProjectOutsourcingReconciliationLossDO> confirmedLosses =
                reconciliationService.getReconciliationLosses(reconciliationId);
        assertEquals(2, confirmedLosses.size());
        assertMoney("10.00", confirmedLosses.get(0).getUnitCost());
        assertMoney("40.00", confirmedLosses.get(0).getAmount());
        assertMoney("10.00", confirmedLosses.get(1).getUnitCost());
        assertMoney("40.00", confirmedLosses.get(1).getAmount());
        assertCharge(reconciliationId, "SERVICE_FEE", "67.80", "60.00", "7.80");
        assertCharge(reconciliationId, "LOSS_DEDUCTION", "40.00", "40.00", "0.00");
        assertCharge(reconciliationId, "OTHER_ADJUSTMENT", "-5.00", "-5.00", "0.00");
        assertFixedCharge(reconciliationId, scenario);
        assertProcessedOutputCharge(reconciliationId, scenario);
        assertVendorDeductionLinks(reconciliationId, confirmedLosses);
        assertChargeHeaderSums(reconciliationId, confirmed);
        assertMoney("60.00", originalCost(reconciliationId, "outsourcing_service"));
        assertMoney("40.00", originalCost(reconciliationId, "outsourcing_loss"));
        assertMoney("-5.00", originalCost(reconciliationId, "outsourcing_adjustment"));
        assertEquals(2, reconciliationStockLedgerCount(reconciliationId));
        assertEquals(2, count("project_outsourcing_virtual_outflow_allocation",
                "outflow_type='OUTSOURCING_RECONCILIATION' AND outflow_id=? AND deleted=0", reconciliationId));
        assertMoney("3.0000", cancelledQuantity(scenario.inputItemId));
        assertMoney("1.0000", cancelledQuantity(scenario.outputItemId));
        assertEquals("RECONCILED", orderStatus(scenario.orderId));
        assertEquals(1, operationLogCount(reconciliationId, "outsourcing_reconciliation_confirm"));
    }

    @Test
    void confirm_underAllocatedInputRollsBackEveryWrite() {
        assertInputMismatchRollsBack("under-input", "5.0000", "confirm-under");
    }

    @Test
    void confirm_overAllocatedInputRollsBackEveryWrite() {
        assertInputMismatchRollsBack("over-input", "7.0000", "confirm-over");
    }

    @Test
    void confirm_rejectsNegativePayableAndZeroCostVendorLossWithoutWrites() {
        Scenario negative = seedOrder("negative-payable", "PARTIALLY_RECEIVED");
        addConfirmedIssue(negative, "10.0000", "10.00");
        addConfirmedReceipt(negative, "2.0000", "2.0000");
        setVirtualBalance(negative, "8.0000");
        Long negativeId = reconciliationService.createReconciliation(
                request(negative, "RC-negative", "create-negative",
                        losses(loss(negative, "8.0000", "VENDOR")), "0.00"), OPERATOR_ID);

        assertThrows(ServiceException.class, () -> reconciliationService.confirmReconciliation(
                negativeId, action("confirm-negative", "negative payable is forbidden"), OPERATOR_ID));
        assertConfirmRollback(negative, negativeId, "confirm-negative", "8.0000", "0.00");

        Scenario zeroCost = seedOrder("zero-cost-vendor", "IN_PROGRESS");
        addConfirmedIssue(zeroCost, "1.0000", "0.00");
        setVirtualBalance(zeroCost, "1.0000");
        Long zeroCostId = reconciliationService.createReconciliation(
                request(zeroCost, "RC-zero-cost", "create-zero-cost",
                        losses(loss(zeroCost, "1.0000", "VENDOR")), "0.00"), OPERATOR_ID);

        assertThrows(ServiceException.class, () -> reconciliationService.confirmReconciliation(
                zeroCostId, action("confirm-zero-cost", "zero cost vendor loss is forbidden"), OPERATOR_ID));
        assertConfirmRollback(zeroCost, zeroCostId, "confirm-zero-cost", "1.0000", "0.00");
    }

    @Test
    void confirm_logFailureRollsBackThenSameRequestRetries() {
        Scenario scenario = seedOrder("rollback-retry", "PARTIALLY_RECEIVED");
        addConfirmedIssue(scenario, "3.0000", "10.00");
        addConfirmedReceipt(scenario, "2.0000", "2.0000");
        setVirtualBalance(scenario, "1.0000");
        Long reconciliationId = reconciliationService.createReconciliation(
                request(scenario, "RC-retry", "create-retry",
                        losses(loss(scenario, "1.0000", "COMPANY")), "5.00"), OPERATOR_ID);
        ProjectOutsourcingActionDTO confirm = action("confirm-retry", "confirm after log recovery");
        doThrow(new IllegalStateException("operation log failed")).when(operationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        assertThrows(IllegalStateException.class,
                () -> reconciliationService.confirmReconciliation(reconciliationId, confirm, OPERATOR_ID));
        assertConfirmRollback(scenario, reconciliationId, "confirm-retry", "1.0000", "5.00");

        reset(operationLogService);
        reconciliationService.confirmReconciliation(reconciliationId, confirm, OPERATOR_ID);

        assertEquals("CONFIRMED", reconciliationService.getReconciliation(reconciliationId).getStatus());
        assertMoney("0.0000", virtualBalance(scenario));
        assertEquals(1, commandCount("confirm-retry", "CONFIRM_RECONCILIATION"));
        assertEquals(1, operationLogCount(reconciliationId, "outsourcing_reconciliation_confirm"));
    }

    @Test
    void receiptReverse_isBlockedWhileReconciliationIsConfirmed() {
        Scenario scenario = exactScenario("receipt-block");
        Long reconciliationId = createExactReconciliation(scenario, "receipt-block");
        reconciliationService.confirmReconciliation(reconciliationId,
                action("confirm-receipt-block", "confirm before receipt reverse"), OPERATOR_ID);

        assertThrows(ServiceException.class, () -> receiptService.reverseReceipt(scenario.receiptId,
                action("reverse-receipt-block", "confirmed reconciliation blocks receipt"), OPERATOR_ID));

        assertEquals("CONFIRMED", receiptStatus(scenario.receiptId));
        assertMoney("0.0000", virtualBalance(scenario));
        assertMoney("2.0000", physicalOutputBalance(scenario));
        assertEquals(0, receiptReverseLedgerCount(scenario.receiptId));
        assertEquals(0, commandCount("reverse-receipt-block", "REVERSE_RECEIPT"));
        assertEquals(0, operationLogCount(scenario.receiptId, "outsourcing_receipt_reverse"));
    }

    @Test
    void reverse_usesServiceLifecycleForLifoAndPostsExactOpposites() {
        Scenario scenario = exactScenario("reverse-lifo");
        setCancelledQuantities(scenario, "1.0000", "0.5000");
        Long firstId = createExactReconciliation(scenario, "lifo-first");
        reconciliationService.confirmReconciliation(firstId,
                action("confirm-lifo-first", "confirm first reconciliation"), OPERATOR_ID);
        assertMoney("3.0000", cancelledQuantity(scenario.inputItemId));
        assertMoney("1.0000", cancelledQuantity(scenario.outputItemId));

        reconciliationService.reverseReconciliation(firstId,
                action("reverse-lifo-first", "reverse first reconciliation through service"), OPERATOR_ID);
        assertEquals("REVERSED", reconciliationService.getReconciliation(firstId).getStatus());
        assertMoney("8.0000", virtualBalance(scenario));
        assertMoney("1.0000", cancelledQuantity(scenario.inputItemId));
        assertMoney("0.5000", cancelledQuantity(scenario.outputItemId));

        Long laterId = createExactReconciliation(scenario, "lifo-later");
        reconciliationService.confirmReconciliation(laterId,
                action("confirm-lifo-later", "confirm later reconciliation"), OPERATOR_ID);
        assertThrows(ServiceException.class, () -> reconciliationService.reverseReconciliation(firstId,
                action("reverse-lifo-old", "older reconciliation must not reverse first"), OPERATOR_ID));
        assertEquals("REVERSED", reconciliationService.getReconciliation(firstId).getStatus());
        assertEquals("CONFIRMED", reconciliationService.getReconciliation(laterId).getStatus());
        assertEquals(0, commandCount("reverse-lifo-old", "REVERSE_RECONCILIATION"));
        assertEquals(3, count("project_cost_ledger", "source_id=? AND reverse_flag=1", firstId));

        reconciliationService.reverseReconciliation(laterId,
                action("reverse-lifo-later", "reverse latest reconciliation first"), OPERATOR_ID);

        ProjectOutsourcingReconciliationDO reversed = reconciliationService.getReconciliation(laterId);
        assertEquals("REVERSED", reversed.getStatus());
        assertNull(reversed.getActiveSlot());
        assertMoney("8.0000", virtualBalance(scenario));
        assertMoney("1.0000", cancelledQuantity(scenario.inputItemId));
        assertMoney("0.5000", cancelledQuantity(scenario.outputItemId));
        assertEquals("PARTIALLY_RECEIVED", orderStatus(scenario.orderId));
        assertEquals(4, reconciliationStockLedgerCount(laterId));
        assertEquals(2, exactStockReverseLinkCount(laterId));
        assertMoney("0.0000", reconciliationStockQuantitySum(laterId));
        assertEquals(6, count("project_cost_ledger", "source_id=?", laterId));
        assertEquals(3, exactCostReverseLinkCount(laterId));
        assertMoney("-60.00", reverseCost(laterId, "outsourcing_service"));
        assertMoney("-40.00", reverseCost(laterId, "outsourcing_loss"));
        assertMoney("5.00", reverseCost(laterId, "outsourcing_adjustment"));

        Long replacementId = reconciliationService.createReconciliation(
                request(scenario, "RC-after-reverse", "create-after-reverse",
                        losses(loss(scenario, "8.0000", "COMPANY")), "0.00"), OPERATOR_ID);
        assertNotNull(reconciliationService.getReconciliation(replacementId));
        assertEquals(1, count("project_outsourcing_reconciliation",
                "order_id=? AND active_slot=1 AND deleted=0", scenario.orderId));
    }

    @Test
    void receiptReverse_afterReconciliationReverseStillFailsWhenProducedStockWasConsumed() {
        Scenario scenario = exactScenario("receipt-stock-guard");
        Long reconciliationId = createExactReconciliation(scenario, "stock-guard");
        reconciliationService.confirmReconciliation(reconciliationId,
                action("confirm-stock-guard", "confirm before complete reverse"), OPERATOR_ID);
        reconciliationService.reverseReconciliation(reconciliationId,
                action("reverse-stock-guard-recon", "release receipt reverse order"), OPERATOR_ID);
        consumeProducedStock(scenario);

        assertThrows(ServiceException.class, () -> receiptService.reverseReceipt(scenario.receiptId,
                action("reverse-consumed-receipt", "produced stock was consumed"), OPERATOR_ID));

        assertEquals("CONFIRMED", receiptStatus(scenario.receiptId));
        assertMoney("8.0000", virtualBalance(scenario));
        assertMoney("0.0000", physicalOutputBalance(scenario));
        assertEquals(0, receiptReverseLedgerCount(scenario.receiptId));
        assertEquals(0, commandCount("reverse-consumed-receipt", "REVERSE_RECEIPT"));
        assertEquals(0, operationLogCount(scenario.receiptId, "outsourcing_receipt_reverse"));
        assertEquals("PARTIALLY_RECEIVED", orderStatus(scenario.orderId));
    }

    @Test
    void reconciliation_isInvisibleAndUnactionableAcrossTenants() {
        Scenario tenantA = seedOrder("tenant-a", "PARTIALLY_RECEIVED");
        String sharedNo = "RC-" + token("shared-no");
        Long tenantAId = reconciliationService.createReconciliation(
                request(tenantA, sharedNo, "create-tenant-a",
                        losses(loss(tenantA, "1.0000", "COMPANY")), "0.00"), OPERATOR_ID);

        TenantContextHolder.setTenantId(TENANT_ID + 1);
        try {
            assertNull(reconciliationService.getReconciliation(tenantAId));
            assertEquals(0, reconciliationService.getReconciliationLosses(tenantAId).size());
            assertEquals(0, reconciliationService.getReconciliationCharges(tenantAId).size());
            assertThrows(ServiceException.class, () -> reconciliationService.confirmReconciliation(
                    tenantAId, action("cross-confirm", "cross tenant confirm"), OPERATOR_ID));
            assertThrows(ServiceException.class, () -> reconciliationService.reverseReconciliation(
                    tenantAId, action("cross-reverse", "cross tenant reverse"), OPERATOR_ID));
            assertThrows(ServiceException.class, () -> reconciliationService.deleteReconciliation(
                    tenantAId, action("cross-delete", "cross tenant delete"), OPERATOR_ID));
            assertNoCrossTenantSideEffects(tenantAId);
            Scenario tenantB = seedOrder("tenant-b", "PARTIALLY_RECEIVED");
            Long tenantBId = reconciliationService.createReconciliation(
                    request(tenantB, sharedNo, "create-tenant-b",
                            losses(loss(tenantB, "1.0000", "COMPANY")), "0.00"), OPERATOR_ID);
            assertNotNull(reconciliationService.getReconciliation(tenantBId));
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }

        assertEquals("DRAFT", reconciliationService.getReconciliation(tenantAId).getStatus());
        assertEquals(0, reconciliationStockLedgerCount(tenantAId));
    }

    private void assertInputMismatchRollsBack(String name, String lossQuantity, String confirmRequestId) {
        Scenario scenario = seedOrder(name, "PARTIALLY_RECEIVED");
        addConfirmedIssue(scenario, "10.0000", "10.00");
        addConfirmedReceipt(scenario, "4.0000", "2.0000");
        setVirtualBalance(scenario, "6.0000");
        Long reconciliationId = reconciliationService.createReconciliation(
                request(scenario, "RC-" + token(name), "create-" + name,
                        losses(loss(scenario, lossQuantity, "COMPANY")), "0.00"), OPERATOR_ID);

        assertThrows(ServiceException.class, () -> reconciliationService.confirmReconciliation(
                reconciliationId, action(confirmRequestId, "input equality must be exact"), OPERATOR_ID));

        assertConfirmRollback(scenario, reconciliationId, confirmRequestId, "6.0000", "0.00");
    }

    private Scenario exactScenario(String name) {
        Scenario scenario = seedOrder(name, "PARTIALLY_RECEIVED");
        addConfirmedIssue(scenario, "10.0000", "10.00");
        addConfirmedReceipt(scenario, "2.0000", "2.0000");
        setVirtualBalance(scenario, "8.0000");
        return scenario;
    }

    private Long createExactReconciliation(Scenario scenario, String value) {
        return reconciliationService.createReconciliation(
                request(scenario, "RC-" + token(value), "create-" + value,
                        losses(loss(scenario, "4.0000", "COMPANY"),
                                loss(scenario, "4.0000", "VENDOR")), "-5.00"), OPERATOR_ID);
    }

    private Scenario seedOrder(String name, String status) {
        String token = token(name);
        Long tenantId = tenantId();
        Scenario value = new Scenario();
        value.projectId = nextId();
        value.orderId = nextId();
        value.vendorId = nextId();
        value.inputMaterialId = nextId();
        value.outputMaterialId = nextId();
        value.inputItemId = nextId();
        value.outputItemId = nextId();
        value.virtualWarehouse = "outsourcing:" + value.vendorId;
        value.expectedOrderStatus = status;
        value.expectedInputCancelledQuantity = BigDecimal.ZERO;
        value.expectedOutputCancelledQuantity = BigDecimal.ZERO;
        jdbc().update("INSERT INTO project_material "
                        + "(id, material_code, material_name, unit, reference_price, status, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?)",
                value.inputMaterialId, "IN-" + token, "Input " + token, "piece",
                new BigDecimal("10.00"), 0, tenantId);
        jdbc().update("INSERT INTO project_material "
                        + "(id, material_code, material_name, unit, reference_price, status, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?)",
                value.outputMaterialId, "OUT-" + token, "Output " + token, "piece",
                BigDecimal.ZERO, 0, tenantId);
        jdbc().update("INSERT INTO project_outsourcing_order "
                        + "(id, order_no, project_id, plan_approval_id, vendor_id, vendor_code_snapshot, "
                        + "vendor_name_snapshot, order_type, currency, status, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                value.orderId, "O-" + token, value.projectId, nextId(), value.vendorId,
                "V-" + token, "Vendor " + token, "PROCESSING", "CNY", status, tenantId);
        insertOrderItem(value.inputItemId, value.orderId, "INPUT", value.inputMaterialId,
                "IN-" + token, "13.0000", "FIXED", "1.0000", "0.00", tenantId);
        insertOrderItem(value.outputItemId, value.orderId, "OUTPUT", value.outputMaterialId,
                "OUT-" + token, "3.0000", "PROCESSED_OUTPUT", "3.0000", "33.90", tenantId);
        return value;
    }

    private void insertOrderItem(Long id, Long orderId, String role, Long materialId, String materialCode,
            String planned, String settlementBasis, String settlementQuantity, String unitPrice, Long tenantId) {
        jdbc().update("INSERT INTO project_outsourcing_order_item "
                        + "(id, order_id, item_role, material_id, material_code_snapshot, material_name_snapshot, "
                        + "unit_snapshot, planned_quantity, cancelled_quantity, settlement_basis, "
                        + "settlement_quantity, tax_included_unit_price, tax_rate, tenant_id) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                id, orderId, role, materialId, materialCode, materialCode, "piece",
                new BigDecimal(planned), BigDecimal.ZERO, settlementBasis, new BigDecimal(settlementQuantity),
                new BigDecimal(unitPrice), new BigDecimal("13.0000"), tenantId);
    }

    private void addConfirmedIssue(Scenario value, String quantity, String unitCost) {
        Long tenantId = tenantId();
        value.issueId = nextId();
        value.issueItemId = nextId();
        value.issueSourceLedgerId = nextId();
        value.issueTargetLedgerId = nextId();
        jdbc().update("INSERT INTO project_outsourcing_issue "
                        + "(id, issue_no, order_id, project_id, status, request_id, confirmed_by, confirmed_at, "
                        + "tenant_id) VALUES (?,?,?,?,?,?,?,?,?)",
                value.issueId, "I-" + token("issue"), value.orderId, value.projectId, "CONFIRMED",
                token("issue-confirm"), OPERATOR_ID, LocalDateTime.of(2026, 7, 28, 8, 0), tenantId);
        jdbc().update("INSERT INTO project_outsourcing_issue_item "
                        + "(id, issue_id, order_item_id, material_id, material_code_snapshot, "
                        + "material_name_snapshot, unit_snapshot, quantity, inventory_unit_cost, "
                        + "source_warehouse_code, target_warehouse_code, target_warehouse_name, "
                        + "source_stock_ledger_id, target_stock_ledger_id, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                value.issueItemId, value.issueId, value.inputItemId, value.inputMaterialId,
                "IN-" + value.inputMaterialId, "Input", "piece", new BigDecimal(quantity),
                new BigDecimal(unitCost), "MAIN", value.virtualWarehouse, "Virtual vendor",
                value.issueSourceLedgerId, value.issueTargetLedgerId, tenantId);
        insertIssueStockFacts(value, quantity, unitCost, tenantId);
    }

    private void insertIssueStockFacts(Scenario value, String quantity, String unitCost, Long tenantId) {
        BigDecimal issuedQuantity = new BigDecimal(quantity);
        BigDecimal price = new BigDecimal(unitCost);
        BigDecimal amount = issuedQuantity.multiply(price).setScale(2);
        jdbc().update("INSERT INTO project_stock_ledger "
                        + "(id, material_id, project_id, biz_type, biz_no, biz_id, biz_item_id, direction, "
                        + "warehouse_code, warehouse_name, change_qty, before_qty, after_qty, unit_price, amount, "
                        + "idempotency_key, reverse_flag, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                value.issueSourceLedgerId, value.inputMaterialId, value.projectId, "OUTSOURCING_ISSUE",
                "issue-fixture", value.issueId, value.issueItemId, "out", "MAIN", "Main warehouse",
                issuedQuantity.negate(), issuedQuantity, BigDecimal.ZERO, price, amount,
                "OSI:" + value.issueId + ":" + value.issueItemId + ":SRC:P", false, tenantId);
        jdbc().update("INSERT INTO project_stock_ledger "
                        + "(id, material_id, project_id, biz_type, biz_no, biz_id, biz_item_id, direction, "
                        + "warehouse_code, warehouse_name, change_qty, before_qty, after_qty, unit_price, amount, "
                        + "idempotency_key, reverse_flag, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                value.issueTargetLedgerId, value.inputMaterialId, value.projectId, "OUTSOURCING_ISSUE",
                "issue-fixture", value.issueId, value.issueItemId, "in", value.virtualWarehouse,
                "Virtual vendor", issuedQuantity, BigDecimal.ZERO, issuedQuantity, price, amount,
                "OSI:" + value.issueId + ":" + value.issueItemId + ":TGT:P", false, tenantId);
        jdbc().update("INSERT INTO project_stock_balance "
                        + "(id, material_id, project_id, warehouse_code, warehouse_name, current_qty, "
                        + "available_qty, locked_qty, unit, version, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                nextId(), value.inputMaterialId, value.projectId, "MAIN", "Main warehouse",
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "piece", 0, tenantId);
        jdbc().update("INSERT INTO project_stock_balance "
                        + "(id, material_id, project_id, warehouse_code, warehouse_name, current_qty, "
                        + "available_qty, locked_qty, unit, version, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                nextId(), value.inputMaterialId, value.projectId, value.virtualWarehouse, "Virtual vendor",
                issuedQuantity, issuedQuantity, BigDecimal.ZERO, "piece", 0, tenantId);
    }

    private void addConfirmedReceipt(Scenario value, String allocatedInput, String outputQuantity) {
        Long tenantId = tenantId();
        value.receiptId = nextId();
        value.outputReceiptItemId = nextId();
        value.inputReceiptItemId = nextId();
        value.receiptAllocationId = nextId();
        value.receiptInputLedgerId = nextId();
        value.receiptOutputLedgerId = nextId();
        jdbc().update("INSERT INTO project_outsourcing_receipt "
                        + "(id, receipt_no, order_id, project_id, status, request_id, confirmed_by, confirmed_at, "
                        + "tenant_id) VALUES (?,?,?,?,?,?,?,?,?)",
                value.receiptId, "R-" + token("receipt"), value.orderId, value.projectId, "CONFIRMED",
                token("receipt-confirm"), OPERATOR_ID, LocalDateTime.of(2026, 7, 28, 9, 0), tenantId);
        jdbc().update("INSERT INTO project_outsourcing_receipt_item "
                        + "(id, receipt_id, order_item_id, item_type, material_id, material_code_snapshot, "
                        + "material_name_snapshot, unit_snapshot, quantity, target_warehouse_code, "
                        + "target_warehouse_name, target_stock_ledger_id, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                value.outputReceiptItemId, value.receiptId, value.outputItemId, "PROCESSED_OUTPUT",
                value.outputMaterialId, "OUT-" + value.outputMaterialId, "Output", "piece",
                new BigDecimal(outputQuantity), PHYSICAL_WAREHOUSE, "Main warehouse",
                value.receiptOutputLedgerId, tenantId);
        jdbc().update("INSERT INTO project_outsourcing_receipt_item "
                        + "(id, receipt_id, order_item_id, item_type, material_id, material_code_snapshot, "
                        + "material_name_snapshot, unit_snapshot, quantity, source_warehouse_code, "
                        + "source_warehouse_name, source_stock_ledger_id, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                value.inputReceiptItemId, value.receiptId, value.inputItemId, "INPUT_CONSUMPTION",
                value.inputMaterialId, "IN-" + value.inputMaterialId, "Input", "piece",
                new BigDecimal(allocatedInput), value.virtualWarehouse, "Virtual vendor",
                value.receiptInputLedgerId, tenantId);
        jdbc().update("INSERT INTO project_outsourcing_virtual_outflow_allocation "
                        + "(id, outflow_type, outflow_id, outflow_item_id, source_issue_item_id, "
                        + "source_stock_ledger_id, quantity, unit_cost, amount, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?)",
                value.receiptAllocationId, "OUTSOURCING_RECEIPT", value.receiptId, value.inputReceiptItemId,
                value.issueItemId,
                value.issueTargetLedgerId, new BigDecimal(allocatedInput), new BigDecimal("10.00"),
                new BigDecimal(allocatedInput).multiply(new BigDecimal("10.00")), tenantId);
        jdbc().update("INSERT INTO project_outsourcing_receipt_consumption_mapping "
                        + "(id, receipt_id, output_receipt_item_id, sort_no, source_issue_item_id, quantity, "
                        + "tenant_id) VALUES (?,?,?,?,?,?,?)",
                nextId(), value.receiptId, value.outputReceiptItemId, 0, value.issueItemId,
                new BigDecimal(allocatedInput), tenantId);
        insertReceiptStockAndCostFacts(value, allocatedInput, outputQuantity, tenantId);
    }

    private void insertReceiptStockAndCostFacts(Scenario value, String allocatedInput, String outputQuantity,
                                                Long tenantId) {
        BigDecimal inputQuantity = new BigDecimal(allocatedInput);
        BigDecimal outputQuantityValue = new BigDecimal(outputQuantity);
        BigDecimal inputCost = inputQuantity.multiply(new BigDecimal("10.00")).setScale(2);
        BigDecimal serviceGross = outputQuantityValue.multiply(new BigDecimal("33.90")).setScale(2);
        BigDecimal serviceNet = serviceGross.divide(new BigDecimal("1.13"), 2, java.math.RoundingMode.HALF_UP);
        BigDecimal serviceTax = serviceGross.subtract(serviceNet);
        BigDecimal outputAmount = inputCost.add(serviceGross);
        BigDecimal outputUnitCost = outputAmount.divide(outputQuantityValue, 2,
                java.math.RoundingMode.HALF_UP);
        BigDecimal virtualBefore = virtualBalance(value);
        jdbc().update("INSERT INTO project_stock_ledger "
                        + "(id, material_id, project_id, biz_type, biz_no, biz_id, biz_item_id, direction, warehouse_code, "
                        + "warehouse_name, change_qty, before_qty, after_qty, unit_price, amount, "
                        + "idempotency_key, reverse_flag, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                value.receiptInputLedgerId, value.inputMaterialId, value.projectId, "OUTSOURCING_RECEIPT",
                "receipt-fixture", value.receiptId, value.inputReceiptItemId, "out", value.virtualWarehouse,
                "Virtual vendor", inputQuantity.negate(), virtualBefore, virtualBefore.subtract(inputQuantity),
                new BigDecimal("10.00"), inputCost,
                receiptPostingKey(value.receiptId, value.inputReceiptItemId, "SRC", false), false, tenantId);
        jdbc().update("INSERT INTO project_stock_ledger "
                        + "(id, material_id, project_id, biz_type, biz_no, biz_id, biz_item_id, direction, warehouse_code, "
                        + "warehouse_name, change_qty, before_qty, after_qty, unit_price, amount, "
                        + "idempotency_key, reverse_flag, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                value.receiptOutputLedgerId, value.outputMaterialId, value.projectId, "OUTSOURCING_RECEIPT",
                "receipt-fixture", value.receiptId, value.outputReceiptItemId, "in", PHYSICAL_WAREHOUSE,
                "Main warehouse", outputQuantityValue, BigDecimal.ZERO, outputQuantityValue, outputUnitCost,
                outputAmount,
                receiptPostingKey(value.receiptId, value.outputReceiptItemId, "TGT", false), false, tenantId);
        jdbc().update("INSERT INTO project_outsourcing_output_cost_allocation "
                        + "(id, output_receipt_item_id, consumption_allocation_id, allocated_input_quantity, "
                        + "allocated_input_cost, output_quantity, service_gross_amount, service_net_amount, "
                        + "service_tax_amount, output_unit_cost, rounding_remainder, tenant_id) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                nextId(), value.outputReceiptItemId, value.receiptAllocationId, inputQuantity,
                inputCost, outputQuantityValue, serviceGross, serviceNet, serviceTax,
                outputUnitCost, BigDecimal.ZERO, tenantId);
        int updated = jdbc().update("UPDATE project_stock_balance SET current_qty=current_qty-?, available_qty=available_qty-? "
                        + "WHERE material_id=? AND project_id=? AND warehouse_code=? AND tenant_id=? AND deleted=0",
                inputQuantity, inputQuantity, value.inputMaterialId, value.projectId, value.virtualWarehouse, tenantId);
        assertEquals(1, updated);
        jdbc().update("INSERT INTO project_stock_balance "
                        + "(id, material_id, project_id, warehouse_code, warehouse_name, current_qty, "
                        + "available_qty, locked_qty, unit, version, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                nextId(), value.outputMaterialId, value.projectId, PHYSICAL_WAREHOUSE, "Main warehouse",
                outputQuantityValue, outputQuantityValue, BigDecimal.ZERO, "piece", 0, tenantId);
    }

    private void setVirtualBalance(Scenario value, String quantity) {
        int rows = jdbc().update("UPDATE project_stock_balance SET current_qty=?, available_qty=? "
                        + "WHERE material_id=? AND project_id=? AND warehouse_code=? AND tenant_id=? AND deleted=0",
                new BigDecimal(quantity), new BigDecimal(quantity), value.inputMaterialId,
                value.projectId, value.virtualWarehouse, tenantId());
        if (rows == 0) {
            jdbc().update("INSERT INTO project_stock_balance "
                            + "(id, material_id, project_id, warehouse_code, warehouse_name, current_qty, "
                            + "available_qty, locked_qty, unit, version, tenant_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    nextId(), value.inputMaterialId, value.projectId, value.virtualWarehouse, "Virtual vendor",
                    new BigDecimal(quantity), new BigDecimal(quantity), BigDecimal.ZERO, "piece", 0, tenantId());
        }
    }

    private void setCancelledQuantities(Scenario value, String input, String output) {
        jdbc().update("UPDATE project_outsourcing_order_item SET cancelled_quantity=? "
                        + "WHERE id=? AND tenant_id=?",
                new BigDecimal(input), value.inputItemId, tenantId());
        jdbc().update("UPDATE project_outsourcing_order_item SET cancelled_quantity=? "
                        + "WHERE id=? AND tenant_id=?",
                new BigDecimal(output), value.outputItemId, tenantId());
        value.expectedInputCancelledQuantity = new BigDecimal(input);
        value.expectedOutputCancelledQuantity = new BigDecimal(output);
    }

    private void consumeProducedStock(Scenario scenario) {
        stockPostingService.postBatch(ProjectStockBatchPostReqDTO.builder()
                .requestId("consume-" + token("output")).action("POST")
                .bizType("OUTSOURCING_TEST_CONSUMPTION").bizId(nextId())
                .mutations(Collections.singletonList(ProjectStockMutationDTO.builder()
                        .materialId(scenario.outputMaterialId).projectId(scenario.projectId)
                        .warehouseCode(PHYSICAL_WAREHOUSE).warehouseName("Main warehouse")
                        .direction("OUT").quantity(new BigDecimal("2.0000")).unit("piece")
                        .unitPrice(new BigDecimal("43.90")).amount(new BigDecimal("87.80"))
                        .idempotencyKey("consume-output-" + token("ledger"))
                        .existingScopeRequired(true).build())).build());
    }

    private ProjectOutsourcingReconciliationCreateDTO request(Scenario value, String number, String requestId,
            List<ProjectOutsourcingReconciliationLossDTO> losses, String adjustment) {
        return ProjectOutsourcingReconciliationCreateDTO.builder().reconciliationNo(number)
                .orderId(value.orderId).requestId(requestId).remark("reconciliation " + number)
                .losses(losses).adjustmentAmount(new BigDecimal(adjustment))
                .adjustmentReason(new BigDecimal(adjustment).signum() == 0 ? null : "adjustment reason").build();
    }

    private ProjectOutsourcingReconciliationLossDTO loss(Scenario value, String quantity,
                                                         String responsibility) {
        return ProjectOutsourcingReconciliationLossDTO.builder().orderItemId(value.inputItemId)
                .quantity(new BigDecimal(quantity)).responsibility(responsibility)
                .reason(responsibility.toLowerCase() + " loss").build();
    }

    private List<ProjectOutsourcingReconciliationLossDTO> losses(
            ProjectOutsourcingReconciliationLossDTO... values) {
        return Arrays.asList(values);
    }

    private ProjectOutsourcingActionDTO action(String requestId, String reason) {
        ProjectOutsourcingActionDTO value = new ProjectOutsourcingActionDTO();
        value.setRequestId(requestId);
        value.setReason(reason);
        return value;
    }

    private void assertConfirmRollback(Scenario scenario, Long reconciliationId,
                                       String requestId, String expectedVirtualBalance,
                                       String expectedAdjustment) {
        ProjectOutsourcingReconciliationDO draft = reconciliationService.getReconciliation(reconciliationId);
        assertEquals("DRAFT", draft.getStatus());
        assertMoney("0.00", draft.getServiceGrossAmount());
        assertMoney("0.00", draft.getServiceNetAmount());
        assertMoney("0.00", draft.getServiceTaxAmount());
        assertMoney("0.00", draft.getCompanyLossCost());
        assertMoney("0.00", draft.getVendorLossDeduction());
        assertMoney(expectedAdjustment, draft.getAdjustmentAmount());
        assertMoney("0.00", draft.getPayableAmount());
        for (ProjectOutsourcingReconciliationLossDO loss
                : reconciliationService.getReconciliationLosses(reconciliationId)) {
            assertMoney("0.00", loss.getUnitCost());
            assertMoney("0.00", loss.getAmount());
        }
        List<ProjectOutsourcingReconciliationChargeDO> draftCharges =
                reconciliationService.getReconciliationCharges(reconciliationId);
        if (new BigDecimal(expectedAdjustment).signum() == 0) {
            assertEquals(0, draftCharges.size());
        } else {
            assertEquals(1, draftCharges.size());
            ProjectOutsourcingReconciliationChargeDO charge = draftCharges.get(0);
            assertEquals("OTHER_ADJUSTMENT", charge.getChargeType());
            assertMoney(expectedAdjustment, charge.getGrossAmount());
            assertMoney(expectedAdjustment, charge.getNetAmount());
            assertMoney("0.00", charge.getTaxAmount());
            assertEquals("adjustment reason", charge.getRemark());
        }
        assertMoney(expectedVirtualBalance, virtualBalance(scenario));
        assertEquals(scenario.expectedOrderStatus, orderStatus(scenario.orderId));
        assertMoney(scenario.expectedInputCancelledQuantity, cancelledQuantity(scenario.inputItemId));
        assertMoney(scenario.expectedOutputCancelledQuantity, cancelledQuantity(scenario.outputItemId));
        assertEquals(0, reconciliationStockLedgerCount(reconciliationId));
        assertEquals(0, count("project_cost_ledger", "source_id=?", reconciliationId));
        assertEquals(0, count("project_outsourcing_reconciliation_cancel_snapshot",
                "reconciliation_id=? AND deleted=0", reconciliationId));
        assertEquals(0, count("project_outsourcing_virtual_outflow_allocation",
                "outflow_type='OUTSOURCING_RECONCILIATION' AND outflow_id=? AND deleted=0", reconciliationId));
        assertEquals(0, commandCount(requestId, "CONFIRM_RECONCILIATION"));
        assertEquals(0, operationLogCount(reconciliationId, "outsourcing_reconciliation_confirm"));
    }

    private void assertFixedCharge(Long reconciliationId, Scenario scenario) {
        ProjectOutsourcingReconciliationChargeDO charge = serviceCharge(reconciliationId, scenario.inputItemId);
        assertEquals("FIXED", charge.getSettlementBasis());
        assertMoney("1.0000", charge.getQuantity());
        assertMoney("0.00", charge.getGrossAmount());
        assertMoney("0.00", charge.getNetAmount());
        assertMoney("0.00", charge.getTaxAmount());
    }

    private void assertProcessedOutputCharge(Long reconciliationId, Scenario scenario) {
        ProjectOutsourcingReconciliationChargeDO charge = serviceCharge(reconciliationId, scenario.outputItemId);
        assertEquals("PROCESSED_OUTPUT", charge.getSettlementBasis());
        assertMoney("33.90", charge.getTaxIncludedUnitPrice());
        assertMoney("13.0000", charge.getTaxRate());
        BigDecimal receiptQuantity = jdbc().queryForObject(
                "SELECT quantity FROM project_outsourcing_receipt_item WHERE tenant_id=? AND id=? AND deleted=0",
                BigDecimal.class, tenantId(), scenario.outputReceiptItemId);
        BigDecimal allocatedOutputQuantity = outputCostAggregate(scenario.outputReceiptItemId,
                "MAX(output_quantity)");
        assertEquals(1, count("project_outsourcing_output_cost_allocation",
                "output_receipt_item_id=? AND deleted=0", scenario.outputReceiptItemId));
        assertMoney("2.0000", outputCostAggregate(scenario.outputReceiptItemId,
                "SUM(allocated_input_quantity)"));
        assertMoney("20.00", outputCostAggregate(scenario.outputReceiptItemId,
                "SUM(allocated_input_cost)"));
        assertMoney("43.90", outputCostAggregate(scenario.outputReceiptItemId,
                "MAX(output_unit_cost)"));
        assertMoney(receiptQuantity, allocatedOutputQuantity);
        assertMoney(receiptQuantity, charge.getQuantity());
        assertMoney(outputCostAggregate(scenario.outputReceiptItemId, "SUM(service_gross_amount)"),
                charge.getGrossAmount());
        assertMoney(outputCostAggregate(scenario.outputReceiptItemId, "SUM(service_net_amount)"),
                charge.getNetAmount());
        assertMoney(outputCostAggregate(scenario.outputReceiptItemId, "SUM(service_tax_amount)"),
                charge.getTaxAmount());
    }

    private void assertFixtureReferencesAndBalances(Scenario scenario) {
        assertEquals(2, count("project_stock_ledger", "biz_type='OUTSOURCING_ISSUE' AND biz_id=?",
                scenario.issueId));
        assertEquals(2, count("project_stock_ledger", "biz_type='OUTSOURCING_RECEIPT' AND biz_id=?",
                scenario.receiptId));
        assertEquals(2, count("project_stock_ledger",
                "biz_type='OUTSOURCING_ISSUE' AND biz_id=? AND after_qty-before_qty=change_qty",
                scenario.issueId));
        assertEquals(2, count("project_stock_ledger",
                "biz_type='OUTSOURCING_RECEIPT' AND biz_id=? AND after_qty-before_qty=change_qty",
                scenario.receiptId));
        assertEquals(1, count("project_stock_ledger", "id=?", scenario.issueSourceLedgerId));
        assertEquals(1, count("project_stock_ledger", "id=?", scenario.issueTargetLedgerId));
        assertEquals(1, count("project_stock_ledger", "id=?", scenario.receiptInputLedgerId));
        assertEquals(1, count("project_stock_ledger", "id=?", scenario.receiptOutputLedgerId));
        assertEquals(1, count("project_outsourcing_virtual_outflow_allocation",
                "id=? AND source_stock_ledger_id=? AND deleted=0",
                scenario.receiptAllocationId, scenario.issueTargetLedgerId));
        assertEquals(1, count("project_outsourcing_output_cost_allocation",
                "output_receipt_item_id=? AND consumption_allocation_id=? AND deleted=0",
                scenario.outputReceiptItemId, scenario.receiptAllocationId));
        assertMoney("8.0000", virtualBalance(scenario));
        assertMoney("2.0000", physicalOutputBalance(scenario));
    }

    private void assertVendorDeductionLinks(Long reconciliationId,
                                            List<ProjectOutsourcingReconciliationLossDO> losses) {
        List<ProjectOutsourcingReconciliationChargeDO> charges =
                reconciliationService.getReconciliationCharges(reconciliationId);
        Set<Long> linkedLossIds = new HashSet<>();
        int vendorLossCount = 0;
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            if (!"VENDOR".equals(loss.getResponsibility())) {
                continue;
            }
            vendorLossCount++;
            int matches = 0;
            for (ProjectOutsourcingReconciliationChargeDO charge : charges) {
                if ("LOSS_DEDUCTION".equals(charge.getChargeType())
                        && loss.getId().equals(charge.getLossId())) {
                    matches++;
                    assertMoney(loss.getAmount(), charge.getGrossAmount());
                    assertMoney(loss.getAmount(), charge.getNetAmount());
                    assertMoney("0.00", charge.getTaxAmount());
                    linkedLossIds.add(charge.getLossId());
                }
            }
            assertEquals(1, matches);
        }
        int deductionCount = 0;
        for (ProjectOutsourcingReconciliationChargeDO charge : charges) {
            if ("LOSS_DEDUCTION".equals(charge.getChargeType())) {
                deductionCount++;
                assertNotNull(charge.getLossId());
            }
        }
        assertEquals(vendorLossCount, deductionCount);
        assertEquals(deductionCount, linkedLossIds.size());
    }

    private void assertChargeHeaderSums(Long reconciliationId,
                                        ProjectOutsourcingReconciliationDO header) {
        List<ProjectOutsourcingReconciliationChargeDO> charges =
                reconciliationService.getReconciliationCharges(reconciliationId);
        assertMoney(header.getServiceGrossAmount(), sumCharge(charges, "SERVICE_FEE", "gross"));
        assertMoney(header.getServiceNetAmount(), sumCharge(charges, "SERVICE_FEE", "net"));
        assertMoney(header.getServiceTaxAmount(), sumCharge(charges, "SERVICE_FEE", "tax"));
        assertMoney(header.getVendorLossDeduction(), sumCharge(charges, "LOSS_DEDUCTION", "gross"));
        assertMoney(header.getVendorLossDeduction(), sumCharge(charges, "LOSS_DEDUCTION", "net"));
        assertMoney("0.00", sumCharge(charges, "LOSS_DEDUCTION", "tax"));
        assertMoney(header.getAdjustmentAmount(), sumCharge(charges, "OTHER_ADJUSTMENT", "gross"));
        assertMoney(header.getAdjustmentAmount(), sumCharge(charges, "OTHER_ADJUSTMENT", "net"));
        assertMoney("0.00", sumCharge(charges, "OTHER_ADJUSTMENT", "tax"));
        assertMoney(header.getPayableAmount(), header.getServiceGrossAmount()
                .subtract(header.getVendorLossDeduction()).add(header.getAdjustmentAmount()));
    }

    private BigDecimal sumCharge(List<ProjectOutsourcingReconciliationChargeDO> charges,
                                 String type, String amountKind) {
        BigDecimal sum = BigDecimal.ZERO;
        for (ProjectOutsourcingReconciliationChargeDO charge : charges) {
            if (!type.equals(charge.getChargeType())) {
                continue;
            }
            if ("gross".equals(amountKind)) {
                sum = sum.add(charge.getGrossAmount());
            } else if ("net".equals(amountKind)) {
                sum = sum.add(charge.getNetAmount());
            } else {
                sum = sum.add(charge.getTaxAmount());
            }
        }
        return sum;
    }

    private ProjectOutsourcingReconciliationChargeDO serviceCharge(Long reconciliationId, Long orderItemId) {
        return reconciliationService.getReconciliationCharges(reconciliationId).stream()
                .filter(value -> "SERVICE_FEE".equals(value.getChargeType()))
                .filter(value -> orderItemId.equals(value.getOrderItemId()))
                .findFirst().orElseThrow(() -> new AssertionError("missing service charge " + orderItemId));
    }

    private BigDecimal outputCostAggregate(Long outputReceiptItemId, String expression) {
        return jdbc().queryForObject("SELECT " + expression
                        + " FROM project_outsourcing_output_cost_allocation "
                        + "WHERE tenant_id=? AND output_receipt_item_id=? AND deleted=0",
                BigDecimal.class, tenantId(), outputReceiptItemId);
    }

    private void assertNoCrossTenantSideEffects(Long foreignReconciliationId) {
        assertEquals(0, commandCount("cross-confirm", "CONFIRM_RECONCILIATION"));
        assertEquals(0, commandCount("cross-reverse", "REVERSE_RECONCILIATION"));
        assertEquals(0, commandCount("cross-delete", "DELETE_RECONCILIATION"));
        assertEquals(0, count("project_outsourcing_command_dedup", "business_id=?", foreignReconciliationId));
        assertEquals(0, count("project_operation_log", "biz_id=? AND deleted=0", foreignReconciliationId));
        assertEquals(0, count("project_cost_ledger", "source_id=?", foreignReconciliationId));
        assertEquals(0, reconciliationStockLedgerCount(foreignReconciliationId));
        assertEquals(0, count("project_outsourcing_reconciliation_cancel_snapshot",
                "reconciliation_id=? AND deleted=0", foreignReconciliationId));
    }

    private void assertCharge(Long reconciliationId, String type, String gross, String net, String tax) {
        ProjectOutsourcingReconciliationChargeDO row = reconciliationService
                .getReconciliationCharges(reconciliationId).stream()
                .filter(value -> type.equals(value.getChargeType()))
                .filter(value -> new BigDecimal(gross).compareTo(value.getGrossAmount()) == 0)
                .findFirst().orElseThrow(() -> new AssertionError("missing charge " + type + "/" + gross));
        assertMoney(net, row.getNetAmount());
        assertMoney(tax, row.getTaxAmount());
    }

    private ProjectOutsourcingReconciliationLossDO onlyLoss(Long reconciliationId) {
        List<ProjectOutsourcingReconciliationLossDO> rows =
                reconciliationService.getReconciliationLosses(reconciliationId);
        assertEquals(1, rows.size());
        return rows.get(0);
    }

    private ProjectOutsourcingReconciliationChargeDO onlyCharge(Long reconciliationId) {
        List<ProjectOutsourcingReconciliationChargeDO> rows =
                reconciliationService.getReconciliationCharges(reconciliationId);
        assertEquals(1, rows.size());
        return rows.get(0);
    }

    private int count(String table, String predicate, Object... args) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id=? AND " + predicate,
                Integer.class, prependTenant(args));
    }

    private Object[] prependTenant(Object[] args) {
        Object[] values = new Object[args.length + 1];
        values[0] = tenantId();
        System.arraycopy(args, 0, values, 1, args.length);
        return values;
    }

    private int commandCount(String requestId, String action) {
        return count("project_outsourcing_command_dedup", "request_id=? AND action=?", requestId, action);
    }

    private int operationLogCount(Long bizId, String actionType) {
        return count("project_operation_log", "biz_id=? AND action_type=? AND deleted=0", bizId, actionType);
    }

    private int reconciliationStockLedgerCount(Long reconciliationId) {
        return count("project_stock_ledger", "biz_type='OUTSOURCING_RECONCILIATION' AND biz_id=?",
                reconciliationId);
    }

    private int receiptReverseLedgerCount(Long receiptId) {
        return count("project_stock_ledger",
                "biz_type='OUTSOURCING_RECEIPT' AND biz_id=? AND reverse_flag=1", receiptId);
    }

    private int exactStockReverseLinkCount(Long reconciliationId) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_stock_ledger r "
                        + "INNER JOIN project_stock_ledger s ON s.id=r.reverse_source_id "
                        + "AND s.tenant_id=r.tenant_id WHERE r.tenant_id=? AND r.biz_type=? AND r.biz_id=? "
                        + "AND r.reverse_flag=1 AND r.change_qty=-s.change_qty "
                        + "AND r.unit_price=s.unit_price AND r.amount=s.amount",
                Integer.class, tenantId(), "OUTSOURCING_RECONCILIATION", reconciliationId);
    }

    private BigDecimal reconciliationStockQuantitySum(Long reconciliationId) {
        return jdbc().queryForObject("SELECT COALESCE(SUM(change_qty),0) FROM project_stock_ledger "
                        + "WHERE tenant_id=? AND biz_type='OUTSOURCING_RECONCILIATION' AND biz_id=?",
                BigDecimal.class, tenantId(), reconciliationId);
    }

    private int exactCostReverseLinkCount(Long reconciliationId) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_cost_ledger r "
                        + "INNER JOIN project_cost_ledger s ON s.id=r.reverse_source_id "
                        + "AND s.tenant_id=r.tenant_id WHERE r.tenant_id=? AND r.source_id=? "
                        + "AND r.reverse_flag=1 AND r.amount=-s.amount AND r.cost_type=s.cost_type",
                Integer.class, tenantId(), reconciliationId);
    }

    private BigDecimal originalCost(Long reconciliationId, String costType) {
        return jdbc().queryForObject("SELECT amount FROM project_cost_ledger WHERE tenant_id=? "
                        + "AND source_id=? AND source_type='outsourcing_reconciliation' AND cost_type=?",
                BigDecimal.class, tenantId(), reconciliationId, costType);
    }

    private BigDecimal reverseCost(Long reconciliationId, String costType) {
        return jdbc().queryForObject("SELECT amount FROM project_cost_ledger WHERE tenant_id=? "
                        + "AND source_id=? AND source_type='outsourcing_reconciliation_reverse' AND cost_type=?",
                BigDecimal.class, tenantId(), reconciliationId, costType);
    }

    private BigDecimal virtualBalance(Scenario value) {
        return jdbc().queryForObject("SELECT current_qty FROM project_stock_balance "
                        + "WHERE tenant_id=? AND material_id=? AND project_id=? AND warehouse_code=? AND deleted=0",
                BigDecimal.class, tenantId(), value.inputMaterialId, value.projectId, value.virtualWarehouse);
    }

    private BigDecimal physicalOutputBalance(Scenario value) {
        return jdbc().queryForObject("SELECT current_qty FROM project_stock_balance "
                        + "WHERE tenant_id=? AND material_id=? AND project_id=? AND warehouse_code=? AND deleted=0",
                BigDecimal.class, tenantId(), value.outputMaterialId, value.projectId, PHYSICAL_WAREHOUSE);
    }

    private BigDecimal cancelledQuantity(Long orderItemId) {
        return jdbc().queryForObject("SELECT cancelled_quantity FROM project_outsourcing_order_item "
                        + "WHERE tenant_id=? AND id=? AND deleted=0", BigDecimal.class, tenantId(), orderItemId);
    }

    private String orderStatus(Long orderId) {
        return jdbc().queryForObject("SELECT status FROM project_outsourcing_order "
                        + "WHERE tenant_id=? AND id=? AND deleted=0", String.class, tenantId(), orderId);
    }

    private String receiptStatus(Long receiptId) {
        return jdbc().queryForObject("SELECT status FROM project_outsourcing_receipt "
                        + "WHERE tenant_id=? AND id=? AND deleted=0", String.class, tenantId(), receiptId);
    }

    private String receiptPostingKey(Long receiptId, Long itemId, String leg, boolean reverse) {
        return "OSR:" + receiptId + ":" + itemId + ":" + leg + (reverse ? ":R" : ":P");
    }

    private Long tenantId() {
        return TenantContextHolder.getRequiredTenantId();
    }

    private Long nextId() {
        return IDS.incrementAndGet();
    }

    private String token(String value) {
        return value.substring(0, Math.min(10, value.length())) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertMoney(new BigDecimal(expected), actual);
    }

    private void assertMoney(BigDecimal expected, BigDecimal actual) {
        assertNotNull(expected);
        assertNotNull(actual);
        assertEquals(0, expected.compareTo(actual));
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

    }

    private static final class Scenario {
        private Long projectId;
        private Long orderId;
        private Long vendorId;
        private Long inputMaterialId;
        private Long outputMaterialId;
        private Long inputItemId;
        private Long outputItemId;
        private Long issueId;
        private Long issueItemId;
        private Long issueSourceLedgerId;
        private Long issueTargetLedgerId;
        private Long receiptId;
        private Long outputReceiptItemId;
        private Long inputReceiptItemId;
        private Long receiptAllocationId;
        private Long receiptInputLedgerId;
        private Long receiptOutputLedgerId;
        private String virtualWarehouse;
        private String expectedOrderStatus;
        private BigDecimal expectedInputCancelledQuantity;
        private BigDecimal expectedOutputCancelledQuantity;
    }

}
