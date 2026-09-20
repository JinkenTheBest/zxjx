package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({ProjectProductInboundServiceImpl.class, ProjectFulfillmentProgressServiceImpl.class,
        ProjectStockBalanceServiceImpl.class})
class ProjectFulfillmentMySqlIT extends BaseDbUnitTest {

    private static final Long TEST_OPERATOR_USER_ID = 30L;
    private static final String WAREHOUSE_CODE = "finished-goods";

    @Resource
    private ProjectProductInboundService projectProductInboundService;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectMaterialMapper projectMaterialMapper;
    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Resource
    private ProjectProductInboundItemMapper projectProductInboundItemMapper;
    @Resource
    private ProjectStockBalanceMapper projectStockBalanceMapper;
    @Resource
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockBean
    private ProjectCustomIndexService projectCustomIndexService;
    @MockBean
    private ProjectLifecycleService projectLifecycleService;
    @MockBean
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testSameAcceptanceConcurrentConfirmAllowsOneWithoutPartialSideEffects() throws Exception {
        ProjectBaseDO project = createProject("same-acceptance", "100.0000");
        ProjectAcceptanceRecordDO acceptance = createAcceptance(project.getId(), "same", "100.0000");
        ProjectMaterialDO material = createMaterial("same");
        ProjectProductInboundDO first = createInbound(project.getId(), material.getId(), "SAME-A",
                Collections.singletonList(acceptance), "60.0000");
        ProjectProductInboundDO second = createInbound(project.getId(), material.getId(), "SAME-B",
                Collections.singletonList(acceptance), "60.0000");

        List<Throwable> outcomes = runConcurrently(
                () -> projectProductInboundService.confirmProductInbound(first.getId(), TEST_OPERATOR_USER_ID),
                () -> projectProductInboundService.confirmProductInbound(second.getId(), TEST_OPERATOR_USER_ID));

        assertOneSuccessAndCode(outcomes, PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
        List<ProjectProductInboundDO> documents = inboundDocuments(project.getId());
        assertEquals(1L, documents.stream().filter(this::isConfirmed).count());
        assertEquals(1L, documents.stream().filter(this::isDraft).count());
        assertBigDecimal("60.0000", confirmedQty(acceptance.getId()));
        assertStock(project.getId(), material.getId(), "60.0000");
        List<ProjectStockLedgerDO> ledgers = projectStockLedgerMapper.selectListByProjectId(project.getId());
        assertEquals(1, ledgers.size());
        assertBigDecimal("60.0000", ledgers.get(0).getChangeQty());
    }

    @Test
    void testOppositeAcceptanceOrderDoesNotDeadlockOrOverAllocate() throws Exception {
        ProjectBaseDO project = createProject("opposite-order", "100.0000");
        ProjectAcceptanceRecordDO lower = createAcceptance(project.getId(), "order-low", "50.0000");
        ProjectAcceptanceRecordDO higher = createAcceptance(project.getId(), "order-high", "50.0000");
        ProjectMaterialDO material = createMaterial("order");
        ProjectProductInboundDO first = createInbound(project.getId(), material.getId(), "ORDER-A",
                Arrays.asList(lower, higher), "30.0000");
        ProjectProductInboundDO second = createInbound(project.getId(), material.getId(), "ORDER-B",
                Arrays.asList(higher, lower), "30.0000");

        List<Throwable> outcomes = runConcurrently(
                () -> projectProductInboundService.confirmProductInbound(first.getId(), TEST_OPERATOR_USER_ID),
                () -> projectProductInboundService.confirmProductInbound(second.getId(), TEST_OPERATOR_USER_ID));

        assertOneSuccessAndCode(outcomes, PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
        List<ProjectProductInboundDO> documents = inboundDocuments(project.getId());
        assertEquals(1L, documents.stream().filter(this::isConfirmed).count());
        assertEquals(1L, documents.stream().filter(this::isDraft).count());
        assertBigDecimal("30.0000", confirmedQty(lower.getId()));
        assertBigDecimal("30.0000", confirmedQty(higher.getId()));
        assertStock(project.getId(), material.getId(), "60.0000");
        assertEquals(2, projectStockLedgerMapper.selectListByProjectId(project.getId()).size());
    }

    @Test
    void testConcurrentRepeatedReversalRestoresCapacityExactlyOnce() throws Exception {
        ProjectBaseDO project = createProject("reverse-once", "100.0000");
        ProjectAcceptanceRecordDO acceptance = createAcceptance(project.getId(), "reverse", "100.0000");
        ProjectMaterialDO material = createMaterial("reverse");
        ProjectProductInboundDO original = createInbound(project.getId(), material.getId(), "REVERSE-ORIGINAL",
                Collections.singletonList(acceptance), "60.0000");
        projectProductInboundService.confirmProductInbound(original.getId(), TEST_OPERATOR_USER_ID);

        List<Throwable> outcomes = runConcurrently(
                () -> projectProductInboundService.reverseProductInbound(
                        original.getId(), TEST_OPERATOR_USER_ID, "并发冲销 A"),
                () -> projectProductInboundService.reverseProductInbound(
                        original.getId(), TEST_OPERATOR_USER_ID, "并发冲销 B"));

        assertOneSuccessAndCode(outcomes, PRODUCT_INBOUND_STATUS_INVALID);
        ProjectProductInboundDO reversed = projectProductInboundMapper.selectById(original.getId());
        assertEquals(ProjectInboundStatusEnum.REVERSED.getStatus(), reversed.getStatus());
        assertBigDecimal("0.0000", confirmedQty(acceptance.getId()));
        assertStock(project.getId(), material.getId(), "0.0000");
        List<ProjectStockLedgerDO> compensatedLedgers =
                projectStockLedgerMapper.selectListByProjectId(project.getId());
        assertEquals(2, compensatedLedgers.size());
        assertEquals(1L, compensatedLedgers.stream()
                .filter(ledger -> Boolean.TRUE.equals(ledger.getReverseFlag()))
                .count());
        ProjectStockLedgerDO sourceLedger = compensatedLedgers.stream()
                .filter(ledger -> !Boolean.TRUE.equals(ledger.getReverseFlag()))
                .findFirst()
                .orElseThrow(AssertionError::new);
        ProjectStockLedgerDO reverseLedger = compensatedLedgers.stream()
                .filter(ledger -> Boolean.TRUE.equals(ledger.getReverseFlag()))
                .findFirst()
                .orElseThrow(AssertionError::new);
        assertEquals(sourceLedger.getId(), reverseLedger.getReverseSourceId());

        ProjectProductInboundDO replacement = createInbound(project.getId(), material.getId(), "REVERSE-REUSE",
                Collections.singletonList(acceptance), "100.0000");
        projectProductInboundService.confirmProductInbound(replacement.getId(), TEST_OPERATOR_USER_ID);

        assertEquals(ProjectInboundStatusEnum.CONFIRMED.getStatus(),
                projectProductInboundMapper.selectById(replacement.getId()).getStatus());
        assertBigDecimal("100.0000", confirmedQty(acceptance.getId()));
        assertStock(project.getId(), material.getId(), "100.0000");
        assertEquals(3, projectStockLedgerMapper.selectListByProjectId(project.getId()).size());
    }

    private ProjectBaseDO createProject(String suffix, String productQty) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("FULFILLMENT-IT-" + suffix)
                .projectName("Fulfillment IT " + suffix)
                .productQty(new BigDecimal(productQty))
                .status(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                .acceptanceStatus(ProjectAcceptanceProgressEnum.COMPLETED.getProgress())
                .build();
        projectBaseMapper.insert(project);
        return project;
    }

    private ProjectAcceptanceRecordDO createAcceptance(Long projectId, String suffix, String qualifiedQty) {
        BigDecimal quantity = new BigDecimal(qualifiedQty);
        ProjectAcceptanceRecordDO acceptance = ProjectAcceptanceRecordDO.builder()
                .acceptanceNo("FULFILLMENT-ACC-" + suffix)
                .projectId(projectId)
                .batchQty(quantity)
                .acceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType())
                .status(ProjectAcceptanceStatusEnum.QUALIFIED.getStatus())
                .result(ProjectAcceptanceResultEnum.QUALIFIED.getResult())
                .acceptanceDate(LocalDate.of(2026, 7, 14))
                .qualifiedQty(quantity)
                .unqualifiedQty(BigDecimal.ZERO.setScale(4))
                .build();
        projectAcceptanceRecordMapper.insert(acceptance);
        return acceptance;
    }

    private ProjectMaterialDO createMaterial(String suffix) {
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .materialCode("FULFILLMENT-MATERIAL-" + suffix)
                .materialName("Fulfillment material " + suffix)
                .unit("set")
                .safeStock(BigDecimal.ZERO.setScale(4))
                .maxStock(new BigDecimal("1000.0000"))
                .currentStock(BigDecimal.ZERO.setScale(4))
                .availableStock(BigDecimal.ZERO.setScale(4))
                .referencePrice(BigDecimal.ONE.setScale(2))
                .status(0)
                .build();
        projectMaterialMapper.insert(material);
        return material;
    }

    private ProjectProductInboundDO createInbound(Long projectId, Long materialId, String suffix,
            List<ProjectAcceptanceRecordDO> acceptances, String itemQty) {
        BigDecimal quantity = new BigDecimal(itemQty);
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .inboundNo("FULFILLMENT-IN-" + suffix)
                .projectId(projectId)
                .inboundDate(LocalDate.of(2026, 7, 14))
                .warehouseCode(WAREHOUSE_CODE)
                .warehouseName("成品仓")
                .totalQty(quantity.multiply(BigDecimal.valueOf(acceptances.size())))
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .reversed(false)
                .build();
        projectProductInboundMapper.insert(inbound);
        for (ProjectAcceptanceRecordDO acceptance : acceptances) {
            projectProductInboundItemMapper.insert(ProjectProductInboundItemDO.builder()
                    .inboundId(inbound.getId())
                    .acceptanceRecordId(acceptance.getId())
                    .materialId(materialId)
                    .productName("Fulfillment product")
                    .unit("set")
                    .qty(quantity)
                    .unitPrice(BigDecimal.ONE.setScale(2))
                    .amount(quantity.setScale(2))
                    .build());
        }
        return inbound;
    }

    private List<ProjectProductInboundDO> inboundDocuments(Long projectId) {
        return projectProductInboundMapper.selectList(new LambdaQueryWrapper<ProjectProductInboundDO>()
                .eq(ProjectProductInboundDO::getProjectId, projectId)
                .orderByAsc(ProjectProductInboundDO::getId));
    }

    private BigDecimal confirmedQty(Long acceptanceId) {
        return new TransactionTemplate(transactionManager).execute(status ->
                projectProductInboundItemMapper.sumConfirmedQtyByAcceptanceRecordIdForUpdate(acceptanceId));
    }

    private void assertStock(Long projectId, Long materialId, String expectedQty) {
        ProjectStockBalanceDO balance = projectStockBalanceMapper.selectOne(
                new LambdaQueryWrapper<ProjectStockBalanceDO>()
                        .eq(ProjectStockBalanceDO::getProjectId, projectId)
                        .eq(ProjectStockBalanceDO::getMaterialId, materialId)
                        .eq(ProjectStockBalanceDO::getWarehouseCode, WAREHOUSE_CODE));
        assertNotNull(balance);
        assertBigDecimal(expectedQty, balance.getCurrentQty());
        assertBigDecimal(expectedQty, balance.getAvailableQty());
    }

    private boolean isConfirmed(ProjectProductInboundDO inbound) {
        return ProjectInboundStatusEnum.CONFIRMED.getStatus().equals(inbound.getStatus());
    }

    private boolean isDraft(ProjectProductInboundDO inbound) {
        return ProjectInboundStatusEnum.DRAFT.getStatus().equals(inbound.getStatus());
    }

    private List<Throwable> runConcurrently(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Throwable> firstFuture = executor.submit(() -> runAfterBarrier(first, ready, start));
            Future<Throwable> secondFuture = executor.submit(() -> runAfterBarrier(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS), "workers did not become ready");
            start.countDown();
            return Arrays.asList(firstFuture.get(30, TimeUnit.SECONDS),
                    secondFuture.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Throwable runAfterBarrier(Runnable action, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(10, TimeUnit.SECONDS)) {
                return new AssertionError("concurrent start timed out");
            }
            action.run();
            return null;
        } catch (Throwable throwable) {
            return throwable;
        }
    }

    private void assertOneSuccessAndCode(List<Throwable> outcomes, ErrorCode errorCode) {
        assertEquals(1L, outcomes.stream().filter(outcome -> outcome == null).count(), outcomes.toString());
        Throwable failure = outcomes.stream().filter(outcome -> outcome != null).findFirst().orElse(null);
        assertNotNull(failure);
        assertTrue(failure instanceof ServiceException, String.valueOf(failure));
        assertEquals(errorCode.getCode(), ((ServiceException) failure).getCode());
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
