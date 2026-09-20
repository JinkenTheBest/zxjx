package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDeptDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.ProjectOutsourcingOrderController;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingActionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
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
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingOrderPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingQuantityPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReceiptCostPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import cn.iocoder.yudao.module.project.service.plan.ProjectOutsourcingPlanGateServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PLAN_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PLAN_NOT_APPROVED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_SETTLEMENT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_STOCK_NOT_ENOUGH;

@Import({ProjectOutsourcingVendorServiceImpl.class, ProjectOutsourcingOrderServiceImpl.class,
        ProjectOutsourcingOrderController.class,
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
        ProjectOutsourcingFlowMySqlIT.TenantDatabaseTestConfiguration.class})
class ProjectOutsourcingFlowMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 980077L;
    private static final Long ATTACKER_TENANT_ID = TENANT_ID + 1;
    private static final Long OPERATOR_ID = 980001L;
    private static final String PHYSICAL_WAREHOUSE = "A01";

    @Resource private ProjectOutsourcingVendorService vendorService;
    @Resource private ProjectOutsourcingOrderService orderService;
    @Resource private ProjectOutsourcingOrderController orderController;
    @Resource private ProjectOutsourcingIssueService issueService;
    @Resource private ProjectOutsourcingReceiptService receiptService;
    @Resource private ProjectOutsourcingReconciliationService reconciliationService;
    @Resource private ProjectStockBatchPostingService stockPostingService;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectPlanApprovalMapper planMapper;
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectOutsourcingOrderMapper orderMapper;
    @Resource private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Resource private ProjectStockBalanceMapper balanceMapper;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @MockBean private PermissionCommonApi permissionApi;

    @BeforeEach
    void setTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenant() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
    }

    @Test
    void testProcessingFlowAndFullReversal() {
        Scenario scenario = processingScenario("full-flow");
        assertNotNull(orderService.getOrder(scenario.orderId));
        assertEquals(TENANT_ID, orderService.getOrder(scenario.orderId).getTenantId());
        orderService.releaseOrder(scenario.orderId,
                action("release-" + scenario.token, "release approved outsourcing order"), OPERATOR_ID);
        seedPhysicalInput(scenario, "10.0000");

        Long issueId = issueService.createIssue(issueRequest(scenario, "10.0000"), OPERATOR_ID);
        issueService.confirmIssue(issueId,
                action("issue-confirm-" + scenario.token, "move input to vendor"), OPERATOR_ID);
        Long issueItemId = onlyIssueItemId(issueId);

        Long receiptId = receiptService.createReceipt(receiptRequest(scenario, issueItemId), OPERATOR_ID);
        receiptService.confirmReceipt(receiptId,
                action("receipt-confirm-" + scenario.token, "receive output and unused input"), OPERATOR_ID);

        ProjectOutsourcingReconciliationCreateDTO reconciliationRequest = reconciliationRequest(scenario);
        Long reconciliationId = reconciliationService.createReconciliation(reconciliationRequest, OPERATOR_ID);
        reconciliationService.updateReconciliation(ProjectOutsourcingReconciliationUpdateDTO.builder()
                .id(reconciliationId).requestId("reconciliation-update-" + scenario.token)
                .remark("replace draft losses before settlement").losses(reconciliationRequest.getLosses())
                .adjustmentAmount(reconciliationRequest.getAdjustmentAmount())
                .adjustmentReason(reconciliationRequest.getAdjustmentReason()).build(), OPERATOR_ID);
        assertEquals(reconciliationRequest.getLosses().size(), count("project_outsourcing_reconciliation_loss",
                "reconciliation_id=? AND deleted=b'1'", reconciliationId));
        assertEquals(reconciliationRequest.getLosses().size(), count("project_outsourcing_reconciliation_loss",
                "reconciliation_id=? AND deleted=b'0'", reconciliationId));
        assertEquals("DRAFT", text("project_outsourcing_reconciliation", "status", reconciliationId));
        assertEquals(1, count("project_outsourcing_reconciliation_loss",
                "reconciliation_id=? AND responsibility='VENDOR' AND deleted=b'0'", reconciliationId));
        assertEquals(0, count("project_outsourcing_reconciliation_charge",
                "reconciliation_id=? AND charge_type='LOSS_DEDUCTION' AND deleted=b'0'", reconciliationId));
        ProjectOutsourcingDatabaseIntegrityAssertions.assertDatabaseIntegrity(jdbc(), TENANT_ID);
        reconciliationService.confirmReconciliation(reconciliationId,
                action("reconciliation-confirm-" + scenario.token, "settle remaining loss"), OPERATOR_ID);

        assertEquals("RECONCILED", text("project_outsourcing_order", "status", scenario.orderId));
        assertQuantity("0.0000", balanceQuantity(scenario.inputMaterialId, scenario.projectId,
                scenario.virtualWarehouse));
        assertQuantity("2.0000", balanceQuantity(scenario.inputMaterialId, scenario.projectId,
                PHYSICAL_WAREHOUSE));
        assertQuantity("2.0000", balanceQuantity(scenario.outputMaterialId, scenario.projectId,
                PHYSICAL_WAREHOUSE));
        assertEquals(3, count("project_cost_ledger",
                "source_id=? AND source_type='outsourcing_reconciliation'", reconciliationId));
        assertConfirmedFlowFacts(scenario, issueId, receiptId, reconciliationId);

        reconciliationService.reverseReconciliation(reconciliationId,
                action("reconciliation-reverse-" + scenario.token, "reverse settlement first"), OPERATOR_ID);
        receiptService.reverseReceipt(receiptId,
                action("receipt-reverse-" + scenario.token, "reverse receipt second"), OPERATOR_ID);
        issueService.reverseIssue(issueId,
                action("issue-reverse-" + scenario.token, "reverse issue last"), OPERATOR_ID);

        assertEquals("REVERSED", text("project_outsourcing_reconciliation", "status", reconciliationId));
        assertEquals("REVERSED", text("project_outsourcing_receipt", "status", receiptId));
        assertEquals("REVERSED", text("project_outsourcing_issue", "status", issueId));
        assertQuantity("10.0000", balanceQuantity(scenario.inputMaterialId, scenario.projectId,
                PHYSICAL_WAREHOUSE));
        assertQuantity("0.0000", balanceQuantity(scenario.inputMaterialId, scenario.projectId,
                scenario.virtualWarehouse));
        assertQuantity("0.0000", balanceQuantity(scenario.outputMaterialId, scenario.projectId,
                PHYSICAL_WAREHOUSE));
        assertMoney("0.00", jdbc().queryForObject("SELECT COALESCE(SUM(amount),0) FROM project_cost_ledger "
                        + "WHERE tenant_id=? AND source_id=?", BigDecimal.class, TENANT_ID, reconciliationId));
        assertEquals(3, jdbc().queryForObject("SELECT COUNT(*) FROM project_cost_ledger r "
                        + "INNER JOIN project_cost_ledger s ON s.id=r.reverse_source_id "
                        + "AND s.tenant_id=r.tenant_id WHERE r.tenant_id=? AND r.source_id=? "
                        + "AND r.reverse_flag=1 AND r.amount=-s.amount AND r.cost_type=s.cost_type",
                Integer.class, TENANT_ID, reconciliationId));
        assertReversedFlowFacts(scenario, reconciliationId);
        ProjectOutsourcingDatabaseIntegrityAssertions.assertNoOrphans(jdbc(), TENANT_ID);
    }

    @Test
    void testRepairPartialReturn() {
        Scenario scenario = repairScenario("repair-return");
        orderService.releaseOrder(scenario.orderId,
                action("release-" + scenario.token, "release repair order"), OPERATOR_ID);
        seedPhysicalInput(scenario, "4.0000");

        Long issueId = issueService.createIssue(issueRequest(scenario, "4.0000"), OPERATOR_ID);
        issueService.confirmIssue(issueId,
                action("issue-confirm-" + scenario.token, "send repair items"), OPERATOR_ID);

        ProjectOutsourcingReceiptItemDTO repaired = new ProjectOutsourcingReceiptItemDTO();
        repaired.setOrderItemId(scenario.outputItemId);
        repaired.setItemType("REPAIRED_RETURN");
        repaired.setQuantity(new BigDecimal("2.5000"));
        repaired.setTargetWarehouseCode(PHYSICAL_WAREHOUSE);
        ProjectOutsourcingReceiptCreateDTO request = new ProjectOutsourcingReceiptCreateDTO();
        request.setReceiptNo("R-" + scenario.token);
        request.setOrderId(scenario.orderId);
        request.setRequestId("receipt-create-" + scenario.token);
        request.setRemark("T10 partial repair return");
        request.setItems(new ArrayList<>(Arrays.asList(repaired)));

        Long receiptId = receiptService.createReceipt(request, OPERATOR_ID);
        receiptService.confirmReceipt(receiptId,
                action("receipt-confirm-" + scenario.token, "receive repaired items"), OPERATOR_ID);

        assertEquals("PARTIALLY_RECEIVED", text("project_outsourcing_order", "status", scenario.orderId));
        assertQuantity("1.5000", balanceQuantity(scenario.inputMaterialId, scenario.projectId,
                scenario.virtualWarehouse));
        assertQuantity("2.5000", balanceQuantity(scenario.inputMaterialId, scenario.projectId,
                PHYSICAL_WAREHOUSE));
        assertQuantity("2.5000", jdbc().queryForObject(
                "SELECT quantity FROM project_outsourcing_virtual_outflow_allocation "
                        + "WHERE tenant_id=? AND outflow_type='OUTSOURCING_RECEIPT' "
                        + "AND outflow_id=? AND deleted=0",
                BigDecimal.class, TENANT_ID, receiptId));
    }

    @Test
    void testRejectCrossProject() {
        Scenario scenario = processingScenario("cross-project");
        ProjectBaseDO otherProject = project("Other " + scenario.token);
        assertEquals(1, projectMapper.insert(otherProject));
        ProjectOutsourcingOrderSaveDTO request = order("X-" + scenario.token, otherProject.getId(),
                scenario.planId, scenario.vendorId, scenario.inputMaterialId, scenario.outputMaterialId);
        DatabaseSnapshot before = snapshot();

        assertServiceError(OUTSOURCING_PLAN_INVALID,
                () -> orderService.createOrder(request, OPERATOR_ID));

        assertSnapshotUnchanged(before);
    }

    @Test
    void testRejectUnapprovedOrWrongPlanType() {
        Scenario scenario = processingScenario("bad-plan");
        ProjectPlanApprovalDO plan = planMapper.selectById(scenario.planId);
        plan.setStatus("pending");
        assertEquals(1, planMapper.updateById(plan));
        DatabaseSnapshot unapproved = snapshot();
        ProjectOutsourcingOrderSaveDTO unapprovedRequest = order("U-" + scenario.token,
                scenario.projectId, scenario.planId, scenario.vendorId,
                scenario.inputMaterialId, scenario.outputMaterialId);
        assertServiceError(OUTSOURCING_PLAN_NOT_APPROVED,
                () -> orderService.createOrder(unapprovedRequest, OPERATOR_ID));
        assertSnapshotUnchanged(unapproved);

        plan = planMapper.selectById(scenario.planId);
        plan.setStatus("approved");
        plan.setPlanType("production");
        assertEquals(1, planMapper.updateById(plan));
        DatabaseSnapshot wrongType = snapshot();
        ProjectOutsourcingOrderSaveDTO wrongTypeRequest = order("W-" + scenario.token,
                scenario.projectId, scenario.planId, scenario.vendorId,
                scenario.inputMaterialId, scenario.outputMaterialId);
        assertServiceError(OUTSOURCING_PLAN_INVALID,
                () -> orderService.createOrder(wrongTypeRequest, OPERATOR_ID));
        assertSnapshotUnchanged(wrongType);
    }

    @Test
    void testRejectInsufficientStock() {
        Scenario scenario = processingScenario("no-stock");
        orderService.releaseOrder(scenario.orderId,
                action("release-" + scenario.token, "release order"), OPERATOR_ID);
        seedPhysicalInput(scenario, "5.0000");
        Long issueId = issueService.createIssue(issueRequest(scenario, "10.0000"), OPERATOR_ID);
        DatabaseSnapshot before = snapshot();

        assertServiceError(OUTSOURCING_STOCK_NOT_ENOUGH, () -> issueService.confirmIssue(issueId,
                action("issue-confirm-" + scenario.token, "must reject insufficient stock"), OPERATOR_ID));

        assertSnapshotUnchanged(before);
    }

    @Test
    void testRejectOverReceipt() {
        Scenario scenario = processingScenario("over-receipt");
        orderService.releaseOrder(scenario.orderId,
                action("release-" + scenario.token, "release order"), OPERATOR_ID);
        seedPhysicalInput(scenario, "10.0000");
        Long issueId = issueService.createIssue(issueRequest(scenario, "10.0000"), OPERATOR_ID);
        issueService.confirmIssue(issueId,
                action("issue-confirm-" + scenario.token, "send input"), OPERATOR_ID);
        ProjectOutsourcingReceiptCreateDTO request = receiptRequest(scenario, onlyIssueItemId(issueId));
        request.getItems().stream().filter(item -> "PROCESSED_OUTPUT".equals(item.getItemType()))
                .findFirst().orElseThrow(AssertionError::new).setQuantity(new BigDecimal("3.0000"));
        Long receiptId = receiptService.createReceipt(request, OPERATOR_ID);
        DatabaseSnapshot before = snapshot();

        assertServiceError(OUTSOURCING_QUANTITY_EXCEEDED, () -> receiptService.confirmReceipt(receiptId,
                action("receipt-confirm-" + scenario.token, "must reject over receipt"), OPERATOR_ID));

        assertSnapshotUnchanged(before);
    }

    @Test
    void testRejectUnbalancedLoss() {
        Scenario scenario = processingScenario("bad-loss");
        orderService.releaseOrder(scenario.orderId,
                action("release-" + scenario.token, "release order"), OPERATOR_ID);
        seedPhysicalInput(scenario, "10.0000");
        Long issueId = issueService.createIssue(issueRequest(scenario, "10.0000"), OPERATOR_ID);
        issueService.confirmIssue(issueId,
                action("issue-confirm-" + scenario.token, "send input"), OPERATOR_ID);
        Long receiptId = receiptService.createReceipt(receiptRequest(scenario, onlyIssueItemId(issueId)), OPERATOR_ID);
        receiptService.confirmReceipt(receiptId,
                action("receipt-confirm-" + scenario.token, "receive partial output"), OPERATOR_ID);
        ProjectOutsourcingReconciliationCreateDTO request = reconciliationRequest(scenario);
        request.setLosses(new ArrayList<>(Arrays.asList(
                loss(scenario.inputItemId, "1.0000", "COMPANY", "incomplete loss"))));
        Long reconciliationId = reconciliationService.createReconciliation(request, OPERATOR_ID);
        DatabaseSnapshot before = snapshot();

        assertServiceError(OUTSOURCING_SETTLEMENT_INVALID,
                () -> reconciliationService.confirmReconciliation(reconciliationId,
                        action("reconciliation-confirm-" + scenario.token,
                                "must reject unbalanced loss"), OPERATOR_ID));

        assertSnapshotUnchanged(before);
    }

    @Test
    void testRejectDifferentPayloadForSameRequest() {
        Scenario scenario = processingScenario("dedup-conflict");
        orderService.releaseOrder(scenario.orderId,
                action("release-" + scenario.token, "release order"), OPERATOR_ID);
        seedPhysicalInput(scenario, "10.0000");
        ProjectOutsourcingIssueCreateDTO first = issueRequest(scenario, "4.0000");
        Long issueId = issueService.createIssue(first, OPERATOR_ID);
        assertNotNull(issueId);
        ProjectOutsourcingIssueCreateDTO conflicting = issueRequest(scenario, "5.0000");
        DatabaseSnapshot before = snapshot();

        assertServiceError(OUTSOURCING_IDEMPOTENCY_CONFLICT,
                () -> issueService.createIssue(conflicting, OPERATOR_ID));

        assertSnapshotUnchanged(before);

        ProjectOutsourcingActionDTO issueDelete = action("issue-delete-replay-" + scenario.token,
                "delete issue draft");
        issueService.deleteIssue(issueId, issueDelete, OPERATOR_ID);
        DatabaseSnapshot afterIssueDelete = snapshot();
        issueService.deleteIssue(issueId, issueDelete, OPERATOR_ID);
        assertSnapshotUnchanged(afterIssueDelete);
        assertEquals(1, jdbc().queryForObject("SELECT COUNT(*) FROM project_outsourcing_issue "
                + "WHERE tenant_id=? AND id=? AND deleted=b'1'", Integer.class, TENANT_ID, issueId));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='DELETE_ISSUE' AND status='SUCCEEDED'", issueDelete.getRequestId()));
        assertEquals(1, count("project_operation_log", "object_code='project_outsourcing_issue' "
                + "AND biz_id=? AND action_type='outsourcing_issue_delete'", issueId));
        DatabaseSnapshot beforeIssueDeleteConflict = snapshot();
        assertServiceError(OUTSOURCING_IDEMPOTENCY_CONFLICT, () -> issueService.deleteIssue(issueId,
                action("issue-delete-replay-" + scenario.token, "different issue delete payload"), OPERATOR_ID));
        assertSnapshotUnchanged(beforeIssueDeleteConflict);

        ProjectOutsourcingIssueCreateDTO receiptIssue = issueRequest(scenario, "10.0000");
        receiptIssue.setIssueNo("I-RECEIPT-" + scenario.token);
        receiptIssue.setRequestId("issue-create-receipt-replay-" + scenario.token);
        Long receiptIssueId = issueService.createIssue(receiptIssue, OPERATOR_ID);
        issueService.confirmIssue(receiptIssueId,
                action("receipt-replay-issue-confirm-" + scenario.token, "prepare receipt replay"), OPERATOR_ID);
        Long receiptId = receiptService.createReceipt(
                receiptRequest(scenario, onlyIssueItemId(receiptIssueId)), OPERATOR_ID);
        ProjectOutsourcingActionDTO receiptDelete = action("receipt-delete-replay-" + scenario.token,
                "delete receipt draft");
        receiptService.deleteReceipt(receiptId, receiptDelete, OPERATOR_ID);
        DatabaseSnapshot afterReceiptDelete = snapshot();
        receiptService.deleteReceipt(receiptId, receiptDelete, OPERATOR_ID);
        assertSnapshotUnchanged(afterReceiptDelete);
        assertEquals(1, jdbc().queryForObject("SELECT COUNT(*) FROM project_outsourcing_receipt "
                + "WHERE tenant_id=? AND id=? AND deleted=b'1'", Integer.class, TENANT_ID, receiptId));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='DELETE_RECEIPT' AND status='SUCCEEDED'", receiptDelete.getRequestId()));
        assertEquals(1, count("project_operation_log", "object_code='project_outsourcing_receipt' "
                + "AND biz_id=? AND action_type='outsourcing_receipt_delete'", receiptId));
        DatabaseSnapshot beforeReceiptDeleteConflict = snapshot();
        assertServiceError(OUTSOURCING_IDEMPOTENCY_CONFLICT, () -> receiptService.deleteReceipt(receiptId,
                action("receipt-delete-replay-" + scenario.token, "different receipt delete payload"), OPERATOR_ID));
        assertSnapshotUnchanged(beforeReceiptDeleteConflict);

        Long reconciliationId = reconciliationService.createReconciliation(
                reconciliationRequest(scenario), OPERATOR_ID);
        ProjectOutsourcingActionDTO reconciliationDelete = action(
                "reconciliation-delete-replay-" + scenario.token, "delete reconciliation draft");
        reconciliationService.deleteReconciliation(reconciliationId, reconciliationDelete, OPERATOR_ID);
        DatabaseSnapshot afterReconciliationDelete = snapshot();
        reconciliationService.deleteReconciliation(reconciliationId, reconciliationDelete, OPERATOR_ID);
        assertSnapshotUnchanged(afterReconciliationDelete);
        assertEquals(1, jdbc().queryForObject("SELECT COUNT(*) FROM project_outsourcing_reconciliation "
                        + "WHERE tenant_id=? AND id=? AND deleted=b'1'",
                Integer.class, TENANT_ID, reconciliationId));
        assertEquals(1, count("project_outsourcing_command_dedup",
                "request_id=? AND action='DELETE_RECONCILIATION' AND status='SUCCEEDED'",
                reconciliationDelete.getRequestId()));
        assertEquals(1, count("project_operation_log", "object_code='project_outsourcing_reconciliation' "
                + "AND biz_id=? AND action_type='outsourcing_reconciliation_delete'", reconciliationId));
        DatabaseSnapshot beforeReconciliationDeleteConflict = snapshot();
        assertServiceError(OUTSOURCING_IDEMPOTENCY_CONFLICT,
                () -> reconciliationService.deleteReconciliation(reconciliationId,
                        action("reconciliation-delete-replay-" + scenario.token,
                                "different reconciliation delete payload"), OPERATOR_ID));
        assertSnapshotUnchanged(beforeReconciliationDeleteConflict);
    }

    @Test
    void testRejectUnauthorizedProject() {
        Scenario releaseScenario = processingScenario("no-project-auth");
        Scenario commandScenario = processingScenario("no-project-command");
        orderService.releaseOrder(commandScenario.orderId,
                action("release-" + commandScenario.token, "prepare permission checks"), OPERATOR_ID);
        seedPhysicalInput(commandScenario, "10.0000");
        Long issueId = issueService.createIssue(issueRequest(commandScenario, "10.0000"), OPERATOR_ID);
        issueService.confirmIssue(issueId,
                action("issue-confirm-" + commandScenario.token, "prepare permission checks"), OPERATOR_ID);
        Long receiptId = receiptService.createReceipt(
                receiptRequest(commandScenario, onlyIssueItemId(issueId)), OPERATOR_ID);
        Long reconciliationId = reconciliationService.createReconciliation(
                reconciliationRequest(commandScenario), OPERATOR_ID);
        LoginUser loginUser = noProjectPermissionLoginUser();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null));
        DatabaseSnapshot before = snapshot();
        try {
            assertServiceError(OUTSOURCING_ORDER_NOT_EXISTS, () -> orderService.releaseOrder(releaseScenario.orderId,
                    action("release-" + releaseScenario.token, "must reject hidden project"), OPERATOR_ID));
            assertServiceError(OUTSOURCING_RECEIPT_NOT_EXISTS, () -> receiptService.confirmReceipt(receiptId,
                    action("receipt-confirm-hidden-" + commandScenario.token,
                            "must reject hidden receipt"), OPERATOR_ID));
            assertServiceError(OUTSOURCING_RECONCILIATION_NOT_EXISTS,
                    () -> reconciliationService.confirmReconciliation(reconciliationId,
                            action("reconciliation-confirm-hidden-" + commandScenario.token,
                                    "must reject hidden reconciliation"), OPERATOR_ID));
            assertServiceError(OUTSOURCING_ISSUE_NOT_EXISTS, () -> issueService.reverseIssue(issueId,
                    action("issue-reverse-hidden-" + commandScenario.token,
                            "must reject hidden issue"), OPERATOR_ID));
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertSnapshotUnchanged(before);

        DatabaseSnapshot crossTenantBefore = snapshot(TENANT_ID, ATTACKER_TENANT_ID);
        TenantContextHolder.setTenantId(ATTACKER_TENANT_ID);
        try {
            assertServiceError(OUTSOURCING_ORDER_NOT_EXISTS, () -> orderService.releaseOrder(releaseScenario.orderId,
                    action("release-cross-tenant-" + releaseScenario.token,
                            "must reject other tenant"), OPERATOR_ID));
            assertServiceError(OUTSOURCING_RECEIPT_NOT_EXISTS, () -> receiptService.confirmReceipt(receiptId,
                    action("receipt-confirm-cross-tenant-" + commandScenario.token,
                            "must reject other tenant receipt"), OPERATOR_ID));
            assertServiceError(OUTSOURCING_RECONCILIATION_NOT_EXISTS,
                    () -> reconciliationService.confirmReconciliation(reconciliationId,
                            action("reconciliation-confirm-cross-tenant-" + commandScenario.token,
                                    "must reject other tenant reconciliation"), OPERATOR_ID));
            assertServiceError(OUTSOURCING_ISSUE_NOT_EXISTS, () -> issueService.reverseIssue(issueId,
                    action("issue-reverse-cross-tenant-" + commandScenario.token,
                            "must reject other tenant issue"), OPERATOR_ID));
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }
        assertSnapshotUnchanged(crossTenantBefore);
    }

    @Test
    void testRejectUnauthorizedRoleAction() {
        Scenario scenario = processingScenario("no-action-auth");
        LoginUser loginUser = new LoginUser().setId(OPERATOR_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(TENANT_ID);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null));
        when(permissionApi.hasAnyPermissions(OPERATOR_ID,
                "project:outsourcing-order:release")).thenReturn(false);
        DatabaseSnapshot before = snapshot();
        ProjectOutsourcingActionReqVO request = new ProjectOutsourcingActionReqVO();
        request.setRequestId("release-" + scenario.token);
        request.setReason("must reject unauthorized controller action");

        assertThrows(AccessDeniedException.class,
                () -> orderController.releaseOrder(scenario.orderId, request));

        verify(permissionApi).hasAnyPermissions(OPERATOR_ID, "project:outsourcing-order:release");
        assertSnapshotUnchanged(before);
        assertEquals("DRAFT", text("project_outsourcing_order", "status", scenario.orderId));
    }

    @Test
    void testRejectWrongReversalOrder() {
        ConfirmedScenario confirmed = confirmedProcessingScenario("wrong-reverse");
        DatabaseSnapshot before = snapshot();

        assertServiceError(OUTSOURCING_REVERSAL_ORDER_INVALID,
                () -> receiptService.reverseReceipt(confirmed.receiptId,
                        action("receipt-reverse-" + confirmed.scenario.token,
                                "must reverse reconciliation first"), OPERATOR_ID));

        assertSnapshotUnchanged(before);
    }

    @Test
    void testRejectReversalAfterTargetConsumption() {
        ConfirmedScenario confirmed = confirmedProcessingScenario("target-used");
        reconciliationService.reverseReconciliation(confirmed.reconciliationId,
                action("reconciliation-reverse-" + confirmed.scenario.token,
                        "open receipt reversal"), OPERATOR_ID);
        consumeProducedStock(confirmed.scenario);
        DatabaseSnapshot before = snapshot();

        assertServiceError(OUTSOURCING_STOCK_NOT_ENOUGH,
                () -> receiptService.reverseReceipt(confirmed.receiptId,
                        action("receipt-reverse-" + confirmed.scenario.token,
                                "must reject consumed output"), OPERATOR_ID));

        assertSnapshotUnchanged(before);
    }

    private ConfirmedScenario confirmedProcessingScenario(String name) {
        Scenario scenario = processingScenario(name);
        orderService.releaseOrder(scenario.orderId,
                action("release-" + scenario.token, "release order"), OPERATOR_ID);
        seedPhysicalInput(scenario, "10.0000");
        Long issueId = issueService.createIssue(issueRequest(scenario, "10.0000"), OPERATOR_ID);
        issueService.confirmIssue(issueId,
                action("issue-confirm-" + scenario.token, "send input"), OPERATOR_ID);
        Long receiptId = receiptService.createReceipt(
                receiptRequest(scenario, onlyIssueItemId(issueId)), OPERATOR_ID);
        receiptService.confirmReceipt(receiptId,
                action("receipt-confirm-" + scenario.token, "receive output"), OPERATOR_ID);
        Long reconciliationId = reconciliationService.createReconciliation(
                reconciliationRequest(scenario), OPERATOR_ID);
        reconciliationService.confirmReconciliation(reconciliationId,
                action("reconciliation-confirm-" + scenario.token, "settle order"), OPERATOR_ID);
        return new ConfirmedScenario(scenario, receiptId, reconciliationId);
    }

    private void consumeProducedStock(Scenario scenario) {
        BigDecimal unitPrice = jdbc().queryForObject("SELECT unit_price FROM project_stock_ledger "
                        + "WHERE tenant_id=? AND material_id=? AND project_id=? AND warehouse_code=? "
                        + "AND direction='IN' AND reverse_flag=0 ORDER BY id DESC LIMIT 1",
                BigDecimal.class, TENANT_ID, scenario.outputMaterialId,
                scenario.projectId, PHYSICAL_WAREHOUSE);
        BigDecimal quantity = new BigDecimal("2.0000");
        String requestToken = token("consume-output");
        stockPostingService.postBatch(ProjectStockBatchPostReqDTO.builder()
                .requestId(requestToken).action("POST")
                .bizType("OUTSOURCING_TEST_CONSUMPTION")
                .bizId((long) requestToken.hashCode() & 0x7fffffffL)
                .mutations(Collections.singletonList(ProjectStockMutationDTO.builder()
                        .materialId(scenario.outputMaterialId).projectId(scenario.projectId)
                        .warehouseCode(PHYSICAL_WAREHOUSE).warehouseName("Main warehouse")
                        .direction("OUT").quantity(quantity).unit("piece")
                        .unitPrice(unitPrice).amount(unitPrice.multiply(quantity))
                        .idempotencyKey(requestToken + "-ledger")
                        .existingScopeRequired(true).build())).build());
    }

    private LoginUser noProjectPermissionLoginUser() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.emptySet()).setSelf(false);
        LoginUser loginUser = new LoginUser().setId(OPERATOR_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(TENANT_ID);
        loginUser.setContext(ProjectResourceDataPermissionRule.class.getSimpleName(), permission);
        return loginUser;
    }

    private Scenario processingScenario(String name) {
        String token = token(name);
        ProjectBaseDO project = project("Project " + token);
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
        Long inputItemId = itemByRole(items, "INPUT").getId();
        Long outputItemId = itemByRole(items, "OUTPUT").getId();
        return new Scenario(token, project.getId(), plan.getId(), vendorId, orderId,
                input.getId(), output.getId(), inputItemId, outputItemId);
    }

    private Scenario repairScenario(String name) {
        String token = token(name);
        ProjectBaseDO project = project("Repair " + token);
        assertEquals(1, projectMapper.insert(project));
        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder().planNo("PLAN-" + token)
                .projectId(project.getId()).planType("outsourcing").status("approved")
                .applicantUserId(OPERATOR_ID).applicantDeptId(980L)
                .approveTime(LocalDateTime.now()).build();
        plan.setTenantId(TENANT_ID);
        assertEquals(1, planMapper.insert(plan));
        ProjectMaterialDO material = material("REPAIR-" + token, "Repair item " + token, "20.00");
        assertEquals(1, materialMapper.insert(material));
        Long vendorId = vendorService.createVendor(vendor("V-" + token, "Vendor " + token), OPERATOR_ID);

        ProjectOutsourcingOrderItemDTO input = orderItem("INPUT", material.getId(), "4.0000",
                "REPAIRED_RETURN", "0.00", "0.1300");
        input.setId(1L);
        ProjectOutsourcingOrderItemDTO output = orderItem("OUTPUT", material.getId(), "4.0000",
                "FIXED", "40.00", "0.1300");
        output.setReturnOfItemId(1L);
        ProjectOutsourcingOrderSaveDTO request = new ProjectOutsourcingOrderSaveDTO();
        request.setOrderNo("O-" + token);
        request.setProjectId(project.getId());
        request.setPlanApprovalId(plan.getId());
        request.setVendorId(vendorId);
        request.setOrderType("REPAIR");
        request.setPlannedStartDate(LocalDate.of(2026, 7, 28));
        request.setPlannedEndDate(LocalDate.of(2026, 8, 28));
        request.setRemark("T10 repair order");
        request.setItems(new ArrayList<>(Arrays.asList(input, output)));
        Long orderId = orderService.createOrder(request, OPERATOR_ID);
        List<ProjectOutsourcingOrderItemDO> items = orderItemMapper.selectList(
                ProjectOutsourcingOrderItemDO::getOrderId, orderId);
        Long inputItemId = itemByRole(items, "INPUT").getId();
        Long outputItemId = itemByRole(items, "OUTPUT").getId();
        return new Scenario(token, project.getId(), plan.getId(), vendorId, orderId,
                material.getId(), material.getId(), inputItemId, outputItemId);
    }

    private ProjectBaseDO project(String name) {
        String code = token("project");
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("P-" + code)
                .projectName(name).ownerUserId(OPERATOR_ID).ownerDeptId(980L).build();
        project.setTenantId(TENANT_ID);
        return project;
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
        request.setRemark("T10 vendor");
        return request;
    }

    private ProjectOutsourcingOrderSaveDTO order(String orderNo, Long projectId, Long planId,
                                                  Long vendorId, Long inputId, Long outputId) {
        ProjectOutsourcingOrderSaveDTO request = new ProjectOutsourcingOrderSaveDTO();
        request.setOrderNo(orderNo);
        request.setProjectId(projectId);
        request.setPlanApprovalId(planId);
        request.setVendorId(vendorId);
        request.setOrderType("PROCESSING");
        request.setPlannedStartDate(LocalDate.of(2026, 7, 28));
        request.setPlannedEndDate(LocalDate.of(2026, 8, 28));
        request.setRemark("T10 processing order");
        request.setItems(new ArrayList<>(Arrays.asList(
                orderItem("INPUT", inputId, "10.0000", "FIXED", "0.00", "0.1300"),
                orderItem("OUTPUT", outputId, "2.0000", "PROCESSED_OUTPUT", "100.00", "0.1300"))));
        return request;
    }

    private ProjectOutsourcingOrderItemDTO orderItem(String role, Long materialId, String quantity,
                                                       String basis, String price, String taxRate) {
        ProjectOutsourcingOrderItemDTO item = new ProjectOutsourcingOrderItemDTO();
        item.setItemRole(role);
        item.setMaterialId(materialId);
        item.setPlannedQuantity(new BigDecimal(quantity));
        item.setSettlementBasis(basis);
        item.setTaxIncludedUnitPrice(new BigDecimal(price));
        item.setTaxRate(new BigDecimal(taxRate));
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

    private ProjectOutsourcingIssueCreateDTO issueRequest(Scenario scenario, String quantity) {
        ProjectOutsourcingIssueItemDTO item = new ProjectOutsourcingIssueItemDTO();
        item.setOrderItemId(scenario.inputItemId);
        item.setQuantity(new BigDecimal(quantity));
        item.setSourceWarehouseCode(PHYSICAL_WAREHOUSE);
        ProjectOutsourcingIssueCreateDTO request = new ProjectOutsourcingIssueCreateDTO();
        request.setIssueNo("I-" + scenario.token);
        request.setOrderId(scenario.orderId);
        request.setRequestId("issue-create-" + scenario.token);
        request.setRemark("T10 issue");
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
        request.setRemark("T10 partial receipt");
        request.setItems(new ArrayList<>(Arrays.asList(output, consumed, returned)));
        return request;
    }

    private ProjectOutsourcingReconciliationCreateDTO reconciliationRequest(Scenario scenario) {
        ProjectOutsourcingReconciliationCreateDTO request = new ProjectOutsourcingReconciliationCreateDTO();
        request.setReconciliationNo("RC-" + scenario.token);
        request.setOrderId(scenario.orderId);
        request.setRequestId("reconciliation-create-" + scenario.token);
        request.setRemark("T10 settlement");
        request.setLosses(new ArrayList<>(Arrays.asList(
                loss(scenario.inputItemId, "1.0000", "COMPANY", "company loss"),
                loss(scenario.inputItemId, "1.0000", "VENDOR", "vendor loss"))));
        request.setAdjustmentAmount(new BigDecimal("1.00"));
        request.setAdjustmentReason("T10 adjustment");
        return request;
    }

    private ProjectOutsourcingReconciliationLossDTO loss(Long orderItemId, String quantity,
                                                           String responsibility, String reason) {
        ProjectOutsourcingReconciliationLossDTO loss = new ProjectOutsourcingReconciliationLossDTO();
        loss.setOrderItemId(orderItemId);
        loss.setQuantity(new BigDecimal(quantity));
        loss.setResponsibility(responsibility);
        loss.setReason(reason);
        return loss;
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

    private BigDecimal balanceQuantity(Long materialId, Long projectId, String warehouseCode) {
        return jdbc().queryForObject("SELECT current_qty FROM project_stock_balance WHERE tenant_id=? "
                        + "AND material_id=? AND project_id=? AND warehouse_code=? AND deleted=0",
                BigDecimal.class, TENANT_ID, materialId, projectId, warehouseCode);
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

    private void assertConfirmedFlowFacts(Scenario scenario, Long issueId, Long receiptId,
                                          Long reconciliationId) {
        Map<String, Object> summary = jdbc().queryForMap("SELECT service_gross_amount, service_net_amount, "
                        + "service_tax_amount, company_loss_cost, vendor_loss_deduction, adjustment_amount, "
                        + "payable_amount FROM project_outsourcing_reconciliation WHERE tenant_id=? AND id=?",
                TENANT_ID, reconciliationId);
        assertMoney("200.00", decimal(summary, "service_gross_amount"));
        assertMoney("199.74", decimal(summary, "service_net_amount"));
        assertMoney("0.26", decimal(summary, "service_tax_amount"));
        assertMoney("10.00", decimal(summary, "company_loss_cost"));
        assertMoney("10.00", decimal(summary, "vendor_loss_deduction"));
        assertMoney("1.00", decimal(summary, "adjustment_amount"));
        assertMoney("191.00", decimal(summary, "payable_amount"));

        assertMoney("200.00", moneySum("project_outsourcing_reconciliation_charge", "gross_amount",
                "reconciliation_id=? AND charge_type='SERVICE_FEE'", reconciliationId));
        assertMoney("199.74", moneySum("project_outsourcing_reconciliation_charge", "net_amount",
                "reconciliation_id=? AND charge_type='SERVICE_FEE'", reconciliationId));
        assertMoney("0.26", moneySum("project_outsourcing_reconciliation_charge", "tax_amount",
                "reconciliation_id=? AND charge_type='SERVICE_FEE'", reconciliationId));
        assertMoney("10.00", moneySum("project_outsourcing_reconciliation_loss", "amount",
                "reconciliation_id=? AND responsibility='COMPANY'", reconciliationId));
        assertMoney("10.00", moneySum("project_outsourcing_reconciliation_loss", "amount",
                "reconciliation_id=? AND responsibility='VENDOR'", reconciliationId));
        assertMoney("199.74", moneySum("project_cost_ledger", "amount",
                "source_id=? AND source_type='outsourcing_reconciliation' "
                        + "AND cost_type='outsourcing_service'", reconciliationId));
        assertMoney("10.00", moneySum("project_cost_ledger", "amount",
                "source_id=? AND source_type='outsourcing_reconciliation' "
                        + "AND cost_type='outsourcing_loss'", reconciliationId));
        assertMoney("1.00", moneySum("project_cost_ledger", "amount",
                "source_id=? AND source_type='outsourcing_reconciliation' "
                        + "AND cost_type='outsourcing_adjustment'", reconciliationId));

        assertEquals(2, count("project_stock_ledger",
                "biz_type='OUTSOURCING_ISSUE' AND biz_id=? AND reverse_flag=0", issueId));
        assertEquals(4, count("project_stock_ledger",
                "biz_type='OUTSOURCING_RECEIPT' AND biz_id=? AND reverse_flag=0", receiptId));
        assertEquals(2, count("project_stock_ledger",
                "biz_type='OUTSOURCING_RECONCILIATION' AND biz_id=? AND reverse_flag=0", reconciliationId));
        assertStockLedgerArithmetic(scenario.projectId);
        assertStockPath(scenario.inputMaterialId, scenario.projectId, PHYSICAL_WAREHOUSE,
                "-10.0000/10.0000/0.0000", "2.0000/0.0000/2.0000");
        assertStockPath(scenario.outputMaterialId, scenario.projectId, PHYSICAL_WAREHOUSE,
                "2.0000/0.0000/2.0000");
        assertStockPath(scenario.inputMaterialId, scenario.projectId, scenario.virtualWarehouse,
                "10.0000/0.0000/10.0000", "-6.0000/10.0000/4.0000",
                "-2.0000/4.0000/2.0000", "-1.0000/2.0000/1.0000",
                "-1.0000/1.0000/0.0000");

        assertEquals(1, count("project_operation_log",
                "object_code='project_outsourcing_vendor' AND biz_id=? "
                        + "AND action_type='outsourcing_vendor_create'", scenario.vendorId));
        for (String actionType : Arrays.asList("outsourcing_order_create", "outsourcing_order_release",
                "outsourcing_issue_create", "outsourcing_issue_confirm",
                "outsourcing_receipt_create", "outsourcing_receipt_confirm",
                "outsourcing_reconciliation_create", "outsourcing_reconciliation_update",
                "outsourcing_reconciliation_confirm")) {
            assertEquals(1, count("project_operation_log", "project_id=? AND action_type=?",
                    scenario.projectId, actionType), actionType);
        }
    }

    private void assertReversedFlowFacts(Scenario scenario, Long reconciliationId) {
        assertStockLedgerArithmetic(scenario.projectId);
        assertEquals(8, count("project_stock_ledger", "project_id=? AND reverse_flag=0", scenario.projectId));
        assertEquals(8, count("project_stock_ledger", "project_id=? AND reverse_flag=1", scenario.projectId));
        assertEquals(8, jdbc().queryForObject("SELECT COUNT(*) FROM project_stock_ledger r "
                        + "JOIN project_stock_ledger s ON s.id=r.reverse_source_id AND s.tenant_id=r.tenant_id "
                        + "WHERE r.tenant_id=? AND r.project_id=? AND r.reverse_flag=1 "
                        + "AND s.reverse_flag=0 AND r.material_id=s.material_id "
                        + "AND r.project_id=s.project_id AND r.warehouse_code=s.warehouse_code "
                        + "AND r.change_qty=-s.change_qty AND r.amount=s.amount",
                Integer.class, TENANT_ID, scenario.projectId));
        assertEquals(0, jdbc().queryForObject("SELECT COUNT(*) FROM (SELECT reverse_source_id "
                        + "FROM project_stock_ledger WHERE tenant_id=? AND project_id=? "
                        + "AND reverse_flag=1 GROUP BY reverse_source_id HAVING COUNT(*)<>1) x",
                Integer.class, TENANT_ID, scenario.projectId));
        assertEquals(3, count("project_cost_ledger",
                "source_id=? AND source_type='outsourcing_reconciliation_reverse' AND reverse_flag=1",
                reconciliationId));
        assertEquals(0, jdbc().queryForObject("SELECT COUNT(*) FROM (SELECT reverse_source_id "
                        + "FROM project_cost_ledger WHERE tenant_id=? AND source_id=? AND reverse_flag=1 "
                        + "GROUP BY reverse_source_id HAVING COUNT(*)<>1) x",
                Integer.class, TENANT_ID, reconciliationId));
        assertCompleteStockPath(scenario.inputMaterialId, scenario.projectId, PHYSICAL_WAREHOUSE,
                "-10.0000/10.0000/0.0000", "2.0000/0.0000/2.0000",
                "-2.0000/2.0000/0.0000", "10.0000/0.0000/10.0000");
        assertCompleteStockPath(scenario.outputMaterialId, scenario.projectId, PHYSICAL_WAREHOUSE,
                "2.0000/0.0000/2.0000", "-2.0000/2.0000/0.0000");
        assertCompleteStockPath(scenario.inputMaterialId, scenario.projectId, scenario.virtualWarehouse,
                "10.0000/0.0000/10.0000", "-6.0000/10.0000/4.0000",
                "-2.0000/4.0000/2.0000", "-1.0000/2.0000/1.0000",
                "-1.0000/1.0000/0.0000", "1.0000/0.0000/1.0000",
                "1.0000/1.0000/2.0000", "6.0000/2.0000/8.0000",
                "2.0000/8.0000/10.0000", "-10.0000/10.0000/0.0000");
        for (String actionType : Arrays.asList("outsourcing_reconciliation_reverse",
                "outsourcing_receipt_reverse", "outsourcing_issue_reverse")) {
            assertEquals(1, count("project_operation_log", "project_id=? AND action_type=?",
                    scenario.projectId, actionType), actionType);
        }
        assertEquals(13, jdbc().queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=? "
                        + "AND (project_id=? OR (object_code='project_outsourcing_vendor' AND biz_id=?))",
                Integer.class, TENANT_ID, scenario.projectId, scenario.vendorId));
    }

    private BigDecimal moneySum(String table, String column, String predicate, Object... args) {
        Object[] values = new Object[args.length + 1];
        values[0] = TENANT_ID;
        System.arraycopy(args, 0, values, 1, args.length);
        return jdbc().queryForObject("SELECT COALESCE(SUM(" + column + "),0) FROM " + table
                + " WHERE tenant_id=? AND " + predicate, BigDecimal.class, values);
    }

    private BigDecimal decimal(Map<String, Object> row, String column) {
        Object value = row.get(column);
        assertTrue(value instanceof BigDecimal, column + " is not decimal: " + value);
        return (BigDecimal) value;
    }

    private void assertStockLedgerArithmetic(Long projectId) {
        List<Map<String, Object>> rows = jdbc().queryForList("SELECT change_qty, before_qty, after_qty "
                + "FROM project_stock_ledger WHERE tenant_id=? AND project_id=? ORDER BY id",
                TENANT_ID, projectId);
        assertTrue(!rows.isEmpty());
        for (Map<String, Object> row : rows) {
            BigDecimal change = decimal(row, "change_qty");
            BigDecimal before = decimal(row, "before_qty");
            BigDecimal after = decimal(row, "after_qty");
            assertQuantity(after.toPlainString(), before.add(change));
        }
    }

    private void assertStockPath(Long materialId, Long projectId, String warehouseCode, String... expected) {
        List<Map<String, Object>> rows = jdbc().queryForList("SELECT change_qty, before_qty, after_qty "
                        + "FROM project_stock_ledger WHERE tenant_id=? AND material_id=? AND project_id=? "
                        + "AND warehouse_code=? AND reverse_flag=0 ORDER BY id",
                TENANT_ID, materialId, projectId, warehouseCode);
        assertEquals(expected.length, rows.size(), warehouseCode);
        for (int index = 0; index < expected.length; index++) {
            String[] quantities = expected[index].split("/");
            assertQuantity(quantities[0], decimal(rows.get(index), "change_qty"));
            assertQuantity(quantities[1], decimal(rows.get(index), "before_qty"));
            assertQuantity(quantities[2], decimal(rows.get(index), "after_qty"));
        }
    }

    private void assertCompleteStockPath(Long materialId, Long projectId, String warehouseCode,
                                         String... expected) {
        List<Map<String, Object>> rows = jdbc().queryForList("SELECT change_qty, before_qty, after_qty "
                        + "FROM project_stock_ledger WHERE tenant_id=? AND material_id=? AND project_id=? "
                        + "AND warehouse_code=? ORDER BY id",
                TENANT_ID, materialId, projectId, warehouseCode);
        assertEquals(expected.length, rows.size(), warehouseCode);
        for (int index = 0; index < expected.length; index++) {
            String[] quantities = expected[index].split("/");
            assertQuantity(quantities[0], decimal(rows.get(index), "change_qty"));
            assertQuantity(quantities[1], decimal(rows.get(index), "before_qty"));
            assertQuantity(quantities[2], decimal(rows.get(index), "after_qty"));
        }
    }

    private DatabaseSnapshot snapshot(Long... tenantIds) {
        Long[] selectedTenantIds = tenantIds.length == 0 ? new Long[]{TENANT_ID} : tenantIds;
        String placeholders = String.join(",", Collections.nCopies(selectedTenantIds.length, "?"));
        Map<String, List<Map<String, Object>>> rows = new LinkedHashMap<>();
        for (String table : Arrays.asList(
                "project_outsourcing_order", "project_outsourcing_order_item",
                "project_outsourcing_issue", "project_outsourcing_issue_item",
                "project_outsourcing_receipt", "project_outsourcing_receipt_item",
                "project_outsourcing_receipt_consumption_mapping",
                "project_outsourcing_virtual_outflow_allocation",
                "project_outsourcing_output_cost_allocation",
                "project_outsourcing_reconciliation", "project_outsourcing_reconciliation_charge",
                "project_outsourcing_reconciliation_loss",
                "project_outsourcing_reconciliation_cancel_snapshot",
                "project_outsourcing_command_dedup", "project_stock_balance",
                "project_stock_ledger", "project_cost_ledger", "project_operation_log")) {
            rows.put(table, jdbc().queryForList(
                    "SELECT * FROM " + table + " WHERE tenant_id IN (" + placeholders
                            + ") ORDER BY tenant_id,id", (Object[]) selectedTenantIds));
        }
        return new DatabaseSnapshot(Arrays.asList(selectedTenantIds), rows);
    }

    private void assertSnapshotUnchanged(DatabaseSnapshot expected) {
        assertEquals(expected.rows, snapshot(expected.tenantIds.toArray(new Long[0])).rows);
    }

    private void assertServiceError(ErrorCode expected, Runnable action) {
        ServiceException failure = assertThrows(ServiceException.class, action::run);
        assertEquals(expected.getCode(), failure.getCode(), failure.getMessage());
    }

    private JdbcTemplate jdbc() {
        return new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
    }

    private void assertQuantity(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private String token(String value) {
        String prefix = value.substring(0, Math.min(12, value.length()));
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    static class TenantDatabaseTestConfiguration {

        @Bean("ss")
        SecurityFrameworkService securityFrameworkService(PermissionCommonApi permissionApi) {
            return new SecurityFrameworkServiceImpl(permissionApi);
        }

        @Bean
        static BeanFactoryPostProcessor tenantInterceptorBeforeSqlSessionFactory() {
            return beanFactory -> beanFactory.getBeanDefinition("sqlSessionFactory")
                    .setDependsOn("tenantLineInnerInterceptor", "dataPermissionRuleHandler");
        }

        @Bean
        TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }
    }

    private static final class Scenario {
        private final String token;
        private final Long projectId;
        private final Long planId;
        private final Long vendorId;
        private final Long orderId;
        private final Long inputMaterialId;
        private final Long outputMaterialId;
        private final Long inputItemId;
        private final Long outputItemId;
        private final String virtualWarehouse;

        private Scenario(String token, Long projectId, Long planId, Long vendorId, Long orderId,
                         Long inputMaterialId, Long outputMaterialId, Long inputItemId, Long outputItemId) {
            this.token = token;
            this.projectId = projectId;
            this.planId = planId;
            this.vendorId = vendorId;
            this.orderId = orderId;
            this.inputMaterialId = inputMaterialId;
            this.outputMaterialId = outputMaterialId;
            this.inputItemId = inputItemId;
            this.outputItemId = outputItemId;
            this.virtualWarehouse = "outsourcing:" + vendorId;
        }
    }

    private static final class DatabaseSnapshot {
        private final List<Long> tenantIds;
        private final Map<String, List<Map<String, Object>>> rows;

        private DatabaseSnapshot(List<Long> tenantIds, Map<String, List<Map<String, Object>>> rows) {
            this.tenantIds = tenantIds;
            this.rows = rows;
        }
    }

    private static final class ConfirmedScenario {
        private final Scenario scenario;
        private final Long receiptId;
        private final Long reconciliationId;

        private ConfirmedScenario(Scenario scenario, Long receiptId, Long reconciliationId) {
            this.scenario = scenario;
            this.receiptId = receiptId;
            this.reconciliationId = reconciliationId;
        }
    }
}
