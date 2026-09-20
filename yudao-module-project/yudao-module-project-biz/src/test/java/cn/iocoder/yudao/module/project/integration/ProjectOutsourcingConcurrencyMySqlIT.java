package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDeptDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVendorMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueCommandValidator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueDedupCoordinator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssuePostingFactory;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueSnapshotAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptCommandValidator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptDedupCoordinator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptDraftPersistence;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptFrozenFactValidator;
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
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingVendorService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingVendorServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingConsumptionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingOrderPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingQuantityPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReceiptCostPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import cn.iocoder.yudao.module.project.service.plan.ProjectOutsourcingPlanGateServiceImpl;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_SETTLEMENT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_DISABLED;

@Import({ProjectOutsourcingVendorServiceImpl.class, ProjectOutsourcingOrderServiceImpl.class,
        ProjectOutsourcingIssueServiceImpl.class, ProjectOutsourcingIssueCommandValidator.class,
        ProjectOutsourcingIssueSnapshotAssembler.class, ProjectOutsourcingIssuePostingFactory.class,
        ProjectOutsourcingIssueDedupCoordinator.class, ProjectOutsourcingReceiptServiceImpl.class,
        ProjectOutsourcingReceiptPostingPlannerImpl.class, ProjectOutsourcingReceiptDedupCoordinator.class,
        ProjectOutsourcingReceiptCommandValidator.class, ProjectOutsourcingReceiptDraftPersistence.class,
        ProjectOutsourcingReceiptSnapshotAssembler.class, ProjectOutsourcingAllocationServiceImpl.class,
        ProjectOutsourcingReceiptFrozenFactValidator.class, ProjectOutsourcingReceiptCostPolicy.class,
        ProjectOutsourcingReconciliationServiceImpl.class,
        ProjectOutsourcingReconciliationDedupCoordinator.class,
        ProjectOutsourcingReconciliationPostingPlanner.class,
        ProjectOutsourcingReconciliationLedgerCoordinator.class,
        ProjectOutsourcingReconciliationSnapshotAssembler.class,
        ProjectOutsourcingReconciliationPolicy.class, ProjectOutsourcingSettlementCalculator.class,
        ProjectOutsourcingPlanGateServiceImpl.class, ProjectOutsourcingOrderPolicy.class,
        ProjectOutsourcingQuantityPolicy.class, ProjectOutsourcingStatePolicy.class,
        ProjectOutsourcingRequestHasher.class, ProjectStockBatchPostingServiceImpl.class,
        ProjectCostLedgerPostingServiceImpl.class, ProjectOperationLogServiceImpl.class,
        ProjectDataPermissionConfiguration.class, YudaoDeptDataPermissionAutoConfiguration.class,
        YudaoDataPermissionAutoConfiguration.class,
        ProjectOutsourcingFlowMySqlIT.TenantDatabaseTestConfiguration.class,
        ProjectOutsourcingConcurrencyLockProbe.Configuration.class})
class ProjectOutsourcingConcurrencyMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 980078L;
    private static final Long OPERATOR_ID = 980001L;
    private static final String PHYSICAL_WAREHOUSE = "A01";

    @Resource private ProjectOutsourcingVendorService vendorService;
    @Resource private ProjectOutsourcingOrderService orderService;
    @Resource private ProjectOutsourcingIssueService issueService;
    @Resource private ProjectOutsourcingReceiptService receiptService;
    @Resource private ProjectOutsourcingReconciliationService reconciliationService;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectPlanApprovalMapper planMapper;
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Resource private ProjectStockBalanceMapper balanceMapper;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private ProjectOutsourcingConcurrencyLockProbe lockProbe;
    @MockBean private PermissionCommonApi permissionApi;

    @BeforeEach
    void setTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenant() {
        lockProbe.releaseAndClear();
        TenantContextHolder.clear();
    }

    @Test
    void testSameRequestRaceCreatesOneFactSet() throws Exception {
        Scenario scenario = releasedScenario("same-request", "10.0000");
        Long issueId = issueService.createIssue(issueRequest(scenario, "6.0000", "I-" + scenario.token,
                "issue-create-" + scenario.token), OPERATOR_ID);
        ProjectOutsourcingActionDTO action = action("issue-confirm-" + scenario.token, "same callback");
        lockProbe.arm(ProjectOutsourcingCommandDedupMapper.class, "insert",
                "project_outsourcing_command_dedup",
                arguments -> isDedupInsert(arguments, action.getRequestId(), "CONFIRM_ISSUE"));

        List<Throwable> outcomes = runConcurrent(
                () -> issueService.confirmIssue(issueId, action, OPERATOR_ID),
                () -> issueService.confirmIssue(issueId, action, OPERATOR_ID));

        assertBusinessFailures(outcomes, 0);
        assertEquals("CONFIRMED", text("project_outsourcing_issue", "status", issueId));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='CONFIRM_ISSUE'", action.getRequestId()));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='CONFIRM_ISSUE' AND status='SUCCEEDED'", action.getRequestId()));
        assertEquals(2, count("project_stock_ledger",
                "biz_type='OUTSOURCING_ISSUE' AND biz_id=? AND reverse_flag=0", issueId));
        assertEquals(2, count("project_stock_ledger",
                "biz_type='OUTSOURCING_ISSUE' AND biz_id=? AND reverse_flag=0 "
                        + "AND idempotency_key IS NOT NULL", issueId));
        assertQuantity("4.0000", balance(scenario, scenario.inputMaterialId, PHYSICAL_WAREHOUSE));
        assertQuantity("6.0000", balance(scenario, scenario.inputMaterialId, scenario.virtualWarehouse));
        assertEquals(1, count("project_operation_log",
                "object_code='project_outsourcing_issue' AND biz_id=? "
                        + "AND action_type='outsourcing_issue_confirm'", issueId));
        assertEquals(0, count("project_outsourcing_virtual_outflow_allocation", "1=1"));
        assertEquals(2, count("project_stock_ledger", "project_id=?", scenario.projectId));
        assertEquals(0, count("project_cost_ledger", "project_id=?", scenario.projectId));
        assertNoOrphans();
    }

    @Test
    void testIssueRaceCannotOverspendStock() throws Exception {
        Scenario scenario = releasedScenario("stock-race", "10.0000");
        Long firstId = issueService.createIssue(issueRequest(scenario, "6.0000", "I1-" + scenario.token,
                "issue-create-1-" + scenario.token), OPERATOR_ID);
        Long secondId = issueService.createIssue(issueRequest(scenario, "6.0000", "I2-" + scenario.token,
                "issue-create-2-" + scenario.token), OPERATOR_ID);
        ProjectOutsourcingActionDTO firstAction =
                action("issue-confirm-1-" + scenario.token, "first stock contender");
        ProjectOutsourcingActionDTO secondAction =
                action("issue-confirm-2-" + scenario.token, "second stock contender");
        lockProbe.arm(ProjectOutsourcingOrderMapper.class, "selectByIdForUpdate",
                "project_outsourcing_order",
                arguments -> isIdInvocation(arguments, scenario.orderId));

        List<Throwable> outcomes = runConcurrent(
                () -> issueService.confirmIssue(firstId, firstAction, OPERATOR_ID),
                () -> issueService.confirmIssue(secondId, secondAction, OPERATOR_ID));

        assertBusinessFailures(outcomes, 1, OUTSOURCING_QUANTITY_EXCEEDED);
        assertEquals(1, count("project_outsourcing_issue",
                "id IN (?,?) AND status='CONFIRMED'", firstId, secondId));
        assertQuantity("4.0000", balance(scenario, scenario.inputMaterialId, PHYSICAL_WAREHOUSE));
        assertQuantity("6.0000", balance(scenario, scenario.inputMaterialId, scenario.virtualWarehouse));
        assertEquals(2, count("project_stock_ledger",
                "biz_type='OUTSOURCING_ISSUE' AND biz_id IN (?,?) AND reverse_flag=0", firstId, secondId));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id IN (?,?) AND action='CONFIRM_ISSUE'",
                firstAction.getRequestId(), secondAction.getRequestId()));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id IN (?,?) AND action='CONFIRM_ISSUE' AND status='SUCCEEDED'",
                firstAction.getRequestId(), secondAction.getRequestId()));
        assertEquals(1, count("project_operation_log",
                "object_code='project_outsourcing_issue' AND biz_id IN (?,?) "
                        + "AND action_type='outsourcing_issue_confirm'", firstId, secondId));
        assertEquals(2, count("project_stock_ledger", "project_id=?", scenario.projectId));
        assertEquals(0, count("project_cost_ledger", "project_id=?", scenario.projectId));
        assertNoOrphans();
    }

    @Test
    void testReceiptAndReconciliationSerialize() throws Exception {
        Scenario scenario = releasedScenario("receipt-recon", "10.0000");
        Long issueId = issueService.createIssue(issueRequest(scenario, "10.0000", "I-" + scenario.token,
                "issue-create-" + scenario.token), OPERATOR_ID);
        issueService.confirmIssue(issueId,
                action("issue-confirm-" + scenario.token, "send all input"), OPERATOR_ID);
        Long receiptId = receiptService.createReceipt(
                receiptRequest(scenario, onlyIssueItemId(issueId)), OPERATOR_ID);
        Long reconciliationId = reconciliationService.createReconciliation(
                reconciliationRequest(scenario), OPERATOR_ID);
        ProjectOutsourcingActionDTO receiptAction =
                action("receipt-confirm-" + scenario.token, "receive output");
        ProjectOutsourcingActionDTO reconciliationAction =
                action("reconciliation-confirm-" + scenario.token, "settle order");
        lockProbe.arm(ProjectOutsourcingOrderMapper.class, "selectByIdForUpdate",
                "project_outsourcing_order",
                arguments -> isIdInvocation(arguments, scenario.orderId));

        List<Throwable> outcomes = runConcurrent(
                () -> receiptService.confirmReceipt(receiptId, receiptAction, OPERATOR_ID),
                () -> reconciliationService.confirmReconciliation(
                        reconciliationId, reconciliationAction, OPERATOR_ID));

        assertNull(outcomes.get(0), outcomes.toString());
        String reconciliationStatus = text("project_outsourcing_reconciliation", "status", reconciliationId);
        assertTrue("DRAFT".equals(reconciliationStatus) || "CONFIRMED".equals(reconciliationStatus));
        assertEquals("CONFIRMED", text("project_outsourcing_receipt", "status", receiptId));
        String orderStatus = text("project_outsourcing_order", "status", scenario.orderId);
        assertTrue("PARTIALLY_RECEIVED".equals(orderStatus)
                || "PENDING_RECONCILIATION".equals(orderStatus)
                || "RECONCILED".equals(orderStatus), orderStatus);
        assertBusinessFailures(outcomes, "CONFIRMED".equals(reconciliationStatus) ? 0 : 1,
                OUTSOURCING_RECONCILIATION_STATUS_INVALID, OUTSOURCING_SETTLEMENT_INVALID,
                OUTSOURCING_ORDER_STATUS_INVALID);
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='CONFIRM_RECEIPT'", receiptAction.getRequestId()));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='CONFIRM_RECEIPT' AND status='SUCCEEDED'",
                receiptAction.getRequestId()));
        assertEquals("CONFIRMED".equals(reconciliationStatus) ? 1 : 0,
                count("project_outsourcing_command_dedup",
                        "request_id=? AND action='CONFIRM_RECONCILIATION'",
                        reconciliationAction.getRequestId()));
        assertEquals("CONFIRMED".equals(reconciliationStatus) ? 1 : 0,
                count("project_outsourcing_command_dedup",
                        "request_id=? AND action='CONFIRM_RECONCILIATION' AND status='SUCCEEDED'",
                        reconciliationAction.getRequestId()));
        assertEquals(1, count("project_operation_log",
                "object_code='project_outsourcing_receipt' AND biz_id=? "
                        + "AND action_type='outsourcing_receipt_confirm'", receiptId));
        assertEquals("CONFIRMED".equals(reconciliationStatus) ? 1 : 0,
                count("project_operation_log",
                        "object_code='project_outsourcing_reconciliation' AND biz_id=? "
                                + "AND action_type='outsourcing_reconciliation_confirm'", reconciliationId));
        assertEquals(4, count("project_stock_ledger",
                "biz_type='OUTSOURCING_RECEIPT' AND biz_id=? AND reverse_flag=0", receiptId));
        assertEquals("CONFIRMED".equals(reconciliationStatus) ? 2 : 0,
                count("project_stock_ledger",
                        "biz_type='OUTSOURCING_RECONCILIATION' AND biz_id=? AND reverse_flag=0",
                        reconciliationId));
        assertEquals("CONFIRMED".equals(reconciliationStatus) ? 3 : 0,
                count("project_cost_ledger",
                        "source_type='outsourcing_reconciliation' AND source_id=? AND reverse_flag=0",
                        reconciliationId));
        assertEquals("CONFIRMED".equals(reconciliationStatus) ? 8 : 6,
                count("project_stock_ledger", "project_id=?", scenario.projectId));
        assertEquals("CONFIRMED".equals(reconciliationStatus) ? 3 : 0,
                count("project_cost_ledger", "project_id=?", scenario.projectId));
        assertNoOrphans();
    }

    @Test
    void testConfirmAndReverseSerialize() throws Exception {
        Scenario scenario = releasedScenario("confirm-reverse", "10.0000");
        Long issueId = issueService.createIssue(issueRequest(scenario, "6.0000", "I-" + scenario.token,
                "issue-create-" + scenario.token), OPERATOR_ID);
        ProjectOutsourcingActionDTO confirmAction =
                action("issue-confirm-" + scenario.token, "confirm issue");
        ProjectOutsourcingActionDTO reverseAction =
                action("issue-reverse-" + scenario.token, "reverse issue");
        // Both paths lock the order before the issue, so the order row is the actual common serialization point.
        lockProbe.arm(ProjectOutsourcingOrderMapper.class, "selectByIdForUpdate",
                "project_outsourcing_order",
                arguments -> isIdInvocation(arguments, scenario.orderId));

        List<Throwable> outcomes = runConcurrent(
                () -> issueService.confirmIssue(issueId, confirmAction, OPERATOR_ID),
                () -> issueService.reverseIssue(issueId, reverseAction, OPERATOR_ID));

        assertNull(outcomes.get(0), outcomes.toString());
        String status = text("project_outsourcing_issue", "status", issueId);
        assertTrue("CONFIRMED".equals(status) || "REVERSED".equals(status));
        if ("CONFIRMED".equals(status)) {
            assertBusinessFailures(outcomes, 1,
                    OUTSOURCING_ISSUE_STATUS_INVALID, OUTSOURCING_REVERSAL_ORDER_INVALID);
            assertQuantity("4.0000", balance(scenario, scenario.inputMaterialId, PHYSICAL_WAREHOUSE));
            assertQuantity("6.0000", balance(scenario, scenario.inputMaterialId, scenario.virtualWarehouse));
        } else {
            assertBusinessFailures(outcomes, 0);
            assertQuantity("10.0000", balance(scenario, scenario.inputMaterialId, PHYSICAL_WAREHOUSE));
            assertQuantity("0.0000", balance(scenario, scenario.inputMaterialId, scenario.virtualWarehouse));
        }
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='CONFIRM_ISSUE'", confirmAction.getRequestId()));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='CONFIRM_ISSUE' AND status='SUCCEEDED'",
                confirmAction.getRequestId()));
        assertEquals("REVERSED".equals(status) ? 1 : 0, count("project_outsourcing_command_dedup",
                "request_id=? AND action='REVERSE_ISSUE'", reverseAction.getRequestId()));
        assertEquals("REVERSED".equals(status) ? 1 : 0, count("project_outsourcing_command_dedup",
                "request_id=? AND action='REVERSE_ISSUE' AND status='SUCCEEDED'",
                reverseAction.getRequestId()));
        assertEquals(1, count("project_operation_log",
                "object_code='project_outsourcing_issue' AND biz_id=? "
                        + "AND action_type='outsourcing_issue_confirm'", issueId));
        assertEquals("REVERSED".equals(status) ? 1 : 0, count("project_operation_log",
                "object_code='project_outsourcing_issue' AND biz_id=? "
                        + "AND action_type='outsourcing_issue_reverse'", issueId));
        assertEquals(2, count("project_stock_ledger",
                "biz_type='OUTSOURCING_ISSUE' AND biz_id=? AND reverse_flag=0", issueId));
        assertEquals("REVERSED".equals(status) ? 2 : 0, count("project_stock_ledger",
                "biz_type='OUTSOURCING_ISSUE' AND biz_id=? AND reverse_flag=1", issueId));
        assertEquals("REVERSED".equals(status) ? 4 : 2,
                count("project_stock_ledger", "project_id=?", scenario.projectId));
        assertEquals(0, count("project_cost_ledger", "project_id=?", scenario.projectId));
        assertNoOrphans();
    }

    @Test
    void testVendorDisableAndReleaseSerialize() throws Exception {
        Scenario scenario = draftScenario("vendor-release");
        ProjectOutsourcingActionDTO releaseAction =
                action("release-" + scenario.token, "release against active vendor");
        ProjectOutsourcingActionDTO disableAction =
                action("disable-" + scenario.token, "disable vendor");
        lockProbe.arm(ProjectOutsourcingVendorMapper.class, "selectByIdForUpdate",
                "project_outsourcing_vendor",
                arguments -> isIdInvocation(arguments, scenario.vendorId));

        List<Throwable> outcomes = runConcurrent(
                () -> orderService.releaseOrder(scenario.orderId, releaseAction, OPERATOR_ID),
                () -> vendorService.disableVendor(scenario.vendorId, disableAction, OPERATOR_ID));

        assertNull(outcomes.get(1), outcomes.toString());
        assertEquals("DISABLED", text("project_outsourcing_vendor", "status", scenario.vendorId));
        String orderStatus = text("project_outsourcing_order", "status", scenario.orderId);
        assertTrue("DRAFT".equals(orderStatus) || "RELEASED".equals(orderStatus));
        assertBusinessFailures(outcomes, "DRAFT".equals(orderStatus) ? 1 : 0,
                OUTSOURCING_VENDOR_DISABLED, OUTSOURCING_VENDOR_STATUS_INVALID);
        assertEquals("RELEASED".equals(orderStatus) ? 1 : 0, count("project_outsourcing_command_dedup",
                "request_id=? AND action='RELEASE_ORDER'", releaseAction.getRequestId()));
        assertEquals("RELEASED".equals(orderStatus) ? 1 : 0, count("project_outsourcing_command_dedup",
                "request_id=? AND action='RELEASE_ORDER' AND status='SUCCEEDED'",
                releaseAction.getRequestId()));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='DISABLE_VENDOR'", disableAction.getRequestId()));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='DISABLE_VENDOR' AND status='SUCCEEDED'",
                disableAction.getRequestId()));
        assertEquals("RELEASED".equals(orderStatus) ? 1 : 0, count("project_operation_log",
                "object_code='project_outsourcing_order' AND biz_id=? "
                        + "AND action_type='outsourcing_order_release'", scenario.orderId));
        assertEquals(1, count("project_operation_log",
                "object_code='project_outsourcing_vendor' AND biz_id=? "
                        + "AND action_type='outsourcing_vendor_disable'", scenario.vendorId));
        assertEquals(0, count("project_stock_ledger", "project_id=?", scenario.projectId));
        assertEquals(0, count("project_cost_ledger", "project_id=?", scenario.projectId));
        assertNoOrphans();
    }

    private Scenario releasedScenario(String name, String stockQuantity) {
        Scenario scenario = draftScenario(name);
        orderService.releaseOrder(scenario.orderId,
                action("release-" + scenario.token, "release order"), OPERATOR_ID);
        seedPhysicalInput(scenario, stockQuantity);
        return scenario;
    }

    private Scenario draftScenario(String name) {
        String token = token(name);
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("P-" + token)
                .projectName("Project " + token).ownerUserId(OPERATOR_ID).ownerDeptId(980L).build();
        project.setTenantId(TENANT_ID);
        assertEquals(1, projectMapper.insert(project));
        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder().planNo("PLAN-" + token)
                .projectId(project.getId()).planType("outsourcing").status("approved")
                .applicantUserId(OPERATOR_ID).applicantDeptId(980L)
                .approveTime(LocalDateTime.now()).build();
        plan.setTenantId(TENANT_ID);
        assertEquals(1, planMapper.insert(plan));
        ProjectMaterialDO input = material("IN-" + token, "Input " + token, "10.00");
        ProjectMaterialDO output = material("OUT-" + token, "Output " + token, "0.00");
        assertEquals(1, materialMapper.insert(input));
        assertEquals(1, materialMapper.insert(output));
        Long vendorId = vendorService.createVendor(vendor("V-" + token, "Vendor " + token), OPERATOR_ID);
        Long orderId = orderService.createOrder(order("O-" + token, project.getId(), plan.getId(),
                vendorId, input.getId(), output.getId()), OPERATOR_ID);
        List<ProjectOutsourcingOrderItemDO> items = orderItemMapper.selectList(
                ProjectOutsourcingOrderItemDO::getOrderId, orderId);
        items.sort(Comparator.comparing(ProjectOutsourcingOrderItemDO::getId));
        return new Scenario(token, project.getId(), vendorId, orderId, input.getId(), output.getId(),
                itemByRole(items, "INPUT").getId(), itemByRole(items, "OUTPUT").getId());
    }

    private ProjectMaterialDO material(String code, String name, String referencePrice) {
        ProjectMaterialDO material = ProjectMaterialDO.builder().materialCode(code).materialName(name)
                .specModel("MYSQL-T10").unit("piece").safeStock(BigDecimal.ZERO)
                .maxStock(new BigDecimal("1000.0000")).currentStock(BigDecimal.ZERO)
                .availableStock(BigDecimal.ZERO).referencePrice(new BigDecimal(referencePrice)).status(0).build();
        material.setTenantId(TENANT_ID);
        return material;
    }

    private ProjectOutsourcingVendorSaveDTO vendor(String code, String name) {
        ProjectOutsourcingVendorSaveDTO request = new ProjectOutsourcingVendorSaveDTO();
        request.setVendorCode(code);
        request.setName(name);
        request.setDefaultTaxRate(new BigDecimal("0.1300"));
        request.setRemark("T10 concurrency vendor");
        return request;
    }

    private ProjectOutsourcingOrderSaveDTO order(String number, Long projectId, Long planId,
                                                  Long vendorId, Long inputId, Long outputId) {
        ProjectOutsourcingOrderSaveDTO request = new ProjectOutsourcingOrderSaveDTO();
        request.setOrderNo(number);
        request.setProjectId(projectId);
        request.setPlanApprovalId(planId);
        request.setVendorId(vendorId);
        request.setOrderType("PROCESSING");
        request.setPlannedStartDate(LocalDate.of(2026, 7, 28));
        request.setPlannedEndDate(LocalDate.of(2026, 8, 28));
        request.setRemark("T10 concurrency order");
        request.setItems(new ArrayList<>(Arrays.asList(
                orderItem("INPUT", inputId, "10.0000", "FIXED", "0.00"),
                orderItem("OUTPUT", outputId, "2.0000", "PROCESSED_OUTPUT", "100.00"))));
        return request;
    }

    private ProjectOutsourcingOrderItemDTO orderItem(String role, Long materialId, String quantity,
                                                       String basis, String price) {
        ProjectOutsourcingOrderItemDTO item = new ProjectOutsourcingOrderItemDTO();
        item.setItemRole(role);
        item.setMaterialId(materialId);
        item.setPlannedQuantity(new BigDecimal(quantity));
        item.setSettlementBasis(basis);
        item.setTaxIncludedUnitPrice(new BigDecimal(price));
        item.setTaxRate(new BigDecimal("0.1300"));
        return item;
    }

    private void seedPhysicalInput(Scenario scenario, String quantity) {
        ProjectStockBalanceDO balance = ProjectStockBalanceDO.builder()
                .materialId(scenario.inputMaterialId).projectId(scenario.projectId)
                .warehouseCode(PHYSICAL_WAREHOUSE).warehouseName("Main warehouse")
                .currentQty(new BigDecimal(quantity)).availableQty(new BigDecimal(quantity))
                .lockedQty(BigDecimal.ZERO).unit("piece").version(0).build();
        balance.setTenantId(TENANT_ID);
        assertEquals(1, balanceMapper.insert(balance));
    }

    private ProjectOutsourcingIssueCreateDTO issueRequest(Scenario scenario, String quantity,
                                                           String number, String requestId) {
        ProjectOutsourcingIssueItemDTO item = new ProjectOutsourcingIssueItemDTO();
        item.setOrderItemId(scenario.inputItemId);
        item.setQuantity(new BigDecimal(quantity));
        item.setSourceWarehouseCode(PHYSICAL_WAREHOUSE);
        ProjectOutsourcingIssueCreateDTO request = new ProjectOutsourcingIssueCreateDTO();
        request.setIssueNo(number);
        request.setOrderId(scenario.orderId);
        request.setRequestId(requestId);
        request.setRemark("T10 concurrent issue");
        request.setItems(new ArrayList<>(Arrays.asList(item)));
        return request;
    }

    private ProjectOutsourcingReceiptCreateDTO receiptRequest(Scenario scenario, Long issueItemId) {
        ProjectOutsourcingConsumptionDTO consumption = new ProjectOutsourcingConsumptionDTO();
        consumption.setIssueItemId(issueItemId);
        consumption.setQuantity(new BigDecimal("6.0000"));
        ProjectOutsourcingReceiptItemDTO output = new ProjectOutsourcingReceiptItemDTO();
        output.setOrderItemId(scenario.outputItemId);
        output.setItemType("PROCESSED_OUTPUT");
        output.setQuantity(new BigDecimal("2.0000"));
        output.setTargetWarehouseCode(PHYSICAL_WAREHOUSE);
        output.setConsumptions(new ArrayList<>(Arrays.asList(consumption)));
        ProjectOutsourcingReceiptItemDTO consumed = new ProjectOutsourcingReceiptItemDTO();
        consumed.setOrderItemId(scenario.inputItemId);
        consumed.setItemType("INPUT_CONSUMPTION");
        consumed.setQuantity(new BigDecimal("6.0000"));
        ProjectOutsourcingReceiptItemDTO returned = new ProjectOutsourcingReceiptItemDTO();
        returned.setOrderItemId(scenario.inputItemId);
        returned.setItemType("UNUSED_INPUT_RETURN");
        returned.setQuantity(new BigDecimal("2.0000"));
        returned.setTargetWarehouseCode(PHYSICAL_WAREHOUSE);
        ProjectOutsourcingReceiptCreateDTO request = new ProjectOutsourcingReceiptCreateDTO();
        request.setReceiptNo("R-" + scenario.token);
        request.setOrderId(scenario.orderId);
        request.setRequestId("receipt-create-" + scenario.token);
        request.setRemark("T10 concurrent receipt");
        request.setItems(new ArrayList<>(Arrays.asList(output, consumed, returned)));
        return request;
    }

    private ProjectOutsourcingReconciliationCreateDTO reconciliationRequest(Scenario scenario) {
        ProjectOutsourcingReconciliationCreateDTO request = new ProjectOutsourcingReconciliationCreateDTO();
        request.setReconciliationNo("RC-" + scenario.token);
        request.setOrderId(scenario.orderId);
        request.setRequestId("reconciliation-create-" + scenario.token);
        request.setRemark("T10 concurrent settlement");
        request.setLosses(new ArrayList<>(Arrays.asList(
                loss(scenario.inputItemId, "1.0000", "COMPANY"),
                loss(scenario.inputItemId, "1.0000", "VENDOR"))));
        request.setAdjustmentAmount(new BigDecimal("1.00"));
        request.setAdjustmentReason("T10 concurrent adjustment");
        return request;
    }

    private ProjectOutsourcingReconciliationLossDTO loss(Long itemId, String quantity, String responsibility) {
        ProjectOutsourcingReconciliationLossDTO loss = new ProjectOutsourcingReconciliationLossDTO();
        loss.setOrderItemId(itemId);
        loss.setQuantity(new BigDecimal(quantity));
        loss.setResponsibility(responsibility);
        loss.setReason("T10 concurrent loss");
        return loss;
    }

    private List<Throwable> runConcurrent(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Throwable> left = executor.submit(() -> runInTenant(first, ready, start));
            Future<Throwable> right = executor.submit(() -> runInTenant(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS), "concurrent workers did not become ready");
            start.countDown();
            lockProbe.awaitSecondInvocationBlocked();
            lockProbe.releaseAndClear();
            return Arrays.asList(left.get(30, TimeUnit.SECONDS), right.get(30, TimeUnit.SECONDS));
        } finally {
            lockProbe.releaseAndClear();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Throwable runInTenant(Runnable action, CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setTenantId(TENANT_ID);
        try {
            return new TransactionTemplate(transactionManager).execute(status -> {
                ready.countDown();
                try {
                    if (!start.await(20, TimeUnit.SECONDS)) {
                        throw new AssertionError("concurrent transaction start timeout");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("concurrent transaction start interrupted", interrupted);
                }
                action.run();
                return null;
            });
        } catch (Throwable failure) {
            return failure;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void assertBusinessFailures(List<Throwable> outcomes, int expectedCount, ErrorCode... allowedCodes) {
        List<Throwable> failures = new ArrayList<>();
        for (Throwable outcome : outcomes) {
            if (outcome != null) {
                failures.add(outcome);
            }
        }
        assertEquals(expectedCount, failures.size(), outcomes.toString());
        for (Throwable failure : failures) {
            assertTrue(failure instanceof ServiceException,
                    () -> "expected business rejection, got " + failure.getClass().getName() + ": " + failure);
            Integer actualCode = ((ServiceException) failure).getCode();
            assertTrue(Arrays.stream(allowedCodes).anyMatch(code -> code.getCode().equals(actualCode)),
                    () -> "unexpected business error code " + actualCode + ": " + failure.getMessage());
        }
    }

    private boolean isDedupInsert(Object[] arguments, String requestId, String action) {
        if (arguments.length != 1 || !(arguments[0] instanceof ProjectOutsourcingCommandDedupDO)) {
            return false;
        }
        ProjectOutsourcingCommandDedupDO command = (ProjectOutsourcingCommandDedupDO) arguments[0];
        return requestId.equals(command.getRequestId()) && action.equals(command.getAction());
    }

    private boolean isIdInvocation(Object[] arguments, Long expectedId) {
        return arguments.length == 1 && expectedId.equals(arguments[0]);
    }

    private void assertNoOrphans() {
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_order_item i "
                + "LEFT JOIN project_outsourcing_order h ON h.id=i.order_id AND h.tenant_id=i.tenant_id "
                + "WHERE i.tenant_id=? AND h.id IS NULL");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_order_item i "
                + "LEFT JOIN project_outsourcing_order_item source ON source.id=i.return_of_item_id "
                + "AND source.tenant_id=i.tenant_id AND source.order_id=i.order_id "
                + "WHERE i.tenant_id=? AND i.return_of_item_id IS NOT NULL AND source.id IS NULL");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_issue h "
                + "LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id "
                + "WHERE h.tenant_id=? AND o.id IS NULL");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_issue_item i "
                + "LEFT JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id "
                + "LEFT JOIN project_outsourcing_order_item oi ON oi.id=i.order_item_id "
                + "AND oi.tenant_id=i.tenant_id AND oi.order_id=h.order_id "
                + "WHERE i.tenant_id=? AND (h.id IS NULL OR oi.id IS NULL)");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_issue_item i "
                + "LEFT JOIN project_stock_ledger source ON source.id=i.source_stock_ledger_id "
                + "AND source.tenant_id=i.tenant_id AND source.biz_type='OUTSOURCING_ISSUE' "
                + "AND source.biz_id=i.issue_id AND source.idempotency_key="
                + "CONCAT('OSI:',i.issue_id,':',i.id,':SRC:P') "
                + "LEFT JOIN project_stock_ledger target ON target.id=i.target_stock_ledger_id "
                + "AND target.tenant_id=i.tenant_id AND target.biz_type='OUTSOURCING_ISSUE' "
                + "AND target.biz_id=i.issue_id AND target.idempotency_key="
                + "CONCAT('OSI:',i.issue_id,':',i.id,':TGT:P') "
                + "WHERE i.tenant_id=? AND ((i.source_stock_ledger_id IS NOT NULL AND source.id IS NULL) "
                + "OR (i.target_stock_ledger_id IS NOT NULL AND target.id IS NULL))");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_issue_item i "
                + "INNER JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id "
                + "WHERE i.tenant_id=? AND h.status IN ('CONFIRMED','REVERSED') "
                + "AND (i.source_stock_ledger_id IS NULL OR i.target_stock_ledger_id IS NULL)");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_receipt h "
                + "LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id "
                + "WHERE h.tenant_id=? AND o.id IS NULL");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_receipt_item i "
                + "LEFT JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id "
                + "LEFT JOIN project_outsourcing_order_item oi ON oi.id=i.order_item_id "
                + "AND oi.tenant_id=i.tenant_id AND oi.order_id=h.order_id "
                + "WHERE i.tenant_id=? AND (h.id IS NULL OR oi.id IS NULL)");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_receipt_item i "
                + "LEFT JOIN project_stock_ledger source ON source.id=i.source_stock_ledger_id "
                + "AND source.tenant_id=i.tenant_id AND source.biz_type='OUTSOURCING_RECEIPT' "
                + "AND source.biz_id=i.receipt_id AND source.idempotency_key="
                + "CONCAT('OSR:',i.receipt_id,':',i.id,':SRC:P') "
                + "LEFT JOIN project_stock_ledger target ON target.id=i.target_stock_ledger_id "
                + "AND target.tenant_id=i.tenant_id AND target.biz_type='OUTSOURCING_RECEIPT' "
                + "AND target.biz_id=i.receipt_id AND target.idempotency_key="
                + "CONCAT('OSR:',i.receipt_id,':',i.id,':TGT:P') "
                + "WHERE i.tenant_id=? AND ((i.source_stock_ledger_id IS NOT NULL AND source.id IS NULL) "
                + "OR (i.target_stock_ledger_id IS NOT NULL AND target.id IS NULL))");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_receipt_item i "
                + "INNER JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id "
                + "WHERE i.tenant_id=? AND h.status IN ('CONFIRMED','REVERSED') AND "
                + "((i.item_type IN ('INPUT_CONSUMPTION','UNUSED_INPUT_RETURN','REPAIRED_RETURN') "
                + "AND i.source_stock_ledger_id IS NULL) "
                + "OR (i.target_warehouse_code IS NOT NULL AND i.target_stock_ledger_id IS NULL))");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_receipt_consumption_mapping m "
                + "LEFT JOIN project_outsourcing_receipt h ON h.id=m.receipt_id AND h.tenant_id=m.tenant_id "
                + "LEFT JOIN project_outsourcing_receipt_item ri ON ri.id=m.output_receipt_item_id "
                + "AND ri.tenant_id=m.tenant_id AND ri.receipt_id=m.receipt_id "
                + "LEFT JOIN project_outsourcing_issue_item ii ON ii.id=m.source_issue_item_id "
                + "AND ii.tenant_id=m.tenant_id LEFT JOIN project_outsourcing_issue ih "
                + "ON ih.id=ii.issue_id AND ih.tenant_id=m.tenant_id AND ih.order_id=h.order_id "
                + "WHERE m.tenant_id=? AND (h.id IS NULL OR ri.id IS NULL OR ii.id IS NULL OR ih.id IS NULL)");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_virtual_outflow_allocation a "
                + "LEFT JOIN project_outsourcing_issue_item ii ON ii.id=a.source_issue_item_id "
                + "AND ii.tenant_id=a.tenant_id LEFT JOIN project_outsourcing_issue ih "
                + "ON ih.id=ii.issue_id AND ih.tenant_id=a.tenant_id LEFT JOIN project_stock_ledger sl "
                + "ON sl.id=a.source_stock_ledger_id AND sl.tenant_id=a.tenant_id "
                + "AND sl.biz_type='OUTSOURCING_ISSUE' AND sl.biz_id=ii.issue_id "
                + "AND sl.idempotency_key=CONCAT('OSI:',ii.issue_id,':',ii.id,':TGT:P') "
                + "LEFT JOIN project_outsourcing_receipt_item ri ON a.outflow_type='OUTSOURCING_RECEIPT' "
                + "AND ri.id=a.outflow_item_id AND ri.tenant_id=a.tenant_id "
                + "LEFT JOIN project_outsourcing_receipt rh ON a.outflow_type='OUTSOURCING_RECEIPT' "
                + "AND rh.id=a.outflow_id AND rh.tenant_id=a.tenant_id AND ri.receipt_id=rh.id "
                + "AND rh.order_id=ih.order_id "
                + "LEFT JOIN project_outsourcing_reconciliation_loss rl "
                + "ON a.outflow_type='OUTSOURCING_RECONCILIATION' AND rl.id=a.outflow_item_id "
                + "AND rl.tenant_id=a.tenant_id LEFT JOIN project_outsourcing_reconciliation rc "
                + "ON a.outflow_type='OUTSOURCING_RECONCILIATION' AND rc.id=a.outflow_id "
                + "AND rc.tenant_id=a.tenant_id AND rl.reconciliation_id=rc.id AND rc.order_id=ih.order_id "
                + "WHERE a.tenant_id=? AND (ii.id IS NULL OR ih.id IS NULL OR sl.id IS NULL "
                + "OR (a.outflow_type='OUTSOURCING_RECEIPT' AND (ri.id IS NULL OR rh.id IS NULL)) "
                + "OR (a.outflow_type='OUTSOURCING_RECONCILIATION' AND (rl.id IS NULL OR rc.id IS NULL)))");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_output_cost_allocation a "
                + "LEFT JOIN project_outsourcing_receipt_item ri ON ri.id=a.output_receipt_item_id "
                + "AND ri.tenant_id=a.tenant_id LEFT JOIN project_outsourcing_virtual_outflow_allocation va "
                + "ON va.id=a.consumption_allocation_id AND va.tenant_id=a.tenant_id "
                + "AND va.outflow_type='OUTSOURCING_RECEIPT' AND va.outflow_id=ri.receipt_id "
                + "WHERE a.tenant_id=? AND (ri.id IS NULL OR va.id IS NULL)");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_reconciliation h "
                + "LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id "
                + "WHERE h.tenant_id=? AND o.id IS NULL");
        for (String child : Arrays.asList("project_outsourcing_reconciliation_charge",
                "project_outsourcing_reconciliation_loss", "project_outsourcing_reconciliation_cancel_snapshot")) {
            assertNoRows("SELECT COUNT(*) FROM " + child + " c LEFT JOIN project_outsourcing_reconciliation h "
                    + "ON h.id=c.reconciliation_id AND h.tenant_id=c.tenant_id "
                    + "WHERE c.tenant_id=? AND h.id IS NULL");
        }
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_reconciliation_loss l "
                + "LEFT JOIN project_outsourcing_reconciliation h ON h.id=l.reconciliation_id "
                + "AND h.tenant_id=l.tenant_id LEFT JOIN project_outsourcing_order_item oi "
                + "ON oi.id=l.order_item_id AND oi.tenant_id=l.tenant_id AND oi.order_id=h.order_id "
                + "WHERE l.tenant_id=? AND oi.id IS NULL");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                + "LEFT JOIN project_outsourcing_reconciliation h ON h.id=c.reconciliation_id "
                + "AND h.tenant_id=c.tenant_id LEFT JOIN project_outsourcing_order_item oi "
                + "ON oi.id=c.order_item_id AND oi.tenant_id=c.tenant_id AND oi.order_id=h.order_id "
                + "LEFT JOIN project_outsourcing_reconciliation_loss l "
                + "ON l.id=c.loss_id AND l.tenant_id=c.tenant_id "
                + "AND l.reconciliation_id=c.reconciliation_id "
                + "WHERE c.tenant_id=? AND "
                + "((c.order_item_id IS NOT NULL AND oi.id IS NULL) "
                + "OR (c.loss_id IS NOT NULL AND l.id IS NULL))");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                + "LEFT JOIN project_outsourcing_reconciliation h ON h.id=c.reconciliation_id "
                + "AND h.tenant_id=c.tenant_id AND h.deleted=b'0' "
                + "LEFT JOIN project_outsourcing_order_item oi ON oi.id=c.order_item_id "
                + "AND oi.tenant_id=c.tenant_id AND oi.deleted=b'0' "
                + "LEFT JOIN project_outsourcing_reconciliation_loss l ON l.id=c.loss_id "
                + "AND l.tenant_id=c.tenant_id AND l.reconciliation_id=c.reconciliation_id "
                + "AND l.deleted=b'0' WHERE c.tenant_id=? AND c.deleted=b'0' "
                + "AND (h.id IS NULL OR (c.order_item_id IS NOT NULL AND oi.id IS NULL) "
                + "OR (c.loss_id IS NOT NULL AND l.id IS NULL))");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                + "WHERE c.tenant_id=? AND ((c.charge_type='SERVICE_FEE' "
                + "AND (c.order_item_id IS NULL OR c.loss_id IS NOT NULL)) "
                + "OR (c.charge_type='LOSS_DEDUCTION' "
                + "AND (c.order_item_id IS NOT NULL OR c.loss_id IS NULL)) "
                + "OR (c.charge_type='OTHER_ADJUSTMENT' "
                + "AND (c.order_item_id IS NOT NULL OR c.loss_id IS NOT NULL)) "
                + "OR c.charge_type NOT IN ('SERVICE_FEE','LOSS_DEDUCTION','OTHER_ADJUSTMENT'))");
        assertNoRows("SELECT COUNT(*) FROM (SELECT l.id FROM project_outsourcing_reconciliation_loss l "
                + "INNER JOIN project_outsourcing_reconciliation h ON h.id=l.reconciliation_id "
                + "AND h.tenant_id=l.tenant_id AND h.deleted=b'0' "
                + "LEFT JOIN project_outsourcing_reconciliation_charge c ON c.loss_id=l.id "
                + "AND c.tenant_id=l.tenant_id AND c.reconciliation_id=l.reconciliation_id "
                + "AND c.charge_type='LOSS_DEDUCTION' AND c.deleted=b'0' WHERE l.tenant_id=? "
                + "AND l.deleted=b'0' "
                + "AND h.status IN ('CONFIRMED','REVERSED') AND l.responsibility='VENDOR' "
                + "GROUP BY l.id,l.amount "
                + "HAVING COUNT(c.id)<>1 OR NOT (MAX(c.gross_amount)<=>l.amount) "
                + "OR NOT (MAX(c.net_amount)<=>l.amount) OR NOT (MAX(c.tax_amount)<=>0)) invalid_loss");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                + "INNER JOIN project_outsourcing_reconciliation h ON h.id=c.reconciliation_id "
                + "AND h.tenant_id=c.tenant_id AND h.deleted=b'0' "
                + "INNER JOIN project_outsourcing_reconciliation_loss l ON l.id=c.loss_id "
                + "AND l.tenant_id=c.tenant_id AND l.reconciliation_id=c.reconciliation_id "
                + "AND l.deleted=b'0' WHERE c.tenant_id=? AND c.deleted=b'0' "
                + "AND c.charge_type='LOSS_DEDUCTION' "
                + "AND (h.status NOT IN ('CONFIRMED','REVERSED') OR l.responsibility<>'VENDOR')");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                + "INNER JOIN project_outsourcing_reconciliation h ON h.id=c.reconciliation_id "
                + "AND h.tenant_id=c.tenant_id INNER JOIN project_outsourcing_order_item oi "
                + "ON oi.id=c.order_item_id AND oi.tenant_id=c.tenant_id AND oi.order_id=h.order_id "
                + "WHERE c.tenant_id=? AND c.charge_type='SERVICE_FEE' "
                + "AND (NOT (c.settlement_basis<=>oi.settlement_basis) "
                + "OR NOT (c.tax_included_unit_price<=>oi.tax_included_unit_price) "
                + "OR NOT (c.tax_rate<=>oi.tax_rate))");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_reconciliation_cancel_snapshot s "
                + "LEFT JOIN project_outsourcing_reconciliation h ON h.id=s.reconciliation_id "
                + "AND h.tenant_id=s.tenant_id LEFT JOIN project_outsourcing_order_item oi "
                + "ON oi.id=s.order_item_id AND oi.tenant_id=s.tenant_id AND oi.order_id=h.order_id "
                + "WHERE s.tenant_id=? AND oi.id IS NULL");
        assertNoRows("SELECT COUNT(*) FROM project_stock_ledger r LEFT JOIN project_stock_ledger s "
                + "ON s.id=r.reverse_source_id AND s.tenant_id=r.tenant_id "
                + "WHERE r.tenant_id=? AND r.reverse_flag=1 AND (s.id IS NULL OR s.reverse_flag=1)");
        assertNoRows("SELECT COUNT(*) FROM (SELECT reverse_source_id FROM project_stock_ledger "
                + "WHERE tenant_id=? AND reverse_flag=1 GROUP BY reverse_source_id HAVING COUNT(*)>1) d");
        assertNoRows("SELECT COUNT(*) FROM project_cost_ledger r LEFT JOIN project_cost_ledger s "
                + "ON s.id=r.reverse_source_id AND s.tenant_id=r.tenant_id "
                + "WHERE r.tenant_id=? AND r.reverse_flag=1 AND (s.id IS NULL OR s.reverse_flag=1)");
        assertNoRows("SELECT COUNT(*) FROM (SELECT reverse_source_id FROM project_cost_ledger "
                + "WHERE tenant_id=? AND reverse_flag=1 GROUP BY reverse_source_id HAVING COUNT(*)>1) d");
        assertNoRows("SELECT COUNT(*) FROM project_outsourcing_command_dedup c "
                + "LEFT JOIN project_outsourcing_vendor v ON c.business_type='OUTSOURCING_VENDOR' "
                + "AND v.id=c.business_id AND v.tenant_id=c.tenant_id "
                + "LEFT JOIN project_outsourcing_order o ON c.business_type='OUTSOURCING_ORDER' "
                + "AND o.id=c.business_id AND o.tenant_id=c.tenant_id "
                + "LEFT JOIN project_outsourcing_issue i ON c.business_type='OUTSOURCING_ISSUE' "
                + "AND i.id=c.business_id AND i.tenant_id=c.tenant_id "
                + "LEFT JOIN project_outsourcing_receipt r ON c.business_type='OUTSOURCING_RECEIPT' "
                + "AND r.id=c.business_id AND r.tenant_id=c.tenant_id "
                + "LEFT JOIN project_outsourcing_reconciliation rc "
                + "ON c.business_type='OUTSOURCING_RECONCILIATION' AND rc.id=c.business_id "
                + "AND rc.tenant_id=c.tenant_id WHERE c.tenant_id=? AND c.business_id IS NOT NULL AND "
                + "((c.business_type='OUTSOURCING_VENDOR' AND v.id IS NULL) "
                + "OR (c.business_type='OUTSOURCING_ORDER' AND o.id IS NULL) "
                + "OR (c.business_type='OUTSOURCING_ISSUE' AND i.id IS NULL) "
                + "OR (c.business_type='OUTSOURCING_RECEIPT' AND r.id IS NULL) "
                + "OR (c.business_type='OUTSOURCING_RECONCILIATION' AND rc.id IS NULL))");
        assertNoRows("SELECT COUNT(*) FROM project_operation_log l "
                + "LEFT JOIN project_outsourcing_vendor v ON l.object_code='project_outsourcing_vendor' "
                + "AND v.id=l.biz_id AND v.tenant_id=l.tenant_id "
                + "LEFT JOIN project_outsourcing_order o ON l.object_code='project_outsourcing_order' "
                + "AND o.id=l.biz_id AND o.tenant_id=l.tenant_id "
                + "LEFT JOIN project_outsourcing_issue i ON l.object_code='project_outsourcing_issue' "
                + "AND i.id=l.biz_id AND i.tenant_id=l.tenant_id "
                + "LEFT JOIN project_outsourcing_receipt r ON l.object_code='project_outsourcing_receipt' "
                + "AND r.id=l.biz_id AND r.tenant_id=l.tenant_id "
                + "LEFT JOIN project_outsourcing_reconciliation rc "
                + "ON l.object_code='project_outsourcing_reconciliation' AND rc.id=l.biz_id "
                + "AND rc.tenant_id=l.tenant_id WHERE l.tenant_id=? AND "
                + "((l.object_code='project_outsourcing_vendor' AND v.id IS NULL) "
                + "OR (l.object_code='project_outsourcing_order' "
                + "AND (o.id IS NULL OR NOT (l.project_id <=> o.project_id))) "
                + "OR (l.object_code='project_outsourcing_issue' "
                + "AND (i.id IS NULL OR NOT (l.project_id <=> i.project_id))) "
                + "OR (l.object_code='project_outsourcing_receipt' "
                + "AND (r.id IS NULL OR NOT (l.project_id <=> r.project_id))) "
                + "OR (l.object_code='project_outsourcing_reconciliation' "
                + "AND (rc.id IS NULL OR NOT (l.project_id <=> rc.project_id))))");
    }

    private void assertNoRows(String sql) {
        assertEquals(0, jdbc().queryForObject(sql, Integer.class, TENANT_ID), sql);
    }

    private ProjectOutsourcingActionDTO action(String requestId, String reason) {
        ProjectOutsourcingActionDTO action = new ProjectOutsourcingActionDTO();
        action.setRequestId(requestId);
        action.setReason(reason);
        return action;
    }

    private ProjectOutsourcingOrderItemDO itemByRole(List<ProjectOutsourcingOrderItemDO> items, String role) {
        return items.stream().filter(item -> role.equals(item.getItemRole())).findFirst()
                .orElseThrow(() -> new AssertionError("missing order item role " + role));
    }

    private Long onlyIssueItemId(Long issueId) {
        return jdbc().queryForObject("SELECT id FROM project_outsourcing_issue_item "
                + "WHERE tenant_id=? AND issue_id=? AND deleted=0", Long.class, TENANT_ID, issueId);
    }

    private BigDecimal balance(Scenario scenario, Long materialId, String warehouseCode) {
        return jdbc().queryForObject("SELECT current_qty FROM project_stock_balance WHERE tenant_id=? "
                        + "AND material_id=? AND project_id=? AND warehouse_code=? AND deleted=0",
                BigDecimal.class, TENANT_ID, materialId, scenario.projectId, warehouseCode);
    }

    private String text(String table, String column, Long id) {
        return jdbc().queryForObject("SELECT " + column + " FROM " + table
                + " WHERE tenant_id=? AND id=?", String.class, TENANT_ID, id);
    }

    private int count(String table, String predicate, Object... args) {
        Object[] values = new Object[args.length + 1];
        values[0] = TENANT_ID;
        System.arraycopy(args, 0, values, 1, args.length);
        return jdbc().queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id=? AND " + predicate,
                Integer.class, values);
    }

    private void assertQuantity(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private JdbcTemplate jdbc() {
        return new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
    }

    private String token(String value) {
        String prefix = value.substring(0, Math.min(12, value.length()));
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static final class Scenario {
        private final String token;
        private final Long projectId;
        private final Long vendorId;
        private final Long orderId;
        private final Long inputMaterialId;
        private final Long outputMaterialId;
        private final Long inputItemId;
        private final Long outputItemId;
        private final String virtualWarehouse;

        private Scenario(String token, Long projectId, Long vendorId, Long orderId,
                         Long inputMaterialId, Long outputMaterialId,
                         Long inputItemId, Long outputItemId) {
            this.token = token;
            this.projectId = projectId;
            this.vendorId = vendorId;
            this.orderId = orderId;
            this.inputMaterialId = inputMaterialId;
            this.outputMaterialId = outputMaterialId;
            this.inputItemId = inputItemId;
            this.outputItemId = outputItemId;
            this.virtualWarehouse = "outsourcing:" + vendorId;
        }
    }
}
