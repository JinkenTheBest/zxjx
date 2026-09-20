package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueCommandValidator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueDedupCoordinator;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssuePostingFactory;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueSnapshotAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingVendorService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingVendorServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingOrderPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingQuantityPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import cn.iocoder.yudao.module.project.service.plan.ProjectOutsourcingPlanGateServiceImpl;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_STOCK_NOT_ENOUGH;

@Import({ProjectOutsourcingIssueServiceImpl.class, ProjectOutsourcingIssueCommandValidator.class,
        ProjectOutsourcingIssueSnapshotAssembler.class, ProjectOutsourcingIssuePostingFactory.class,
        ProjectOutsourcingIssueDedupCoordinator.class, ProjectOutsourcingVendorServiceImpl.class,
        ProjectOutsourcingOrderServiceImpl.class, ProjectOutsourcingPlanGateServiceImpl.class,
        ProjectOutsourcingOrderPolicy.class, ProjectOutsourcingQuantityPolicy.class,
        ProjectOutsourcingStatePolicy.class, ProjectOutsourcingRequestHasher.class,
        ProjectStockBatchPostingServiceImpl.class, ProjectOperationLogServiceImpl.class,
        ProjectOutsourcingIssueMySqlIT.TenantDatabaseTestConfiguration.class})
class ProjectOutsourcingIssueMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 950077L;
    private static final Long OPERATOR_ID = 950001L;
    private static final String SOURCE_CODE = "A01";

    @Resource private ProjectOutsourcingIssueService issueService;
    @Resource private ProjectOutsourcingVendorService vendorService;
    @Resource private ProjectOutsourcingOrderService orderService;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectPlanApprovalMapper planMapper;
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectOutsourcingOrderMapper orderMapper;
    @Resource private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Resource private ProjectStockBalanceMapper balanceMapper;
    @Resource private ProjectStockLedgerMapper ledgerMapper;
    @Resource private ProjectOperationLogMapper operationLogMapper;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @Resource private PlatformTransactionManager transactionManager;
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
    void testCreateIssue_tenantUniqueNumberAndCrossTenantIsolation() {
        Fixture first = fixture(token("tenant-a"));
        stock(first, "5.0000", "Tenant A source");
        ProjectStockBalanceDO firstSource = balance(first, SOURCE_CODE);
        String issueNo = "I-" + token("shared-no");
        Long firstId = createIssue(first, issueNo, "1.0000");
        assertThrows(ServiceException.class, () -> createIssue(first, issueNo, "1.0000"));

        TenantContextHolder.setTenantId(TENANT_ID + 1);
        try {
            assertNull(issueService.getIssue(firstId));
            assertEquals(0, issueService.getIssueItems(firstId).size());
            ProjectOutsourcingIssueUpdateDTO update = new ProjectOutsourcingIssueUpdateDTO()
                    .setId(firstId).setRequestId(token("cross-update")).setRemark("cross tenant")
                    .setItems(Arrays.asList(new ProjectOutsourcingIssueItemDTO()
                            .setOrderItemId(first.inputItemId).setQuantity(new BigDecimal("1.0000"))
                            .setSourceWarehouseCode(SOURCE_CODE)));
            assertServiceCode(() -> issueService.updateIssue(update, OPERATOR_ID),
                    OUTSOURCING_ISSUE_NOT_EXISTS.getCode());
            assertServiceCode(() -> issueService.deleteIssue(firstId,
                    action(token("cross-delete"), "cross tenant"), OPERATOR_ID),
                    OUTSOURCING_ISSUE_NOT_EXISTS.getCode());
            assertServiceCode(() -> issueService.confirmIssue(firstId,
                    action(token("cross-confirm"), "cross tenant"), OPERATOR_ID),
                    OUTSOURCING_ISSUE_NOT_EXISTS.getCode());
            assertServiceCode(() -> issueService.reverseIssue(firstId,
                    action(token("cross-reverse"), "cross tenant"), OPERATOR_ID),
                    OUTSOURCING_ISSUE_NOT_EXISTS.getCode());
            assertEquals(0, balanceCount(firstSource.getId(), TenantContextHolder.getRequiredTenantId()));
            assertServiceCode(() -> createIssue(first, "I-" + token("cross-create"), "1.0000"),
                    OUTSOURCING_ORDER_NOT_EXISTS.getCode());
            Fixture second = fixture(token("tenant-b"));
            stock(second, "5.0000", "Tenant B source");
            assertNotNull(createIssue(second, issueNo, "1.0000"));
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }
        assertDraft(firstId, first);
        assertBalance(first, SOURCE_CODE, "5.0000");
        assertEquals(0, ledgerCount(firstId));
    }

    @Test
    void testConfirmIssue_postsTwoMappedLegsOnceFreezesSourceAndMovesOrderInProgress() {
        Fixture fixture = fixture(token("confirm"));
        stock(fixture, "10.0000", "Frozen source name");
        Long issueId = createIssue(fixture, "I-" + token("confirm"), "3.0000");
        ProjectStockBalanceDO source = balance(fixture, SOURCE_CODE);
        source.setWarehouseName("Name frozen at confirmation");
        assertEquals(1, balanceMapper.updateById(source));
        ProjectMaterialDO material = materialMapper.selectById(fixture.materialId);
        material.setReferencePrice(new BigDecimal("123.45"));
        assertEquals(1, materialMapper.updateById(material));
        ProjectOutsourcingActionDTO action = action(token("confirm-action"), "confirm issue");

        issueService.confirmIssue(issueId, action, OPERATOR_ID);
        ProjectOutsourcingIssueItemDO item = onlyItem(issueId);
        issueService.confirmIssue(issueId, action, OPERATOR_ID);

        ProjectOutsourcingIssueDO issue = issueService.getIssue(issueId);
        assertEquals("CONFIRMED", issue.getStatus());
        assertEquals(fixture.projectId, issue.getProjectId());
        assertEquals("Name frozen at confirmation", item.getSourceWarehouseName());
        assertEquals(0, new BigDecimal("123.45").compareTo(item.getInventoryUnitCost()));
        assertEquals("outsourcing:" + fixture.vendorId, item.getTargetWarehouseCode());
        assertNotNull(item.getSourceStockLedgerId());
        assertNotNull(item.getTargetStockLedgerId());
        assertNotEquals(item.getSourceStockLedgerId(), item.getTargetStockLedgerId());
        assertLeg(item.getSourceStockLedgerId(), issueId, "out", SOURCE_CODE, "-3.0000");
        assertLeg(item.getTargetStockLedgerId(), issueId, "in",
                "outsourcing:" + fixture.vendorId, "3.0000");
        assertValuation(item.getSourceStockLedgerId(), "123.45", "370.35");
        assertValuation(item.getTargetStockLedgerId(), "123.45", "370.35");
        assertBalance(fixture, SOURCE_CODE, "7.0000");
        assertBalance(fixture, "outsourcing:" + fixture.vendorId, "3.0000");
        assertEquals(2, ledgerCount(issueId));
        assertEquals("IN_PROGRESS", orderMapper.selectById(fixture.orderId).getStatus());
    }

    @Test
    void testConfirmIssue_persistsRealOperationLogWithTenantAndSnapshots() {
        Fixture fixture = fixture(token("confirm-log"));
        stock(fixture, "10.0000", "Logged source");
        Long issueId = createIssue(fixture, "I-" + token("confirm-log"), "3.0000");
        String requestId = token("confirm-log-action");

        issueService.confirmIssue(issueId, action(requestId, "confirm with real log"), OPERATOR_ID);

        ProjectOperationLogDO log = operationLogMapper.selectOne(
                new LambdaQueryWrapper<ProjectOperationLogDO>()
                        .eq(ProjectOperationLogDO::getObjectCode, "project_outsourcing_issue")
                        .eq(ProjectOperationLogDO::getBizId, issueId)
                        .eq(ProjectOperationLogDO::getActionType, "outsourcing_issue_confirm"));
        assertNotNull(log);
        assertEquals(TENANT_ID, log.getTenantId());
        assertEquals(fixture.projectId, log.getProjectId());
        assertEquals(issueId, log.getBizId());
        assertEquals("Confirm outsourcing issue", log.getActionName());
        assertEquals("confirm with real log", log.getReason());
        assertEquals(OPERATOR_ID, log.getOperatorUserId());
        assertEquals("DRAFT", log.getBeforeSnapshot().get("status"));
        assertNull(log.getBeforeSnapshot().get("requestId"));
        assertNull(log.getBeforeSnapshot().get("confirmedBy"));
        assertEquals("CONFIRMED", log.getAfterSnapshot().get("status"));
        assertEquals(requestId, log.getAfterSnapshot().get("requestId"));
        assertEquals(OPERATOR_ID, ((Number) log.getAfterSnapshot().get("confirmedBy")).longValue());
        assertNotNull(log.getAfterSnapshot().get("confirmedAt"));
        issueService.confirmIssue(issueId, action(requestId, "confirm with real log"), OPERATOR_ID);
        assertEquals(1, operationLogCount(issueId, "outsourcing_issue_confirm"));
    }

    @Test
    void testConfirmIssue_sameRequestConcurrentConvergesToOneFactSet() throws Exception {
        Fixture fixture = fixture(token("confirm-race"));
        stock(fixture, "10.0000", "Concurrent source");
        Long issueId = createIssue(fixture, "I-" + token("confirm-race"), "3.0000");
        String requestId = token("confirm-race-action");

        List<Throwable> outcomes = runConcurrentActions(
                () -> issueService.confirmIssue(issueId,
                        action(requestId, "same concurrent confirmation"), OPERATOR_ID),
                () -> issueService.confirmIssue(issueId,
                        action(requestId, "same concurrent confirmation"), OPERATOR_ID));

        assertTrue(outcomes.stream().allMatch(item -> item == null), outcomes.toString());
        assertEquals("CONFIRMED", issueService.getIssue(issueId).getStatus());
        assertEquals(1, commandCount(requestId, "CONFIRM_ISSUE"));
        assertEquals(2, ledgerCount(issueId));
        assertEquals(1, operationLogCount(issueId, "outsourcing_issue_confirm"));
        assertBalance(fixture, SOURCE_CODE, "7.0000");
        ProjectOutsourcingIssueItemDO item = onlyItem(issueId);
        assertNotNull(item.getSourceStockLedgerId());
        assertNotNull(item.getTargetStockLedgerId());
        assertNotEquals(item.getSourceStockLedgerId(), item.getTargetStockLedgerId());
        assertLeg(item.getSourceStockLedgerId(), issueId, "out", SOURCE_CODE, "-3.0000");
        assertLeg(item.getTargetStockLedgerId(), issueId, "in", item.getTargetWarehouseCode(), "3.0000");
        assertBalance(fixture, item.getTargetWarehouseCode(), "3.0000");
    }

    @Test
    void testConfirmIssue_twoIssuesCompeteForInsufficientStockLeavesOneFactSet() throws Exception {
        Fixture fixture = fixture(token("stock-race"));
        stock(fixture, "3.0000", "Contended source");
        Long firstIssueId = createIssue(fixture, "I-" + token("stock-race-a"), "2.0000");
        Fixture sibling = siblingOrder(fixture, token("stock-race-b"));
        Long secondIssueId = createIssue(sibling, "I-" + token("stock-race-b"), "2.0000");
        String firstRequestId = token("stock-race-action-a");
        String secondRequestId = token("stock-race-action-b");

        List<Throwable> outcomes = runConcurrentActions(
                () -> issueService.confirmIssue(firstIssueId,
                        action(firstRequestId, "first stock contender"), OPERATOR_ID),
                () -> issueService.confirmIssue(secondIssueId,
                        action(secondRequestId, "second stock contender"), OPERATOR_ID));

        assertEquals(1L, outcomes.stream().filter(item -> item == null).count(), outcomes.toString());
        Throwable failure = outcomes.stream().filter(item -> item != null).findFirst().orElse(null);
        assertNotNull(failure);
        assertTrue(failure instanceof ServiceException, String.valueOf(failure));
        assertEquals(OUTSOURCING_STOCK_NOT_ENOUGH.getCode(), ((ServiceException) failure).getCode());
        boolean firstConfirmed = "CONFIRMED".equals(issueService.getIssue(firstIssueId).getStatus());
        Long confirmedIssueId = firstConfirmed ? firstIssueId : secondIssueId;
        Long draftIssueId = firstConfirmed ? secondIssueId : firstIssueId;
        String confirmedRequestId = firstConfirmed ? firstRequestId : secondRequestId;
        String failedRequestId = firstConfirmed ? secondRequestId : firstRequestId;
        assertEquals("DRAFT", issueService.getIssue(draftIssueId).getStatus());
        assertEquals(2, ledgerCount(confirmedIssueId));
        assertEquals(0, ledgerCount(draftIssueId));
        assertEquals(1, commandCount(confirmedRequestId, "CONFIRM_ISSUE"));
        assertEquals(0, commandCount(failedRequestId, "CONFIRM_ISSUE"));
        assertEquals(1, operationLogCount(confirmedIssueId, "outsourcing_issue_confirm"));
        assertEquals(0, operationLogCount(draftIssueId, "outsourcing_issue_confirm"));
        assertBalance(fixture, SOURCE_CODE, "1.0000");
        ProjectOutsourcingIssueItemDO confirmedItem = onlyItem(confirmedIssueId);
        ProjectOutsourcingIssueItemDO draftItem = onlyItem(draftIssueId);
        assertNotNull(confirmedItem.getSourceStockLedgerId());
        assertNotNull(confirmedItem.getTargetStockLedgerId());
        assertNotEquals(confirmedItem.getSourceStockLedgerId(), confirmedItem.getTargetStockLedgerId());
        assertNull(draftItem.getSourceStockLedgerId());
        assertNull(draftItem.getTargetStockLedgerId());
        assertLeg(confirmedItem.getSourceStockLedgerId(), confirmedIssueId, "out", SOURCE_CODE, "-2.0000");
        assertLeg(confirmedItem.getTargetStockLedgerId(), confirmedIssueId, "in",
                confirmedItem.getTargetWarehouseCode(), "2.0000");
        assertBalance(fixture, confirmedItem.getTargetWarehouseCode(), "2.0000");
    }

    @Test
    void testCreateIssue_sameRequestConcurrentConvergesAndDifferentPayloadConflicts() throws Exception {
        Fixture fixture = fixture(token("create-race"));
        stock(fixture, "5.0000", "Concurrent create source");
        String sameRequestId = token("create-race-same");
        ProjectOutsourcingIssueCreateDTO same = issueRequest(fixture,
                "I-" + token("create-race-same"), "1.0000", sameRequestId, "same payload");
        List<Object> sameResults = runConcurrentCreate(same, same);

        assertTrue(sameResults.get(0) instanceof Long);
        assertTrue(sameResults.get(1) instanceof Long);
        assertEquals(sameResults.get(0), sameResults.get(1));
        Long issueId = (Long) sameResults.get(0);
        assertEquals(1, commandCount(sameRequestId, "CREATE_ISSUE"));
        assertEquals(1, issueCountByNo(same.getIssueNo()));
        assertEquals(1, operationLogCount(issueId, "outsourcing_issue_create"));

        String conflictRequestId = token("create-race-conflict");
        ProjectOutsourcingIssueCreateDTO left = issueRequest(fixture,
                "I-" + token("create-race-left"), "1.0000", conflictRequestId, "left");
        ProjectOutsourcingIssueCreateDTO right = issueRequest(fixture,
                "I-" + token("create-race-right"), "1.0000", conflictRequestId, "right");
        List<Object> conflictResults = runConcurrentCreate(left, right);

        int successes = 0;
        int conflicts = 0;
        for (Object result : conflictResults) {
            if (result instanceof Long) {
                successes++;
            } else if (result instanceof ServiceException
                    && ((ServiceException) result).getCode()
                    == cn.iocoder.yudao.module.project.enums.ErrorCodeConstants
                    .OUTSOURCING_IDEMPOTENCY_CONFLICT.getCode()) {
                conflicts++;
            }
        }
        assertEquals(1, successes);
        assertEquals(1, conflicts);
        assertEquals(1, commandCount(conflictRequestId, "CREATE_ISSUE"));
    }

    @Test
    void testConfirmIssue_sameRequestIdIsIsolatedByTenant() {
        String requestId = token("tenant-confirm");
        Fixture first = fixture(token("tenant-confirm-a"));
        stock(first, "5.0000", "Tenant A source");
        Long firstIssueId = createIssue(first, "I-" + token("tenant-confirm-a"), "1.0000");
        issueService.confirmIssue(firstIssueId, action(requestId, "tenant A confirm"), OPERATOR_ID);
        assertEquals(1, commandCount(requestId, "CONFIRM_ISSUE"));

        TenantContextHolder.setTenantId(TENANT_ID + 1);
        try {
            Fixture second = fixture(token("tenant-confirm-b"));
            stock(second, "5.0000", "Tenant B source");
            Long secondIssueId = createIssue(second, "I-" + token("tenant-confirm-b"), "1.0000");
            issueService.confirmIssue(secondIssueId, action(requestId, "tenant B confirm"), OPERATOR_ID);
            assertEquals(1, commandCount(requestId, "CONFIRM_ISSUE"));
            assertEquals("CONFIRMED", issueService.getIssue(secondIssueId).getStatus());
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }
        assertEquals(1, commandCount(requestId, "CONFIRM_ISSUE"));
        assertEquals("CONFIRMED", issueService.getIssue(firstIssueId).getStatus());
    }

    @Test
    void testConfirmIssue_overIssueInsufficientStockAndLogFailureRollbackAllFacts() {
        assertConfirmRollback("over", "20.0000", "10.0001", false);
        assertConfirmRollback("short", "2.0000", "3.0000", false);
        assertConfirmRollback("log", "10.0000", "3.0000", true);
    }

    @Test
    void testConfirmIssue_requiresExistingSourceWarehouse() {
        Fixture fixture = fixture(token("missing-source"));
        String issueNo = "I-" + token("missing-source");

        assertThrows(ServiceException.class, () -> createIssue(fixture, issueNo, "1.0000"));

        assertNull(balance(fixture, SOURCE_CODE));
        assertNull(balance(fixture, "outsourcing:" + fixture.vendorId));
        assertEquals(0, issueCountByNo(issueNo));
        assertEquals("RELEASED", orderMapper.selectById(fixture.orderId).getStatus());
    }

    @Test
    void testConfirmIssue_failedRequestCanRetryWithSameRequestIdAfterConditionIsFixed() {
        Fixture fixture = fixture(token("retry"));
        stock(fixture, "2.0000", "Retry source");
        Long issueId = createIssue(fixture, "I-" + token("retry"), "3.0000");
        String requestId = token("retry-action");
        ProjectOutsourcingActionDTO action = action(requestId, "retry after stock correction");

        assertServiceCode(() -> issueService.confirmIssue(issueId, action, OPERATOR_ID),
                OUTSOURCING_STOCK_NOT_ENOUGH.getCode());
        assertEquals(0, commandCount(requestId, "CONFIRM_ISSUE"));
        assertDraft(issueId, fixture);

        ProjectStockBalanceDO source = balance(fixture, SOURCE_CODE);
        source.setCurrentQty(new BigDecimal("5.0000"));
        source.setAvailableQty(new BigDecimal("5.0000"));
        assertEquals(1, balanceMapper.updateById(source));
        issueService.confirmIssue(issueId, action, OPERATOR_ID);

        assertEquals("CONFIRMED", issueService.getIssue(issueId).getStatus());
        assertEquals(1, commandCount(requestId, "CONFIRM_ISSUE"));
        assertEquals(2, ledgerCount(issueId));
        assertBalance(fixture, SOURCE_CODE, "2.0000");
    }

    @Test
    void testReverseIssue_restoresBothWarehousesLinksReverseLedgersAndReleasesOrder() {
        Fixture fixture = confirmedFixture("reverse");
        ProjectOutsourcingIssueItemDO item = onlyItem(fixture.issueId);

        issueService.reverseIssue(fixture.issueId,
                action(token("reverse-action"), "reverse issue"), OPERATOR_ID);

        assertEquals("REVERSED", issueService.getIssue(fixture.issueId).getStatus());
        assertBalance(fixture, SOURCE_CODE, "10.0000");
        assertBalance(fixture, "outsourcing:" + fixture.vendorId, "0.0000");
        assertEquals("RELEASED", orderMapper.selectById(fixture.orderId).getStatus());
        assertEquals(4, ledgerCount(fixture.issueId));
        assertEquals(1, reverseCount(item.getSourceStockLedgerId()));
        assertEquals(1, reverseCount(item.getTargetStockLedgerId()));
    }

    @Test
    void testReverseIssue_laterConfirmedReceiptReconciliationAndIssueBlock() {
        Fixture receipt = confirmedFixture("receipt-block");
        jdbc().update("INSERT INTO project_outsourcing_receipt "
                        + "(receipt_no,order_id,project_id,status,confirmed_by,confirmed_at,tenant_id) "
                        + "VALUES (?,?,?,'CONFIRMED',?,?,?)",
                "R-" + token("receipt"), receipt.orderId, receipt.projectId, OPERATOR_ID,
                LocalDateTime.now().plusSeconds(2), TENANT_ID);
        assertReverseBlocked(receipt);

        Fixture reconciliation = confirmedFixture("recon-block");
        jdbc().update("INSERT INTO project_outsourcing_reconciliation "
                        + "(reconciliation_no,order_id,project_id,status,active_slot,service_gross_amount,"
                        + "service_net_amount,service_tax_amount,company_loss_cost,vendor_loss_deduction,"
                        + "adjustment_amount,payable_amount,confirmed_by,confirmed_at,tenant_id) "
                        + "VALUES (?,?,?,'CONFIRMED',1,0,0,0,0,0,0,0,?,?,?)",
                "RC-" + token("recon"), reconciliation.orderId, reconciliation.projectId,
                OPERATOR_ID, LocalDateTime.now().plusSeconds(2), TENANT_ID);
        assertReverseBlocked(reconciliation);

        Fixture later = confirmedFixture("later-issue");
        Long laterId = createIssue(later, "I-" + token("later"), "1.0000");
        issueService.confirmIssue(laterId, action(token("later-action"), "later issue"), OPERATOR_ID);
        LocalDateTime tiedAt = LocalDateTime.of(2026, 7, 28, 12, 0);
        jdbc().update("UPDATE project_outsourcing_issue SET confirmed_at=? WHERE id IN (?,?)",
                tiedAt, later.issueId, laterId);
        assertReverseBlocked(later);
        issueService.reverseIssue(laterId, action(token("reverse-later"), "reverse latest issue"), OPERATOR_ID);
        assertEquals("CONFIRMED", issueService.getIssue(later.issueId).getStatus());
        assertEquals("IN_PROGRESS", orderMapper.selectById(later.orderId).getStatus());
    }

    private void assertConfirmRollback(String scenario, String stockQty,
                                       String issueQty, boolean failLog) {
        Fixture fixture = fixture(token(scenario));
        stock(fixture, stockQty, "Source " + scenario);
        Long issueId = createIssue(fixture, "I-" + token(scenario), issueQty);
        String requestId = token(scenario + "-action");
        ProjectOutsourcingActionDTO confirmAction = action(requestId,
                failLog ? "log rollback" : "reject confirmation");
        if (failLog) {
            doThrow(new IllegalStateException("operation log failed")).when(operationLogService)
                    .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
            assertThrows(IllegalStateException.class, () -> issueService.confirmIssue(issueId,
                    confirmAction, OPERATOR_ID));
        } else {
            assertThrows(ServiceException.class, () -> issueService.confirmIssue(issueId,
                    confirmAction, OPERATOR_ID));
        }
        assertBalance(fixture, SOURCE_CODE, stockQty);
        assertNull(balance(fixture, "outsourcing:" + fixture.vendorId));
        assertEquals(0, ledgerCount(issueId));
        assertEquals(0, commandCount(requestId, "CONFIRM_ISSUE"));
        assertEquals(0, operationLogCount(issueId, "outsourcing_issue_confirm"));
        assertDraft(issueId, fixture);
    }

    private void assertReverseBlocked(Fixture fixture) {
        int before = ledgerCount(fixture.issueId);
        assertThrows(ServiceException.class, () -> issueService.reverseIssue(fixture.issueId,
                action(token("blocked-reverse"), "must reject"), OPERATOR_ID));
        assertEquals("CONFIRMED", issueService.getIssue(fixture.issueId).getStatus());
        assertEquals(before, ledgerCount(fixture.issueId));
        assertEquals("IN_PROGRESS", orderMapper.selectById(fixture.orderId).getStatus());
    }

    private Fixture confirmedFixture(String scenario) {
        Fixture fixture = fixture(token(scenario));
        stock(fixture, "10.0000", "Source " + scenario);
        fixture.issueId = createIssue(fixture, "I-" + token(scenario), "3.0000");
        issueService.confirmIssue(fixture.issueId,
                action(token(scenario + "-action"), "confirm fixture"), OPERATOR_ID);
        return fixture;
    }

    private Fixture fixture(String value) {
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("P-" + value)
                .projectName("Project " + value).ownerUserId(OPERATOR_ID).ownerDeptId(950L).build();
        project.setTenantId(TenantContextHolder.getRequiredTenantId());
        projectMapper.insert(project);
        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder().planNo("PLAN-" + value)
                .projectId(project.getId()).planType("outsourcing").status("approved")
                .applicantUserId(OPERATOR_ID).applicantDeptId(950L)
                .approveTime(LocalDateTime.now()).build();
        plan.setTenantId(TenantContextHolder.getRequiredTenantId());
        planMapper.insert(plan);
        ProjectMaterialDO input = material("IN-" + value, "Input " + value, "100.00");
        ProjectMaterialDO output = material("OUT-" + value, "Output " + value, "20.00");
        materialMapper.insert(input);
        materialMapper.insert(output);
        String vendorName = "Vendor " + value;
        Long vendorId = vendorService.createVendor(vendor("V-" + value, vendorName), OPERATOR_ID);
        Long orderId = orderService.createOrder(order("O-" + value, project.getId(), plan.getId(),
                vendorId, input.getId(), output.getId()), OPERATOR_ID);
        cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO draft =
                orderMapper.selectById(orderId);
        draft.setStatus("RELEASED");
        draft.setTenantId(TenantContextHolder.getRequiredTenantId());
        assertEquals(1, orderMapper.updateById(draft));
        List<ProjectOutsourcingOrderItemDO> rows = orderItemMapper.selectList(
                ProjectOutsourcingOrderItemDO::getOrderId, orderId);
        for (ProjectOutsourcingOrderItemDO row : rows) {
            row.setTenantId(TenantContextHolder.getRequiredTenantId());
            assertEquals(1, orderItemMapper.updateById(row));
        }
        rows.sort(Comparator.comparing(ProjectOutsourcingOrderItemDO::getId));
        Long inputItemId = rows.stream().filter(it -> "INPUT".equals(it.getItemRole())).findFirst()
                .orElseThrow(() -> new AssertionError("missing input item")).getId();
        return new Fixture(project.getId(), vendorId, orderId, input.getId(), inputItemId);
    }

    private Fixture siblingOrder(Fixture fixture, String value) {
        cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO original =
                orderMapper.selectById(fixture.orderId);
        List<ProjectOutsourcingOrderItemDO> originalItems = orderItemMapper.selectList(
                ProjectOutsourcingOrderItemDO::getOrderId, fixture.orderId);
        Long outputMaterialId = originalItems.stream().filter(it -> "OUTPUT".equals(it.getItemRole()))
                .findFirst().orElseThrow(() -> new AssertionError("missing output item")).getMaterialId();
        Long orderId = orderService.createOrder(order("O-" + value, fixture.projectId,
                original.getPlanApprovalId(), fixture.vendorId, fixture.materialId, outputMaterialId), OPERATOR_ID);
        cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO draft =
                orderMapper.selectById(orderId);
        draft.setStatus("RELEASED");
        draft.setTenantId(TenantContextHolder.getRequiredTenantId());
        assertEquals(1, orderMapper.updateById(draft));
        List<ProjectOutsourcingOrderItemDO> rows = orderItemMapper.selectList(
                ProjectOutsourcingOrderItemDO::getOrderId, orderId);
        for (ProjectOutsourcingOrderItemDO row : rows) {
            row.setTenantId(TenantContextHolder.getRequiredTenantId());
            assertEquals(1, orderItemMapper.updateById(row));
        }
        rows.sort(Comparator.comparing(ProjectOutsourcingOrderItemDO::getId));
        Long inputItemId = rows.stream().filter(it -> "INPUT".equals(it.getItemRole())).findFirst()
                .orElseThrow(() -> new AssertionError("missing input item")).getId();
        return new Fixture(fixture.projectId, fixture.vendorId, orderId, fixture.materialId, inputItemId);
    }

    private ProjectMaterialDO material(String code, String name, String price) {
        ProjectMaterialDO row = ProjectMaterialDO.builder().materialCode(code).materialName(name)
                .specModel("MYSQL-T5").unit("piece").safeStock(BigDecimal.ZERO)
                .maxStock(new BigDecimal("1000")).currentStock(BigDecimal.ZERO)
                .availableStock(BigDecimal.ZERO).referencePrice(new BigDecimal(price)).status(0).build();
        row.setTenantId(TenantContextHolder.getRequiredTenantId());
        return row;
    }

    private ProjectOutsourcingVendorSaveDTO vendor(String code, String name) {
        ProjectOutsourcingVendorSaveDTO dto = new ProjectOutsourcingVendorSaveDTO();
        dto.setVendorCode(code); dto.setName(name); dto.setDefaultTaxRate(new BigDecimal("0.1300"));
        return dto;
    }

    private ProjectOutsourcingOrderSaveDTO order(String no, Long projectId, Long planId,
                                                  Long vendorId, Long inputId, Long outputId) {
        ProjectOutsourcingOrderSaveDTO dto = new ProjectOutsourcingOrderSaveDTO();
        dto.setOrderNo(no); dto.setProjectId(projectId); dto.setPlanApprovalId(planId);
        dto.setVendorId(vendorId); dto.setOrderType("PROCESSING");
        dto.setPlannedStartDate(LocalDate.of(2026, 7, 28));
        dto.setPlannedEndDate(LocalDate.of(2026, 8, 28));
        dto.setItems(new ArrayList<>(Arrays.asList(orderItem("INPUT", inputId, "10.0000", "FIXED"),
                orderItem("OUTPUT", outputId, "8.0000", "PROCESSED_OUTPUT"))));
        return dto;
    }

    private ProjectOutsourcingOrderItemDTO orderItem(String role, Long materialId,
                                                       String quantity, String basis) {
        ProjectOutsourcingOrderItemDTO dto = new ProjectOutsourcingOrderItemDTO();
        dto.setItemRole(role); dto.setMaterialId(materialId);
        dto.setPlannedQuantity(new BigDecimal(quantity)); dto.setSettlementBasis(basis);
        dto.setTaxIncludedUnitPrice(new BigDecimal("10.00")); dto.setTaxRate(new BigDecimal("0.1300"));
        return dto;
    }

    private Long createIssue(Fixture fixture, String no, String quantity) {
        return issueService.createIssue(issueRequest(fixture, no, quantity,
                token("create"), "Issue " + no), OPERATOR_ID);
    }

    private ProjectOutsourcingIssueCreateDTO issueRequest(Fixture fixture, String no, String quantity,
            String requestId, String remark) {
        ProjectOutsourcingIssueItemDTO item = new ProjectOutsourcingIssueItemDTO();
        item.setOrderItemId(fixture.inputItemId); item.setQuantity(new BigDecimal(quantity));
        item.setSourceWarehouseCode(SOURCE_CODE);
        ProjectOutsourcingIssueCreateDTO dto = new ProjectOutsourcingIssueCreateDTO();
        dto.setIssueNo(no); dto.setOrderId(fixture.orderId); dto.setRequestId(requestId);
        dto.setRemark(remark);
        dto.setItems(new ArrayList<>(Arrays.asList(item)));
        return dto;
    }

    private List<Object> runConcurrentCreate(ProjectOutsourcingIssueCreateDTO first,
            ProjectOutsourcingIssueCreateDTO second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Object> left = executor.submit(() -> createInTenant(first, ready, start));
            Future<Object> right = executor.submit(() -> createInTenant(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            return Arrays.asList(left.get(30, TimeUnit.SECONDS), right.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private List<Throwable> runConcurrentActions(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Throwable> left = executor.submit(() -> runActionInTenant(first, ready, start));
            Future<Throwable> right = executor.submit(() -> runActionInTenant(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            return Arrays.asList(left.get(30, TimeUnit.SECONDS), right.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Throwable runActionInTenant(Runnable action, CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setTenantId(TENANT_ID);
        try {
            new TransactionTemplate(transactionManager).execute(status -> {
                ready.countDown();
                try {
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new AssertionError("concurrent start timeout");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("concurrent start interrupted", ex);
                }
                action.run();
                return null;
            });
            return null;
        } catch (Throwable ex) {
            return ex;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private Object createInTenant(ProjectOutsourcingIssueCreateDTO request,
            CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setTenantId(TENANT_ID);
        ready.countDown();
        try {
            if (!start.await(10, TimeUnit.SECONDS)) {
                return new AssertionError("concurrent start timeout");
            }
            return issueService.createIssue(request, OPERATOR_ID);
        } catch (Throwable ex) {
            return ex;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void stock(Fixture fixture, String quantity, String name) {
        ProjectStockBalanceDO row = ProjectStockBalanceDO.builder().materialId(fixture.materialId)
                .projectId(fixture.projectId).warehouseCode(SOURCE_CODE).warehouseName(name)
                .currentQty(new BigDecimal(quantity)).availableQty(new BigDecimal(quantity))
                .lockedQty(BigDecimal.ZERO).unit("piece").version(0).build();
        row.setTenantId(TenantContextHolder.getRequiredTenantId());
        balanceMapper.insert(row);
    }

    private ProjectOutsourcingActionDTO action(String requestId, String reason) {
        ProjectOutsourcingActionDTO dto = new ProjectOutsourcingActionDTO();
        dto.setRequestId(requestId); dto.setReason(reason); return dto;
    }

    private ProjectOutsourcingIssueItemDO onlyItem(Long issueId) {
        List<ProjectOutsourcingIssueItemDO> rows = issueService.getIssueItems(issueId);
        assertEquals(1, rows.size()); return rows.get(0);
    }

    private ProjectStockBalanceDO balance(Fixture fixture, String code) {
        return balanceMapper.selectOne(ProjectStockBalanceDO::getMaterialId, fixture.materialId,
                ProjectStockBalanceDO::getProjectId, fixture.projectId,
                ProjectStockBalanceDO::getWarehouseCode, code);
    }

    private void assertBalance(Fixture fixture, String code, String expected) {
        ProjectStockBalanceDO row = balance(fixture, code); assertNotNull(row);
        assertEquals(0, new BigDecimal(expected).compareTo(row.getCurrentQty()));
        assertEquals(0, new BigDecimal(expected).compareTo(row.getAvailableQty()));
    }

    private void assertLeg(Long id, Long issueId, String direction, String warehouse, String qty) {
        ProjectStockLedgerDO row = ledgerMapper.selectById(id); assertNotNull(row);
        assertEquals(issueId, row.getBizId()); assertEquals(direction, row.getDirection());
        assertEquals(warehouse, row.getWarehouseCode());
        assertEquals(0, new BigDecimal(qty).compareTo(row.getChangeQty()));
    }

    private void assertValuation(Long ledgerId, String unitPrice, String amount) {
        ProjectStockLedgerDO row = ledgerMapper.selectById(ledgerId);
        assertNotNull(row);
        assertEquals(0, new BigDecimal(unitPrice).compareTo(row.getUnitPrice()));
        assertEquals(0, new BigDecimal(amount).compareTo(row.getAmount()));
    }

    private void assertDraft(Long issueId, Fixture fixture) {
        assertEquals("DRAFT", issueService.getIssue(issueId).getStatus());
        assertEquals("RELEASED", orderMapper.selectById(fixture.orderId).getStatus());
        assertNull(onlyItem(issueId).getSourceStockLedgerId());
    }

    private int ledgerCount(Long issueId) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_stock_ledger "
                        + "WHERE tenant_id=? AND biz_type='OUTSOURCING_ISSUE' AND biz_id=?",
                Integer.class, TenantContextHolder.getRequiredTenantId(), issueId);
    }

    private int commandCount(String requestId, String action) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_outsourcing_command_dedup "
                        + "WHERE tenant_id=? AND request_id=? AND action=?",
                Integer.class, TenantContextHolder.getRequiredTenantId(), requestId, action);
    }

    private int issueCountByNo(String issueNo) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_outsourcing_issue "
                        + "WHERE tenant_id=? AND issue_no=? AND deleted=0",
                Integer.class, TenantContextHolder.getRequiredTenantId(), issueNo);
    }

    private int operationLogCount(Long issueId, String actionType) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_operation_log "
                        + "WHERE tenant_id=? AND object_code='project_outsourcing_issue' "
                        + "AND biz_id=? AND action_type=? AND deleted=0",
                Integer.class, TenantContextHolder.getRequiredTenantId(), issueId, actionType);
    }

    private int balanceCount(Long id, Long tenantId) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_stock_balance "
                        + "WHERE id=? AND tenant_id=? AND deleted=0",
                Integer.class, id, tenantId);
    }

    private void assertServiceCode(Runnable action, int expectedCode) {
        ServiceException exception = assertThrows(ServiceException.class, action::run);
        assertEquals(expectedCode, exception.getCode());
    }

    private int reverseCount(Long sourceId) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM project_stock_ledger "
                        + "WHERE tenant_id=? AND reverse_source_id=? AND reverse_flag=1",
                Integer.class, TenantContextHolder.getRequiredTenantId(), sourceId);
    }

    private JdbcTemplate jdbc() {
        return new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
    }

    private String token(String value) {
        return value.substring(0, Math.min(10, value.length())) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantDatabaseTestConfiguration {
        @Bean
        TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0); return inner;
        }
    }

    private static final class Fixture {
        private final Long projectId, vendorId, orderId, materialId, inputItemId;
        private Long issueId;
        private Fixture(Long projectId, Long vendorId, Long orderId, Long materialId, Long inputItemId) {
            this.projectId = projectId; this.vendorId = vendorId; this.orderId = orderId;
            this.materialId = materialId; this.inputItemId = inputItemId;
        }
    }
}
