package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDeptDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVendorMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingVendorService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingVendorServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingOrderPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import cn.iocoder.yudao.module.project.service.plan.ProjectOutsourcingPlanGateServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@Import({ProjectOutsourcingVendorServiceImpl.class,
        ProjectOutsourcingOrderServiceImpl.class,
        ProjectOutsourcingPlanGateServiceImpl.class,
        ProjectOutsourcingOrderPolicy.class,
        ProjectOutsourcingStatePolicy.class,
        ProjectOutsourcingRequestHasher.class,
        ProjectDataPermissionConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class,
        YudaoDataPermissionAutoConfiguration.class,
        ProjectOutsourcingVendorOrderMySqlIT.TenantDatabaseTestConfiguration.class})
class ProjectOutsourcingVendorOrderMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 940077L;
    private static final Long OPERATOR_USER_ID = 940001L;
    private static final String RELEASE_ACTION = "RELEASE_ORDER";

    @Resource
    private ProjectOutsourcingVendorService vendorService;

    @Resource
    private ProjectOutsourcingOrderService orderService;

    @SpyBean
    private ProjectOutsourcingVendorMapper vendorMapper;

    @Resource
    private ProjectOutsourcingOrderMapper orderMapper;

    @SpyBean
    private ProjectOutsourcingOrderItemMapper orderItemMapper;

    @SpyBean
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;

    @SpyBean
    private RecordingProjectOperationLogService operationLogService;

    @MockBean
    private PermissionCommonApi permissionApi;

    @Resource
    private ProjectPlanApprovalMapper planApprovalMapper;

    @Resource
    private ProjectMaterialMapper materialMapper;

    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Resource
    private SqlSessionFactory sqlSessionFactory;

    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;

    @Resource
    private TenantLineInnerInterceptor tenantLineInnerInterceptor;

    @Resource
    private DataPermissionRuleHandler dataPermissionRuleHandler;

    @Resource
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenantContext() {
        operationLogService.clear();
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
    }

    @Test
    void testTenantSqlInterceptorConfiguration() {
        assertTrue(mybatisPlusInterceptor.getInterceptors().contains(tenantLineInnerInterceptor));
        assertNotNull(dataPermissionRuleHandler);
        assertFalse(tenantLineInnerInterceptor.getTenantLineHandler()
                .ignoreTable("project_outsourcing_vendor"));
        assertFalse(tenantLineInnerInterceptor.getTenantLineHandler()
                .ignoreTable("project_outsourcing_order"));
        assertFalse(tenantLineInnerInterceptor.getTenantLineHandler()
                .ignoreTable("project_outsourcing_order_item"));
        assertFalse(tenantLineInnerInterceptor.getTenantLineHandler()
                .ignoreTable("project_outsourcing_command_dedup"));
    }

    @Test
    void testTenantIsolationAndTenantScopedUniqueKeys() {
        String token = token("tenant-unique");
        Fixture first = createReadyFixture(token);

        assertThrows(ServiceException.class, () -> vendorService.createVendor(
                vendorRequest(first.vendorCode, "Duplicate vendor"), OPERATOR_USER_ID));
        assertThrows(ServiceException.class, () -> orderService.createOrder(
                orderRequest(first.orderNo, first.projectId, first.planId, first.vendorId,
                        first.inputMaterialId, first.outputMaterialId), OPERATOR_USER_ID));

        Long otherTenantId = TENANT_ID + 1;
        TenantContextHolder.setTenantId(otherTenantId);
        Fixture second;
        try {
            assertNull(vendorMapper.selectById(first.vendorId));
            assertNull(orderMapper.selectById(first.orderId));
            assertTrue(orderItemMapper.selectList(
                    ProjectOutsourcingOrderItemDO::getOrderId, first.orderId).isEmpty());

            second = createReadyFixture(token);
            assertNotEquals(first.vendorId, second.vendorId);
            assertNotEquals(first.orderId, second.orderId);
            assertEquals(otherTenantId, vendorMapper.selectById(second.vendorId).getTenantId());
            assertEquals(otherTenantId, orderMapper.selectById(second.orderId).getTenantId());
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }

        assertNotNull(vendorMapper.selectById(first.vendorId));
        assertNotNull(orderMapper.selectById(first.orderId));
        assertNull(vendorMapper.selectById(second.vendorId));
        assertNull(orderMapper.selectById(second.orderId));
    }

    @Test
    void testCreateOrder_rejectsForeignPlanAndVendorWithoutSideEffects() {
        Fixture local = createReadyFixture(token("tenant-create-local"));
        Fixture foreign = createReadyFixtureForTenant(TENANT_ID + 1,
                token("tenant-create-foreign"));
        String foreignPlanOrderNo = "O-" + token("foreign-plan-create");
        String foreignVendorOrderNo = "O-" + token("foreign-vendor-create");
        int inputRowsBefore = countItemsByMaterial(local.inputMaterialId);
        int outputRowsBefore = countItemsByMaterial(local.outputMaterialId);
        operationLogService.clear();

        assertThrows(ServiceException.class, () -> orderService.createOrder(
                orderRequest(foreignPlanOrderNo, local.projectId, foreign.planId, local.vendorId,
                        local.inputMaterialId, local.outputMaterialId), OPERATOR_USER_ID));
        assertThrows(ServiceException.class, () -> orderService.createOrder(
                orderRequest(foreignVendorOrderNo, local.projectId, local.planId, foreign.vendorId,
                        local.inputMaterialId, local.outputMaterialId), OPERATOR_USER_ID));

        assertNull(orderMapper.selectByOrderNo(foreignPlanOrderNo));
        assertNull(orderMapper.selectByOrderNo(foreignVendorOrderNo));
        assertEquals(inputRowsBefore, countItemsByMaterial(local.inputMaterialId));
        assertEquals(outputRowsBefore, countItemsByMaterial(local.outputMaterialId));
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testUpdateOrder_rejectsForeignPlanAndVendorWithoutSideEffects() {
        Fixture local = createReadyFixture(token("tenant-update-local"));
        Fixture foreign = createReadyFixtureForTenant(TENANT_ID + 1,
                token("tenant-update-foreign"));
        ProjectOutsourcingOrderDO before = orderMapper.selectById(local.orderId);
        List<ProjectOutsourcingOrderItemDO> beforeItems = orderItems(local.orderId);
        operationLogService.clear();

        ProjectOutsourcingOrderSaveDTO foreignPlan = updateRequest(before, beforeItems);
        foreignPlan.setPlanApprovalId(foreign.planId);
        foreignPlan.setRemark("must reject foreign plan");
        assertThrows(ServiceException.class,
                () -> orderService.updateOrder(foreignPlan, OPERATOR_USER_ID));

        ProjectOutsourcingOrderSaveDTO foreignVendor = updateRequest(before, beforeItems);
        foreignVendor.setVendorId(foreign.vendorId);
        foreignVendor.setRemark("must reject foreign vendor");
        assertThrows(ServiceException.class,
                () -> orderService.updateOrder(foreignVendor, OPERATOR_USER_ID));

        assertOrderAggregateUnchanged(before, beforeItems);
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testReleaseOrder_rejectsForeignPlanAndVendorWithoutSideEffects() {
        Fixture foreign = createReadyFixtureForTenant(TENANT_ID + 1,
                token("tenant-release-foreign"));
        Fixture foreignPlan = createReadyFixture(token("tenant-release-plan"));
        Fixture foreignVendor = createReadyFixture(token("tenant-release-vendor"));
        List<Long> foreignPlanItemIds = itemIds(foreignPlan.orderId);
        List<Long> foreignVendorItemIds = itemIds(foreignVendor.orderId);

        ProjectOutsourcingOrderDO planTampered = orderMapper.selectById(foreignPlan.orderId);
        planTampered.setPlanApprovalId(foreign.planId);
        assertEquals(1, orderMapper.updateById(planTampered));
        ProjectOutsourcingOrderDO vendorTampered = orderMapper.selectById(foreignVendor.orderId);
        vendorTampered.setVendorId(foreign.vendorId);
        assertEquals(1, orderMapper.updateById(vendorTampered));
        operationLogService.clear();

        String planRequestId = token("release-foreign-plan");
        String vendorRequestId = token("release-foreign-vendor");
        assertThrows(ServiceException.class, () -> orderService.releaseOrder(
                foreignPlan.orderId, action(planRequestId, "reject foreign plan"), OPERATOR_USER_ID));
        assertThrows(ServiceException.class, () -> orderService.releaseOrder(
                foreignVendor.orderId, action(vendorRequestId, "reject foreign vendor"), OPERATOR_USER_ID));

        assertDraftReleaseFacts(foreignPlan.orderId, foreignPlanItemIds);
        assertDraftReleaseFacts(foreignVendor.orderId, foreignVendorItemIds);
        assertTrue(commandRows(planRequestId).isEmpty());
        assertTrue(commandRows(vendorRequestId).isEmpty());
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testReleaseOrder_sameRequestReturnsSameFactsAndDifferentPayloadConflicts() {
        Fixture fixture = createReadyFixture(token("release-idempotency"));
        String requestId = token("release-request");
        ProjectOutsourcingActionDTO action = action(requestId, "approved release");

        orderService.releaseOrder(fixture.orderId, action, OPERATOR_USER_ID);
        ProjectOutsourcingOrderDO firstRelease = orderMapper.selectById(fixture.orderId);
        LocalDateTime releasedAt = firstRelease.getReleasedAt();
        List<Long> firstItemIds = itemIds(fixture.orderId);

        orderService.releaseOrder(fixture.orderId, action(requestId, "approved release"),
                OPERATOR_USER_ID);

        ProjectOutsourcingOrderDO repeated = orderMapper.selectById(fixture.orderId);
        assertEquals("RELEASED", repeated.getStatus());
        assertEquals(OPERATOR_USER_ID, repeated.getReleasedBy());
        assertEquals(releasedAt, repeated.getReleasedAt());
        assertEquals(firstItemIds, itemIds(fixture.orderId));
        List<ProjectOutsourcingCommandDedupDO> completedRows = commandRows(requestId);
        assertEquals(1, completedRows.size());
        ProjectOutsourcingCommandDedupDO completed = completedRows.get(0);
        assertEquals("SUCCEEDED", completed.getStatus());
        assertDedupLongValue(completed, "orderId", fixture.orderId);
        assertEquals("RELEASED", completed.getResultJson().get("status"));
        assertDedupOccurredAt(completed, releasedAt);

        ServiceException conflict = assertThrows(ServiceException.class,
                () -> orderService.releaseOrder(fixture.orderId,
                        action(requestId, "changed release reason"), OPERATOR_USER_ID));
        assertTrue(hasMessage(conflict));
        assertEquals(1, commandRows(requestId).size());
        assertEquals(releasedAt, orderMapper.selectById(fixture.orderId).getReleasedAt());
    }

    @Test
    void testReleaseOrder_sameRequestAndPayloadConvergesUnderConcurrentDedupLock() throws Exception {
        Fixture fixture = createReadyFixture(token("rel-conc"));
        String requestId = token("rel-req");
        List<Long> draftItemIds = itemIds(fixture.orderId);
        operationLogService.clear();

        CountDownLatch firstDedupInserted = new CountDownLatch(1);
        CountDownLatch secondDedupInsertAttempted = new CountDownLatch(1);
        CountDownLatch releaseFirstTransaction = new CountDownLatch(1);
        AtomicInteger dedupInsertCalls = new AtomicInteger();
        ProjectOutsourcingCommandDedupMapper realMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectOutsourcingCommandDedupMapper.class);
        doAnswer(invocation -> dedupInsertProbe(realMapper, invocation.getArgument(0), requestId,
                dedupInsertCalls, firstDedupInserted, secondDedupInsertAttempted,
                releaseFirstTransaction))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<Outcome> first = null;
        Future<Outcome> second = null;
        try {
            first = executor.submit(() -> invokeWithTenant(() -> orderService.releaseOrder(
                    fixture.orderId, action(requestId, "concurrent release"), OPERATOR_USER_ID)));
            assertTrue(firstDedupInserted.await(10, TimeUnit.SECONDS),
                    "first release must insert and hold the dedup row");

            second = executor.submit(() -> invokeWithTenant(() -> orderService.releaseOrder(
                    fixture.orderId, action(requestId, "concurrent release"), OPERATOR_USER_ID)));
            assertTrue(secondDedupInsertAttempted.await(10, TimeUnit.SECONDS),
                    "second release must attempt the same unique dedup insert");
            Thread.sleep(500L);
            assertFalse(second.isDone(),
                    "second unique insert must wait while the first dedup row is uncommitted");

            releaseFirstTransaction.countDown();
            Outcome firstOutcome = first.get(30, TimeUnit.SECONDS);
            Outcome secondOutcome = second.get(30, TimeUnit.SECONDS);
            assertNull(firstOutcome.failure, firstOutcome.toString());
            assertNull(secondOutcome.failure, secondOutcome.toString());

            ProjectOutsourcingOrderDO released = orderMapper.selectById(fixture.orderId);
            List<ProjectOutsourcingCommandDedupDO> dedupRows = commandRows(requestId);
            assertEquals("RELEASED", released.getStatus());
            assertEquals(OPERATOR_USER_ID, released.getReleasedBy());
            assertNotNull(released.getReleasedAt());
            assertEquals(draftItemIds, itemIds(fixture.orderId),
                    "concurrent replay must not create a second item fact set");
            assertEquals(2, orderItems(fixture.orderId).size());
            assertEquals(1, dedupRows.size());
            assertEquals("SUCCEEDED", dedupRows.get(0).getStatus());
            assertEquals(fixture.orderId, dedupRows.get(0).getResultId());
            assertEquals(2, dedupInsertCalls.get(), "both callers must attempt the unique dedup insert");
            assertEquals(1, operationLogService.size(),
                    "idempotent replay must not emit a second release operation log");
            ProjectOperationLogCreateReqDTO releaseLog = operationLogService.singleRecord();
            assertEquals("outsourcing_order_release", releaseLog.getActionType());
            assertEquals(fixture.orderId, releaseLog.getBizId());
        } finally {
            releaseFirstTransaction.countDown();
            if (first != null) {
                first.cancel(true);
            }
            if (second != null) {
                second.cancel(true);
            }
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void testReleaseOrder_lateOperationLogFailureRollsBackAggregateAndDedup() {
        Fixture fixture = createReadyFixture(token("late-rollback"));
        String requestId = token("late-request");
        List<ProjectOutsourcingOrderItemDO> beforeItems = orderItems(fixture.orderId);
        operationLogService.clear();
        doThrow(new IllegalStateException("late operation log failure"))
                .when(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        assertThrows(IllegalStateException.class, () -> orderService.releaseOrder(
                fixture.orderId, action(requestId, "rollback release"), OPERATOR_USER_ID));

        ProjectOutsourcingOrderDO persisted = orderMapper.selectById(fixture.orderId);
        List<ProjectOutsourcingOrderItemDO> afterItems = orderItems(fixture.orderId);
        assertEquals("DRAFT", persisted.getStatus());
        assertNull(persisted.getReleasedBy());
        assertNull(persisted.getReleasedAt());
        assertEquals(itemIds(beforeItems), itemIds(afterItems));
        for (ProjectOutsourcingOrderItemDO item : afterItems) {
            assertDecimal("0.0000", item.getSettlementQuantity());
        }
        assertTrue(commandRows(requestId).isEmpty(), "late failure must roll back the dedup row");
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testCreateVendor_lateOperationLogFailureRollsBackVendor() {
        String vendorCode = "V-" + token("create-vendor-log-rollback");
        operationLogService.clear();
        failOperationLog("create vendor operation log failure");

        assertThrows(IllegalStateException.class, () -> vendorService.createVendor(
                vendorRequest(vendorCode, "Create rollback vendor"), OPERATOR_USER_ID));

        assertNull(vendorMapper.selectByVendorCode(vendorCode));
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testUpdateVendor_lateOperationLogFailureRestoresVendor() {
        String vendorCode = "V-" + token("update-vendor-log-rollback");
        Long vendorId = vendorService.createVendor(
                vendorRequest(vendorCode, "Original vendor"), OPERATOR_USER_ID);
        ProjectOutsourcingVendorDO before = vendorMapper.selectById(vendorId);
        ProjectOutsourcingVendorSaveDTO update = vendorRequest(vendorCode, "Changed vendor");
        update.setId(vendorId);
        update.setRemark("remark that must roll back");
        operationLogService.clear();
        failOperationLog("update vendor operation log failure");

        assertThrows(IllegalStateException.class,
                () -> vendorService.updateVendor(update, OPERATOR_USER_ID));

        ProjectOutsourcingVendorDO persisted = vendorMapper.selectById(vendorId);
        assertEquals(before.getVendorCode(), persisted.getVendorCode());
        assertEquals(before.getVendorName(), persisted.getVendorName());
        assertEquals(before.getRemark(), persisted.getRemark());
        assertEquals(before.getStatus(), persisted.getStatus());
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testCreateOrder_lateOperationLogFailureRollsBackAggregate() {
        Fixture fixture = createReadyFixture(token("create-order-log-rollback"));
        String orderNo = "O-" + token("failed-create-log");
        int inputRowsBefore = countItemsByMaterial(fixture.inputMaterialId);
        int outputRowsBefore = countItemsByMaterial(fixture.outputMaterialId);
        operationLogService.clear();
        failOperationLog("create order operation log failure");

        assertThrows(IllegalStateException.class, () -> orderService.createOrder(
                orderRequest(orderNo, fixture.projectId, fixture.planId, fixture.vendorId,
                        fixture.inputMaterialId, fixture.outputMaterialId), OPERATOR_USER_ID));

        assertNull(orderMapper.selectByOrderNo(orderNo));
        assertEquals(inputRowsBefore, countItemsByMaterial(fixture.inputMaterialId));
        assertEquals(outputRowsBefore, countItemsByMaterial(fixture.outputMaterialId));
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testUpdateOrder_lateOperationLogFailureRestoresAggregate() {
        Fixture fixture = createReadyFixture(token("update-order-log-rollback"));
        ProjectOutsourcingOrderDO before = orderMapper.selectById(fixture.orderId);
        List<ProjectOutsourcingOrderItemDO> beforeItems = orderItems(fixture.orderId);
        ProjectOutsourcingOrderSaveDTO update = updateRequest(before, beforeItems);
        update.setRemark("remark that must roll back after log failure");
        update.getItems().get(0).setPlannedQuantity(new BigDecimal("12.0000"));
        operationLogService.clear();
        failOperationLog("update order operation log failure");

        assertThrows(IllegalStateException.class,
                () -> orderService.updateOrder(update, OPERATOR_USER_ID));

        assertOrderAggregateUnchanged(before, beforeItems);
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testDeleteOrder_lateOperationLogFailureRestoresAggregate() {
        Fixture fixture = createReadyFixture(token("delete-order-log-rollback"));
        ProjectOutsourcingOrderDO before = orderMapper.selectById(fixture.orderId);
        List<ProjectOutsourcingOrderItemDO> beforeItems = orderItems(fixture.orderId);
        operationLogService.clear();
        failOperationLog("delete order operation log failure");

        assertThrows(IllegalStateException.class, () -> orderService.deleteOrder(
                fixture.orderId, action(token("delete-order-log"),
                        "rollback order delete"), OPERATOR_USER_ID));

        assertOrderAggregateUnchanged(before, beforeItems);
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testCreateOrder_secondItemFailureRollsBackOrderAndFirstItem() {
        Fixture fixture = createReadyFixture(token("create-item-rollback"));
        String orderNo = "O-" + token("failed-create");
        int inputRowsBefore = countItemsByMaterial(fixture.inputMaterialId);
        int outputRowsBefore = countItemsByMaterial(fixture.outputMaterialId);
        failSecondOrderItemInsert("create second item failure");

        assertThrows(IllegalStateException.class, () -> orderService.createOrder(
                orderRequest(orderNo, fixture.projectId, fixture.planId, fixture.vendorId,
                        fixture.inputMaterialId, fixture.outputMaterialId), OPERATOR_USER_ID));

        assertNull(orderMapper.selectByOrderNo(orderNo));
        assertEquals(inputRowsBefore, countItemsByMaterial(fixture.inputMaterialId));
        assertEquals(outputRowsBefore, countItemsByMaterial(fixture.outputMaterialId));
    }

    @Test
    void testUpdateOrder_replacementFailureRestoresOriginalAggregate() {
        Fixture fixture = createReadyFixture(token("update-item-rollback"));
        ProjectOutsourcingOrderDO beforeOrder = orderMapper.selectById(fixture.orderId);
        List<ProjectOutsourcingOrderItemDO> beforeItems = orderItems(fixture.orderId);
        ProjectOutsourcingOrderSaveDTO update = updateRequest(beforeOrder, beforeItems);
        update.setRemark("remark that must roll back");
        update.getItems().get(0).setPlannedQuantity(new BigDecimal("12.0000"));
        failSecondOrderItemInsert("update second item failure");

        assertThrows(IllegalStateException.class,
                () -> orderService.updateOrder(update, OPERATOR_USER_ID));

        ProjectOutsourcingOrderDO persisted = orderMapper.selectById(fixture.orderId);
        List<ProjectOutsourcingOrderItemDO> persistedItems = orderItems(fixture.orderId);
        assertEquals(beforeOrder.getRemark(), persisted.getRemark());
        assertEquals(itemIds(beforeItems), itemIds(persistedItems));
        assertDecimal("10.0000", itemByRole(persistedItems, "INPUT").getPlannedQuantity());
        assertDecimal("8.0000", itemByRole(persistedItems, "OUTPUT").getPlannedQuantity());
    }

    @Test
    void testDisableVendor_lateOperationLogFailureRollsBackStatusAndDedup() {
        Fixture fixture = createReadyFixture(token("disable-log-rollback"));
        String requestId = token("disable-log-request");
        operationLogService.clear();
        failOperationLog("disable operation log failure");

        assertThrows(IllegalStateException.class, () -> vendorService.disableVendor(
                fixture.vendorId, action(requestId, "rollback disable"), OPERATOR_USER_ID));

        assertEquals("ACTIVE", vendorMapper.selectById(fixture.vendorId).getStatus());
        assertTrue(commandRows(requestId).isEmpty());
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testDeleteVendor_lateOperationLogFailureRollsBackDeleteAndDedup() {
        String vendorCode = "V-" + token("delete-log-rollback");
        Long vendorId = vendorService.createVendor(
                vendorRequest(vendorCode, "Delete rollback vendor"), OPERATOR_USER_ID);
        String requestId = token("delete-log-request");
        operationLogService.clear();
        failOperationLog("delete operation log failure");

        assertThrows(IllegalStateException.class, () -> vendorService.deleteVendor(
                vendorId, action(requestId, "rollback delete"), OPERATOR_USER_ID));

        assertEquals("ACTIVE", vendorMapper.selectById(vendorId).getStatus());
        assertTrue(commandRows(requestId).isEmpty());
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testCancelOrder_lateOperationLogFailureRollsBackStateAndDedup() {
        Fixture fixture = createReadyFixture(token("cancel-log-rollback"));
        String requestId = token("cancel-log-request");
        operationLogService.clear();
        failOperationLog("cancel operation log failure");

        assertThrows(IllegalStateException.class, () -> orderService.cancelOrder(
                fixture.orderId, action(requestId, "rollback cancel"), OPERATOR_USER_ID));

        ProjectOutsourcingOrderDO persisted = orderMapper.selectById(fixture.orderId);
        assertEquals("DRAFT", persisted.getStatus());
        assertNull(persisted.getCancelReason());
        assertNull(persisted.getReleasedBy());
        assertNull(persisted.getReleasedAt());
        assertTrue(commandRows(requestId).isEmpty());
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testCancelOrder_draftOrderPersistsCancelledFacts() {
        Fixture fixture = createReadyFixture(token("cancel-draft"));
        String requestId = token("cancel-draft-request");
        operationLogService.clear();

        orderService.cancelOrder(fixture.orderId,
                action(requestId, "cancel draft order"), OPERATOR_USER_ID);

        ProjectOutsourcingOrderDO cancelled = orderMapper.selectById(fixture.orderId);
        assertEquals("CANCELLED", cancelled.getStatus());
        assertEquals("cancel draft order", cancelled.getCancelReason());
        assertNull(cancelled.getReleasedBy());
        assertNull(cancelled.getReleasedAt());
        assertEquals("SUCCEEDED", commandRows(requestId).get(0).getStatus());
        assertEquals("outsourcing_order_cancel", operationLogService.singleRecord().getActionType());
    }

    @Test
    void testCancelOrder_releasedOrderPreservesReleaseFacts() {
        Fixture fixture = createReadyFixture(token("cancel-released"));
        orderService.releaseOrder(fixture.orderId,
                action(token("release-before-cancel"), "release before cancel"), OPERATOR_USER_ID);
        ProjectOutsourcingOrderDO released = orderMapper.selectById(fixture.orderId);
        LocalDateTime releasedAt = released.getReleasedAt();
        String requestId = token("cancel-released-request");
        operationLogService.clear();

        orderService.cancelOrder(fixture.orderId,
                action(requestId, "cancel released order"), OPERATOR_USER_ID);

        ProjectOutsourcingOrderDO cancelled = orderMapper.selectById(fixture.orderId);
        assertEquals("CANCELLED", cancelled.getStatus());
        assertEquals("cancel released order", cancelled.getCancelReason());
        assertEquals(OPERATOR_USER_ID, cancelled.getReleasedBy());
        assertEquals(releasedAt, cancelled.getReleasedAt());
        assertEquals("SUCCEEDED", commandRows(requestId).get(0).getStatus());
        assertEquals("outsourcing_order_cancel", operationLogService.singleRecord().getActionType());
    }

    @Test
    void testCancelOrder_releasedOrderWithConfirmedIssueIsRejectedWithoutSideEffects() {
        Fixture fixture = createReadyFixture(token("cancel-child"));
        orderService.releaseOrder(fixture.orderId,
                action(token("release-child"), "release before child fact"), OPERATOR_USER_ID);
        new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource()).update(
                "INSERT INTO project_outsourcing_issue "
                        + "(issue_no, order_id, project_id, status, tenant_id) VALUES (?, ?, ?, ?, ?)",
                "I-" + token("confirmed-child"), fixture.orderId, fixture.projectId,
                "CONFIRMED", TENANT_ID);
        String requestId = token("cancel-child-request");
        operationLogService.clear();

        assertThrows(ServiceException.class, () -> orderService.cancelOrder(fixture.orderId,
                action(requestId, "must reject confirmed child"), OPERATOR_USER_ID));

        ProjectOutsourcingOrderDO persisted = orderMapper.selectById(fixture.orderId);
        assertEquals("RELEASED", persisted.getStatus());
        assertNull(persisted.getCancelReason());
        assertTrue(commandRows(requestId).isEmpty());
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testDeleteVendor_logicallyDeletedHistoricalOrderStillBlocksDelete() {
        Fixture fixture = createReadyFixture(token("vendor-history"));
        orderService.deleteOrder(fixture.orderId,
                action(token("delete-history-order"), "delete historical order"), OPERATOR_USER_ID);
        assertNull(orderMapper.selectById(fixture.orderId));
        String requestId = token("delete-referenced-vendor");

        ServiceException referenced = assertThrows(ServiceException.class,
                () -> vendorService.deleteVendor(fixture.vendorId,
                        action(requestId, "delete referenced vendor"), OPERATOR_USER_ID));

        assertTrue(hasMessage(referenced));
        assertNotNull(vendorMapper.selectById(fixture.vendorId));
        assertTrue(commandRows(requestId).isEmpty(),
                "reference rejection must roll back its pending dedup row");
    }

    @Test
    void testDeleteVendor_otherTenantOrderReferenceDoesNotBlock() {
        String vendorCode = "V-" + token("cross-tenant-delete");
        Long vendorId = vendorService.createVendor(
                vendorRequest(vendorCode, "Tenant-owned vendor"), OPERATOR_USER_ID);
        Long otherTenantId = TENANT_ID + 1;
        Fixture otherTenantFixture;
        TenantContextHolder.setTenantId(otherTenantId);
        try {
            otherTenantFixture = createReadyFixture(token("other-tenant-reference"));
            ProjectOutsourcingOrderDO otherTenantOrder = orderMapper.selectById(otherTenantFixture.orderId);
            otherTenantOrder.setVendorId(vendorId);
            assertEquals(1, orderMapper.updateById(otherTenantOrder));
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }
        String requestId = token("delete-cross-tenant-vendor");

        vendorService.deleteVendor(vendorId,
                action(requestId, "delete tenant-owned vendor"), OPERATOR_USER_ID);

        assertNull(vendorMapper.selectById(vendorId));
        ProjectOutsourcingCommandDedupDO completed = commandRows(requestId).get(0);
        assertEquals("SUCCEEDED", completed.getStatus());
        assertDedupLongValue(completed, "vendorId", vendorId);
        TenantContextHolder.setTenantId(otherTenantId);
        try {
            assertNotNull(orderMapper.selectById(otherTenantFixture.orderId));
        } finally {
            TenantContextHolder.setTenantId(TENANT_ID);
        }
    }

    @Test
    void testOrderDataPermission_deniesReadItemsAndReleaseWithoutSideEffects() {
        Fixture fixture = createReadyFixture(token("order-data-permission"));
        String requestId = token("denied-release-request");
        LoginUser loginUser = noProjectPermissionLoginUser();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null));
        try {
            assertNull(orderService.getOrder(fixture.orderId));
            assertThrows(ServiceException.class,
                    () -> orderService.getOrderItems(fixture.orderId));
            assertNotNull(DataPermissionUtils.executeIgnore(
                    () -> orderMapper.selectById(fixture.orderId)),
                    "data-permission bypass must expose the same-tenant row");

            TenantContextHolder.setTenantId(TENANT_ID + 1);
            try {
                assertNull(DataPermissionUtils.executeIgnore(
                        () -> orderMapper.selectById(fixture.orderId)),
                        "data-permission bypass must retain tenant isolation");
            } finally {
                TenantContextHolder.setTenantId(TENANT_ID);
            }

            assertThrows(ServiceException.class, () -> orderService.releaseOrder(
                    fixture.orderId, action(requestId, "denied release"), OPERATOR_USER_ID));
        } finally {
            SecurityContextHolder.clearContext();
        }

        ProjectOutsourcingOrderDO persisted = orderMapper.selectById(fixture.orderId);
        assertEquals("DRAFT", persisted.getStatus());
        assertNull(persisted.getReleasedBy());
        assertNull(persisted.getReleasedAt());
        assertTrue(commandRows(requestId).isEmpty());
    }

    @Test
    void testCreateOrder_usesProjectVisibilityInsteadOfPlanApplicantVisibility() {
        Fixture fixture = createReadyFixture(token("project-visible"));
        String orderNo = "O-" + token("project-visible-order");
        operationLogService.clear();
        LoginUser loginUser = loginUserWithDeptPermission(940L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null));
        try {
            Long orderId = orderService.createOrder(orderRequest(orderNo, fixture.projectId,
                    fixture.planId, fixture.vendorId, fixture.inputMaterialId,
                    fixture.outputMaterialId), OPERATOR_USER_ID);
            assertNotNull(orderId);
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertNotNull(orderMapper.selectByOrderNo(orderNo));
        assertEquals("outsourcing_order_create", operationLogService.singleRecord().getActionType());
    }

    @Test
    void testCreateOrder_rejectsPlanVisibleButProjectInvisibleWithoutSideEffects() {
        Fixture fixture = createReadyFixture(token("project-hidden"));
        ProjectBaseDO project = projectBaseMapper.selectById(fixture.projectId);
        project.setOwnerDeptId(942L);
        assertEquals(1, projectBaseMapper.updateById(project));
        ProjectPlanApprovalDO plan = planApprovalMapper.selectById(fixture.planId);
        plan.setApplicantDeptId(940L);
        assertEquals(1, planApprovalMapper.updateById(plan));
        String orderNo = "O-" + token("project-hidden-order");
        operationLogService.clear();
        LoginUser loginUser = loginUserWithDeptPermission(940L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null));
        try {
            assertThrows(ServiceException.class, () -> orderService.createOrder(
                    orderRequest(orderNo, fixture.projectId, fixture.planId, fixture.vendorId,
                            fixture.inputMaterialId, fixture.outputMaterialId), OPERATOR_USER_ID));
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertNull(orderMapper.selectByOrderNo(orderNo));
        assertEquals(0, operationLogService.size());
    }

    @Test
    void testReleaseOrder_freezesVendorMaterialAndSettlementFacts() {
        Fixture fixture = createReadyFixture(token("frozen-facts"));

        orderService.releaseOrder(fixture.orderId,
                action(token("freeze-release"), "freeze release facts"), OPERATOR_USER_ID);

        ProjectOutsourcingOrderDO released = orderMapper.selectById(fixture.orderId);
        List<ProjectOutsourcingOrderItemDO> releasedItems = orderItems(fixture.orderId);
        ProjectOutsourcingOrderItemDO input = itemByRole(releasedItems, "INPUT");
        ProjectOutsourcingOrderItemDO output = itemByRole(releasedItems, "OUTPUT");
        assertEquals("RELEASED", released.getStatus());
        assertEquals(fixture.vendorCode, released.getVendorCodeSnapshot());
        assertEquals(fixture.vendorName, released.getVendorNameSnapshot());
        assertEquals(fixture.inputMaterialCode, input.getMaterialCodeSnapshot());
        assertEquals(fixture.inputMaterialName, input.getMaterialNameSnapshot());
        assertEquals("MYSQL-T4", input.getSpecModelSnapshot());
        assertEquals("piece", input.getUnitSnapshot());
        assertEquals("FIXED", input.getSettlementBasis());
        assertDecimal("1.0000", input.getSettlementQuantity());
        assertDecimal("100.00", input.getTaxIncludedUnitPrice());
        assertDecimal("0.1300", input.getTaxRate());
        assertEquals(fixture.outputMaterialCode, output.getMaterialCodeSnapshot());
        assertEquals(fixture.outputMaterialName, output.getMaterialNameSnapshot());
        assertEquals("MYSQL-T4", output.getSpecModelSnapshot());
        assertEquals("piece", output.getUnitSnapshot());
        assertEquals("PROCESSED_OUTPUT", output.getSettlementBasis());
        assertDecimal("8.0000", output.getSettlementQuantity());
        assertDecimal("20.00", output.getTaxIncludedUnitPrice());
        assertDecimal("0.0600", output.getTaxRate());

        ProjectOutsourcingVendorSaveDTO renamedVendor = vendorRequest(
                fixture.vendorCode, "Vendor renamed after release");
        renamedVendor.setId(fixture.vendorId);
        vendorService.updateVendor(renamedVendor, OPERATOR_USER_ID);
        ProjectMaterialDO renamedMaterial = materialMapper.selectById(fixture.outputMaterialId);
        renamedMaterial.setMaterialCode(token("renamed-material"));
        renamedMaterial.setMaterialName("Material renamed after release");
        renamedMaterial.setSpecModel("RENAMED-SPEC");
        renamedMaterial.setUnit("kg");
        materialMapper.updateById(renamedMaterial);

        ProjectOutsourcingOrderSaveDTO forbiddenUpdate = updateRequest(released, releasedItems);
        forbiddenUpdate.getItems().get(1).setTaxIncludedUnitPrice(new BigDecimal("999.99"));
        ServiceException frozen = assertThrows(ServiceException.class,
                () -> orderService.updateOrder(forbiddenUpdate, OPERATOR_USER_ID));
        assertTrue(hasMessage(frozen));

        ProjectOutsourcingOrderDO afterMasterChanges = orderMapper.selectById(fixture.orderId);
        List<ProjectOutsourcingOrderItemDO> afterItems = orderItems(fixture.orderId);
        ProjectOutsourcingOrderItemDO afterOutput = itemByRole(afterItems, "OUTPUT");
        assertEquals(fixture.vendorCode, afterMasterChanges.getVendorCodeSnapshot());
        assertEquals(fixture.vendorName, afterMasterChanges.getVendorNameSnapshot());
        assertEquals(fixture.outputMaterialCode, afterOutput.getMaterialCodeSnapshot());
        assertEquals(fixture.outputMaterialName, afterOutput.getMaterialNameSnapshot());
        assertEquals("MYSQL-T4", afterOutput.getSpecModelSnapshot());
        assertEquals("piece", afterOutput.getUnitSnapshot());
        assertEquals("PROCESSED_OUTPUT", afterOutput.getSettlementBasis());
        assertDecimal("8.0000", afterOutput.getSettlementQuantity());
        assertDecimal("20.00", afterOutput.getTaxIncludedUnitPrice());
        assertDecimal("0.0600", afterOutput.getTaxRate());
    }

    @Test
    void testDisableFirst_releaseWaitsOnSameVendorRowAndObservesDisabledState() throws Exception {
        assertVendorLockSerializes(false);
    }

    @Test
    void testReleaseFirst_disableWaitsOnSameVendorRowAndBothCommitInSerialOrder() throws Exception {
        assertVendorLockSerializes(true);
    }

    @Test
    void testOrderItemLockRead_afterStaleSnapshotWaitsForOrderLockAndSeesCommittedInsert()
            throws Exception {
        Fixture fixture = createReadyFixture(token("item-current"));
        int initialItemCount = orderItems(fixture.orderId).size();
        ProjectMaterialDO lateMaterial = material("LATE-" + token("item-current"),
                "Late input material", "12.34");
        materialMapper.insert(lateMaterial);

        ProjectOutsourcingOrderItemDO lateItem = ProjectOutsourcingOrderItemDO.builder()
                .orderId(fixture.orderId)
                .itemRole("INPUT")
                .materialId(lateMaterial.getId())
                .materialCodeSnapshot(lateMaterial.getMaterialCode())
                .materialNameSnapshot(lateMaterial.getMaterialName())
                .specModelSnapshot(lateMaterial.getSpecModel())
                .unitSnapshot(lateMaterial.getUnit())
                .plannedQuantity(new BigDecimal("1.0000"))
                .cancelledQuantity(BigDecimal.ZERO)
                .settlementBasis("FIXED")
                .settlementQuantity(BigDecimal.ZERO)
                .taxIncludedUnitPrice(lateMaterial.getReferencePrice())
                .taxRate(new BigDecimal("0.1300"))
                .remark("committed after the reader snapshot")
                .build();
        lateItem.setTenantId(TENANT_ID);

        ProjectOutsourcingOrderMapper realOrderMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectOutsourcingOrderMapper.class);
        ProjectOutsourcingOrderItemMapper realItemMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectOutsourcingOrderItemMapper.class);
        TransactionTemplate repeatableRead = new TransactionTemplate(transactionManager);
        repeatableRead.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);

        CountDownLatch writerLockedOrder = new CountDownLatch(1);
        CountDownLatch readerEstablishedSnapshot = new CountDownLatch(1);
        CountDownLatch readerAttemptedOrderLock = new CountDownLatch(1);
        CountDownLatch readerReturnedFromOrderLock = new CountDownLatch(1);
        CountDownLatch allowWriterCommit = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<?> writer = null;
        Future<List<ProjectOutsourcingOrderItemDO>> reader = null;
        try {
            writer = executor.submit(() -> {
                TenantContextHolder.setTenantId(TENANT_ID);
                try {
                    repeatableRead.execute(status -> {
                        assertNotNull(realOrderMapper.selectByIdForUpdate(fixture.orderId));
                        writerLockedOrder.countDown();
                        awaitLatch(readerEstablishedSnapshot, "reader snapshot");
                        awaitLatch(readerAttemptedOrderLock, "reader order lock attempt");
                        awaitLatch(allowWriterCommit, "writer commit");
                        assertEquals(1, realItemMapper.insert(lateItem));
                        assertNotNull(lateItem.getId());
                        return null;
                    });
                } finally {
                    TenantContextHolder.clear();
                }
            });
            assertTrue(writerLockedOrder.await(10, TimeUnit.SECONDS),
                    "writer must hold the order row before the reader starts");

            reader = executor.submit(() -> {
                TenantContextHolder.setTenantId(TENANT_ID);
                try {
                    return repeatableRead.execute(status -> {
                        List<ProjectOutsourcingOrderItemDO> staleSnapshot =
                                realItemMapper.selectListByOrderId(fixture.orderId);
                        assertEquals(initialItemCount, staleSnapshot.size(),
                                "reader must establish a snapshot before the late item exists");
                        readerEstablishedSnapshot.countDown();
                        readerAttemptedOrderLock.countDown();
                        assertNotNull(realOrderMapper.selectByIdForUpdate(fixture.orderId));
                        readerReturnedFromOrderLock.countDown();
                        return realItemMapper.selectListByOrderIdForUpdate(fixture.orderId);
                    });
                } finally {
                    TenantContextHolder.clear();
                }
            });
            assertTrue(readerAttemptedOrderLock.await(10, TimeUnit.SECONDS),
                    "reader must attempt the order row lock after establishing its snapshot");
            assertFalse(readerReturnedFromOrderLock.await(500, TimeUnit.MILLISECONDS),
                    "reader order lock must wait while the writer holds the row");

            allowWriterCommit.countDown();
            writer.get(30, TimeUnit.SECONDS);
            List<ProjectOutsourcingOrderItemDO> lockedItems = reader.get(30, TimeUnit.SECONDS);
            assertEquals(0, readerReturnedFromOrderLock.getCount(),
                    "reader order lock must return after the writer commits");
            assertEquals(initialItemCount + 1, lockedItems.size(),
                    "SELECT FOR UPDATE must read the latest committed item set");
            assertTrue(itemIds(lockedItems).contains(lateItem.getId()),
                    "current read must include the item committed after the stale snapshot");
        } finally {
            allowWriterCommit.countDown();
            if (writer != null) {
                writer.cancel(true);
            }
            if (reader != null) {
                reader.cancel(true);
            }
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private void assertVendorLockSerializes(boolean releaseFirst) throws Exception {
        Fixture fixture = createReadyFixture(token(releaseFirst ? "release-first" : "disable-first"));
        String releaseRequestId = token("concurrent-release");
        String disableRequestId = token("concurrent-disable");
        CountDownLatch firstLocked = new CountDownLatch(1);
        CountDownLatch secondAttempted = new CountDownLatch(1);
        CountDownLatch secondReturned = new CountDownLatch(1);
        CountDownLatch releaseFirstLock = new CountDownLatch(1);
        AtomicInteger lockCalls = new AtomicInteger();
        ProjectOutsourcingVendorMapper realMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectOutsourcingVendorMapper.class);
        doAnswer(invocation -> vendorLockProbe(realMapper, fixture.vendorId, lockCalls,
                firstLocked, secondAttempted, secondReturned, releaseFirstLock))
                .when(vendorMapper).selectByIdForUpdate(eq(fixture.vendorId));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<Outcome> first = null;
        Future<Outcome> second = null;
        try {
            first = executor.submit(() -> invokeWithTenant(releaseFirst
                    ? () -> orderService.releaseOrder(fixture.orderId,
                    action(releaseRequestId, "release wins vendor lock"), OPERATOR_USER_ID)
                    : () -> vendorService.disableVendor(fixture.vendorId,
                    action(disableRequestId, "disable wins vendor lock"), OPERATOR_USER_ID)));
            assertTrue(firstLocked.await(10, TimeUnit.SECONDS), "first command must lock vendor row");

            second = executor.submit(() -> invokeWithTenant(releaseFirst
                    ? () -> vendorService.disableVendor(fixture.vendorId,
                    action(disableRequestId, "disable waits for release"), OPERATOR_USER_ID)
                    : () -> orderService.releaseOrder(fixture.orderId,
                    action(releaseRequestId, "release waits for disable"), OPERATOR_USER_ID)));
            assertTrue(secondAttempted.await(10, TimeUnit.SECONDS),
                    "second command must attempt the same vendor row lock");
            assertFalse(secondReturned.await(500, TimeUnit.MILLISECONDS),
                    "second vendor SELECT FOR UPDATE must wait for the first transaction");
            assertFalse(second.isDone(), "second command must remain blocked while the first lock is held");

            releaseFirstLock.countDown();
            Outcome firstOutcome = first.get(30, TimeUnit.SECONDS);
            Outcome secondOutcome = second.get(30, TimeUnit.SECONDS);
            assertNull(firstOutcome.failure, firstOutcome.toString());
            assertTrue(lockCalls.get() >= 2, "both commands must lock the same vendor row");
            assertTrue(secondReturned.getCount() == 0, "second vendor lock must eventually return");

            ProjectOutsourcingVendorDO vendor = vendorMapper.selectById(fixture.vendorId);
            ProjectOutsourcingOrderDO order = orderMapper.selectById(fixture.orderId);
            assertEquals("DISABLED", vendor.getStatus());
            if (releaseFirst) {
                assertNull(secondOutcome.failure, secondOutcome.toString());
                assertEquals("RELEASED", order.getStatus());
                assertEquals(1, commandRows(releaseRequestId).size());
                assertEquals(1, commandRows(disableRequestId).size());
            } else {
                assertTrue(secondOutcome.failure instanceof ServiceException, secondOutcome.toString());
                assertEquals("DRAFT", order.getStatus());
                assertTrue(commandRows(releaseRequestId).isEmpty(),
                        "failed release must roll back its pending dedup row");
                assertEquals(1, commandRows(disableRequestId).size());
            }
        } finally {
            releaseFirstLock.countDown();
            if (first != null) {
                first.cancel(true);
            }
            if (second != null) {
                second.cancel(true);
            }
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private ProjectOutsourcingVendorDO vendorLockProbe(ProjectOutsourcingVendorMapper realMapper,
                                                        Long vendorId, AtomicInteger lockCalls,
                                                        CountDownLatch firstLocked,
                                                        CountDownLatch secondAttempted,
                                                        CountDownLatch secondReturned,
                                                        CountDownLatch releaseFirstLock) throws Exception {
        int call = lockCalls.incrementAndGet();
        if (call == 1) {
            ProjectOutsourcingVendorDO locked = realMapper.selectByIdForUpdate(vendorId);
            firstLocked.countDown();
            if (!releaseFirstLock.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("vendor lock release timeout");
            }
            return locked;
        }
        if (call == 2) {
            secondAttempted.countDown();
            ProjectOutsourcingVendorDO locked = realMapper.selectByIdForUpdate(vendorId);
            secondReturned.countDown();
            return locked;
        }
        return realMapper.selectByIdForUpdate(vendorId);
    }

    private ProjectOutsourcingCommandDedupDO dedupLockProbe(
            ProjectOutsourcingCommandDedupMapper realMapper, String requestId,
            AtomicInteger lockCalls, CountDownLatch secondAttempted,
            CountDownLatch secondReturned) {
        int call = lockCalls.incrementAndGet();
        if (call == 2) {
            secondAttempted.countDown();
        }
        ProjectOutsourcingCommandDedupDO locked =
                realMapper.selectByRequestIdAndActionForUpdate(requestId, RELEASE_ACTION);
        if (call == 2) {
            secondReturned.countDown();
        }
        return locked;
    }

    private int dedupInsertProbe(ProjectOutsourcingCommandDedupMapper realMapper,
                                 ProjectOutsourcingCommandDedupDO row, String requestId,
                                 AtomicInteger insertCalls, CountDownLatch firstInserted,
                                 CountDownLatch secondInsertAttempted,
                                 CountDownLatch releaseFirstTransaction) throws Exception {
        int call = insertCalls.incrementAndGet();
        if (call == 2) {
            secondInsertAttempted.countDown();
        }
        int affectedRows = realMapper.insert(row);
        if (requestId.equals(row.getRequestId()) && RELEASE_ACTION.equals(row.getAction())) {
            if (call == 1) {
                firstInserted.countDown();
                if (!releaseFirstTransaction.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("dedup transaction release timeout");
                }
            }
        }
        return affectedRows;
    }

    private Outcome invokeWithTenant(CheckedAction action) {
        TenantContextHolder.setTenantId(TENANT_ID);
        try {
            action.run();
            return new Outcome(null);
        } catch (Throwable failure) {
            return new Outcome(failure);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void awaitLatch(CountDownLatch latch, String description) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError(description + " timeout");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(description + " interrupted", exception);
        }
    }

    private Fixture createReadyFixtureForTenant(Long tenantId, String token) {
        Long previousTenantId = TenantContextHolder.getTenantId();
        TenantContextHolder.setTenantId(tenantId);
        try {
            return createReadyFixture(token);
        } finally {
            if (previousTenantId == null) {
                TenantContextHolder.clear();
            } else {
                TenantContextHolder.setTenantId(previousTenantId);
            }
        }
    }

    private Fixture createReadyFixture(String token) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("P-" + token)
                .projectName("Project " + token)
                .ownerUserId(OPERATOR_USER_ID)
                .ownerDeptId(940L)
                .build();
        project.setTenantId(TenantContextHolder.getRequiredTenantId());
        assertEquals(1, projectBaseMapper.insert(project));
        assertNotNull(project.getId());

        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder()
                .planNo("OUT-PLAN-" + token)
                .projectId(project.getId())
                .planType("outsourcing")
                .status("approved")
                .applicantUserId(OPERATOR_USER_ID + 1)
                .applicantDeptId(941L)
                .approveTime(LocalDateTime.now())
                .build();
        plan.setTenantId(TenantContextHolder.getTenantId());
        planApprovalMapper.insert(plan);

        ProjectMaterialDO input = material("IN-" + token, "Input " + token, "100.00");
        ProjectMaterialDO output = material("OUT-" + token, "Output " + token, "20.00");
        materialMapper.insert(input);
        materialMapper.insert(output);

        String vendorCode = "V-" + token;
        String vendorName = "Vendor " + token;
        Long vendorId = vendorService.createVendor(vendorRequest(vendorCode, vendorName),
                OPERATOR_USER_ID);
        String orderNo = "O-" + token;
        Long orderId = orderService.createOrder(orderRequest(orderNo, project.getId(), plan.getId(), vendorId,
                input.getId(), output.getId()), OPERATOR_USER_ID);
        return new Fixture(project.getId(), vendorId, orderId, plan.getId(), input.getId(), output.getId(),
                vendorCode, vendorName, orderNo, input.getMaterialCode(), input.getMaterialName(),
                output.getMaterialCode(), output.getMaterialName());
    }

    private ProjectMaterialDO material(String code, String name, String referencePrice) {
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .materialCode(code)
                .materialName(name)
                .specModel("MYSQL-T4")
                .unit("piece")
                .safeStock(BigDecimal.ZERO)
                .maxStock(new BigDecimal("1000.0000"))
                .currentStock(BigDecimal.ZERO)
                .availableStock(BigDecimal.ZERO)
                .referencePrice(new BigDecimal(referencePrice))
                .status(0)
                .build();
        material.setTenantId(TenantContextHolder.getTenantId());
        return material;
    }

    private ProjectOutsourcingVendorSaveDTO vendorRequest(String code, String name) {
        ProjectOutsourcingVendorSaveDTO request = new ProjectOutsourcingVendorSaveDTO();
        request.setVendorCode(code);
        request.setName(name);
        request.setContactName("MYSQL contact");
        request.setContactPhone("13800000000");
        request.setTaxNumber("TAX-" + code);
        request.setDefaultTaxRate(new BigDecimal("0.1300"));
        request.setRemark("vendor MySQL fixture");
        return request;
    }

    private ProjectOutsourcingOrderSaveDTO orderRequest(String orderNo, Long projectId,
                                                         Long planId, Long vendorId,
                                                         Long inputMaterialId, Long outputMaterialId) {
        ProjectOutsourcingOrderSaveDTO request = new ProjectOutsourcingOrderSaveDTO();
        request.setOrderNo(orderNo);
        request.setProjectId(projectId);
        request.setPlanApprovalId(planId);
        request.setVendorId(vendorId);
        request.setOrderType("PROCESSING");
        request.setPlannedStartDate(LocalDate.of(2026, 7, 27));
        request.setPlannedEndDate(LocalDate.of(2026, 8, 15));
        request.setRemark("order MySQL fixture");

        ProjectOutsourcingOrderItemDTO input = new ProjectOutsourcingOrderItemDTO();
        input.setItemRole("INPUT");
        input.setMaterialId(inputMaterialId);
        input.setPlannedQuantity(new BigDecimal("10.0000"));
        input.setSettlementBasis("FIXED");
        input.setTaxIncludedUnitPrice(new BigDecimal("100.00"));
        input.setTaxRate(new BigDecimal("0.1300"));

        ProjectOutsourcingOrderItemDTO output = new ProjectOutsourcingOrderItemDTO();
        output.setItemRole("OUTPUT");
        output.setMaterialId(outputMaterialId);
        output.setPlannedQuantity(new BigDecimal("8.0000"));
        output.setSettlementBasis("PROCESSED_OUTPUT");
        output.setTaxIncludedUnitPrice(new BigDecimal("20.00"));
        output.setTaxRate(new BigDecimal("0.0600"));
        request.setItems(new ArrayList<>(java.util.Arrays.asList(input, output)));
        return request;
    }

    private ProjectOutsourcingOrderSaveDTO updateRequest(ProjectOutsourcingOrderDO order,
                                                           List<ProjectOutsourcingOrderItemDO> items) {
        ProjectOutsourcingOrderSaveDTO request = new ProjectOutsourcingOrderSaveDTO();
        request.setId(order.getId());
        request.setOrderNo(order.getOrderNo());
        request.setProjectId(order.getProjectId());
        request.setPlanApprovalId(order.getPlanApprovalId());
        request.setVendorId(order.getVendorId());
        request.setOrderType(order.getOrderType());
        request.setPlannedStartDate(order.getPlannedStartDate());
        request.setPlannedEndDate(order.getPlannedEndDate());
        request.setRemark(order.getRemark());
        List<ProjectOutsourcingOrderItemDTO> itemRequests = new ArrayList<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            ProjectOutsourcingOrderItemDTO itemRequest = new ProjectOutsourcingOrderItemDTO();
            itemRequest.setId(item.getId());
            itemRequest.setItemRole(item.getItemRole());
            itemRequest.setReturnOfItemId(item.getReturnOfItemId());
            itemRequest.setMaterialId(item.getMaterialId());
            itemRequest.setPlannedQuantity(item.getPlannedQuantity());
            itemRequest.setSettlementBasis(item.getSettlementBasis());
            itemRequest.setTaxIncludedUnitPrice(item.getTaxIncludedUnitPrice());
            itemRequest.setTaxRate(item.getTaxRate());
            itemRequests.add(itemRequest);
        }
        request.setItems(itemRequests);
        return request;
    }

    private ProjectOutsourcingActionDTO action(String requestId, String reason) {
        ProjectOutsourcingActionDTO action = new ProjectOutsourcingActionDTO();
        action.setRequestId(requestId);
        action.setReason(reason);
        return action;
    }

    private List<ProjectOutsourcingOrderItemDO> orderItems(Long orderId) {
        List<ProjectOutsourcingOrderItemDO> rows = orderItemMapper.selectList(
                ProjectOutsourcingOrderItemDO::getOrderId, orderId);
        rows.sort(Comparator.comparing(ProjectOutsourcingOrderItemDO::getId));
        return rows;
    }

    private List<Long> itemIds(Long orderId) {
        return itemIds(orderItems(orderId));
    }

    private List<Long> itemIds(List<ProjectOutsourcingOrderItemDO> items) {
        List<Long> ids = new ArrayList<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            ids.add(item.getId());
        }
        return ids;
    }

    private ProjectOutsourcingOrderItemDO itemByRole(List<ProjectOutsourcingOrderItemDO> items,
                                                       String role) {
        return items.stream().filter(item -> role.equals(item.getItemRole())).findFirst()
                .orElseThrow(() -> new AssertionError("missing order item role " + role));
    }

    private List<ProjectOutsourcingCommandDedupDO> commandRows(String requestId) {
        return commandDedupMapper.selectList(
                ProjectOutsourcingCommandDedupDO::getRequestId, requestId);
    }

    private void assertOrderAggregateUnchanged(ProjectOutsourcingOrderDO before,
                                               List<ProjectOutsourcingOrderItemDO> beforeItems) {
        ProjectOutsourcingOrderDO persisted = orderMapper.selectById(before.getId());
        assertNotNull(persisted);
        assertEquals(before.getOrderNo(), persisted.getOrderNo());
        assertEquals(before.getProjectId(), persisted.getProjectId());
        assertEquals(before.getPlanApprovalId(), persisted.getPlanApprovalId());
        assertEquals(before.getVendorId(), persisted.getVendorId());
        assertEquals(before.getStatus(), persisted.getStatus());
        assertEquals(before.getRemark(), persisted.getRemark());
        List<ProjectOutsourcingOrderItemDO> persistedItems = orderItems(before.getId());
        assertEquals(itemIds(beforeItems), itemIds(persistedItems));
        assertEquals(beforeItems.size(), persistedItems.size());
        for (int i = 0; i < beforeItems.size(); i++) {
            ProjectOutsourcingOrderItemDO expected = beforeItems.get(i);
            ProjectOutsourcingOrderItemDO actual = persistedItems.get(i);
            assertEquals(expected.getItemRole(), actual.getItemRole());
            assertEquals(expected.getMaterialId(), actual.getMaterialId());
            assertDecimal(expected.getPlannedQuantity().toPlainString(), actual.getPlannedQuantity());
            assertDecimal(expected.getSettlementQuantity().toPlainString(), actual.getSettlementQuantity());
        }
    }

    private void assertDraftReleaseFacts(Long orderId, List<Long> expectedItemIds) {
        ProjectOutsourcingOrderDO persisted = orderMapper.selectById(orderId);
        assertEquals("DRAFT", persisted.getStatus());
        assertNull(persisted.getReleasedBy());
        assertNull(persisted.getReleasedAt());
        assertEquals(expectedItemIds, itemIds(orderId));
    }

    private void assertDedupLongValue(ProjectOutsourcingCommandDedupDO command,
                                      String key, Long expected) {
        Map<String, Object> result = command.getResultJson();
        assertNotNull(result);
        Object actual = result.get(key);
        assertTrue(actual instanceof Number, "dedup result " + key + " must be numeric");
        assertEquals(expected.longValue(), ((Number) actual).longValue());
    }

    private void assertDedupOccurredAt(ProjectOutsourcingCommandDedupDO command,
                                       LocalDateTime expected) {
        Object raw = command.getResultJson().get("occurredAt");
        assertNotNull(raw);
        LocalDateTime actual = LocalDateTime.parse(String.valueOf(raw));
        assertEquals(expected, actual);
    }

    private int countItemsByMaterial(Long materialId) {
        return orderItemMapper.selectList(
                ProjectOutsourcingOrderItemDO::getMaterialId, materialId).size();
    }

    private void failSecondOrderItemInsert(String message) {
        AtomicInteger insertCalls = new AtomicInteger();
        ProjectOutsourcingOrderItemMapper realMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectOutsourcingOrderItemMapper.class);
        doAnswer(invocation -> {
            if (insertCalls.incrementAndGet() == 2) {
                throw new IllegalStateException(message);
            }
            return realMapper.insert(invocation.getArgument(0, ProjectOutsourcingOrderItemDO.class));
        }).when(orderItemMapper).insert(any(ProjectOutsourcingOrderItemDO.class));
    }

    private void failOperationLog(String message) {
        doThrow(new IllegalStateException(message)).when(operationLogService)
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    private LoginUser noProjectPermissionLoginUser() {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false)
                .setDeptIds(Collections.emptySet())
                .setSelf(false);
        LoginUser loginUser = new LoginUser()
                .setId(OPERATOR_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue())
                .setTenantId(TENANT_ID);
        loginUser.setContext(ProjectResourceDataPermissionRule.class.getSimpleName(), permission);
        return loginUser;
    }

    private LoginUser loginUserWithDeptPermission(Long deptId) {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false)
                .setDeptIds(Collections.singleton(deptId))
                .setSelf(false);
        when(permissionApi.getDeptDataPermission(OPERATOR_USER_ID)).thenReturn(permission);
        return new LoginUser()
                .setId(OPERATOR_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue())
                .setTenantId(TENANT_ID);
    }

    private boolean hasMessage(Throwable failure) {
        return failure.getMessage() != null && !failure.getMessage().trim().isEmpty();
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private String token(String scenario) {
        String prefix = scenario.substring(0, Math.min(12, scenario.length()));
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return prefix + "-" + random;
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
        RecordingProjectOperationLogService projectOperationLogService() {
            return new RecordingProjectOperationLogService();
        }
    }

    static final class RecordingProjectOperationLogService implements ProjectOperationLogService {

        private final AtomicLong ids = new AtomicLong();
        private final ConcurrentLinkedQueue<ProjectOperationLogCreateReqDTO> records =
                new ConcurrentLinkedQueue<>();

        @Override
        public Long createOperationLog(ProjectOperationLogCreateReqDTO createReqDTO) {
            records.add(createReqDTO);
            return ids.incrementAndGet();
        }

        @Override
        public PageResult<ProjectOperationLogDO> getOperationLogPage(ProjectOperationLogPageReqVO pageReqVO) {
            throw new UnsupportedOperationException("Recording operation-log service does not support reads");
        }

        @Override
        public PageResult<ProjectOperationLogDO> getProjectOperationLogPage(Long projectId, PageParam pageParam) {
            throw new UnsupportedOperationException("Recording operation-log service does not support project reads");
        }

        @Override
        public PageResult<ProjectOperationLogDO> getContractOperationLogPage(Long contractId, PageParam pageParam) {
            throw new UnsupportedOperationException("Recording operation-log service does not support contract reads");
        }

        int size() {
            return records.size();
        }

        ProjectOperationLogCreateReqDTO singleRecord() {
            if (records.size() != 1) {
                throw new AssertionError("expected exactly one recorded operation log");
            }
            return records.element();
        }

        void clear() {
            records.clear();
        }
    }

    @FunctionalInterface
    private interface CheckedAction {
        void run() throws Exception;
    }

    private static final class Outcome {
        private final Throwable failure;

        private Outcome(Throwable failure) {
            this.failure = failure;
        }

        @Override
        public String toString() {
            return failure == null ? "success"
                    : failure.getClass().getSimpleName() + ": " + failure.getMessage();
        }
    }

    private static final class Fixture {
        private final Long projectId;
        private final Long vendorId;
        private final Long orderId;
        private final Long planId;
        private final Long inputMaterialId;
        private final Long outputMaterialId;
        private final String vendorCode;
        private final String vendorName;
        private final String orderNo;
        private final String inputMaterialCode;
        private final String inputMaterialName;
        private final String outputMaterialCode;
        private final String outputMaterialName;

        private Fixture(Long projectId, Long vendorId, Long orderId, Long planId, Long inputMaterialId,
                        Long outputMaterialId, String vendorCode, String vendorName, String orderNo,
                        String inputMaterialCode, String inputMaterialName,
                        String outputMaterialCode, String outputMaterialName) {
            this.projectId = projectId;
            this.vendorId = vendorId;
            this.orderId = orderId;
            this.planId = planId;
            this.inputMaterialId = inputMaterialId;
            this.outputMaterialId = outputMaterialId;
            this.vendorCode = vendorCode;
            this.vendorName = vendorName;
            this.orderNo = orderNo;
            this.inputMaterialCode = inputMaterialCode;
            this.inputMaterialName = inputMaterialName;
            this.outputMaterialCode = outputMaterialCode;
            this.outputMaterialName = outputMaterialName;
        }
    }
}
