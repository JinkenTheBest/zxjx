package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_NOT_BALANCED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_WAREHOUSE_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectOutsourcingQuantityPolicyTest {

    @Test
    void issueLimitExplainsItemAndInputAndRemaining() {
        cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO item =
                cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO.builder()
                        .id(101L).itemRole("INPUT").materialNameSnapshot("电机")
                        .plannedQuantity(new BigDecimal("2")).build();
        cn.iocoder.yudao.framework.common.exception.ServiceException error =
                org.junit.jupiter.api.Assertions.assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                        () -> policy.validateIssueCandidate(item, BigDecimal.ZERO, new BigDecimal("3"),
                                "发出明细第 1 行（电机）"));
        assertEquals(OUTSOURCING_QUANTITY_EXCEEDED.getCode(), error.getCode());
        assertEquals("外协发出确认失败：发出明细第 1 行（电机），填写 3，剩余可发 2", error.getMessage());
    }

    private static final BigDecimal MAX_QUANTITY = new BigDecimal("99999999999999.9999");

    private final ProjectOutsourcingQuantityPolicy policy = new ProjectOutsourcingQuantityPolicy();

    @Test
    void testValidateAndAggregateCandidates_acceptsPositiveScaleAndDecimalBoundary() {
        Map<Long, BigDecimal> totals = policy.validateAndAggregateCandidates(Collections.singletonList(
                candidate(101L, "INPUT", "WH-A", MAX_QUANTITY)));

        assertEquals(0, MAX_QUANTITY.compareTo(totals.get(101L)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-0.0001", "1.00000", "100000000000000.0000", "99999999999999.99999"})
    void testValidateAndAggregateCandidates_rejectsNonPositiveScaleOrPrecisionOverflow(String quantity) {
        assertServiceException(() -> policy.validateAndAggregateCandidates(Collections.singletonList(
                        candidate(101L, "INPUT", "WH-A", new BigDecimal(quantity)))),
                OUTSOURCING_QUANTITY_INVALID);
    }

    @Test
    void testValidateAndAggregateCandidates_acceptsInputItemsOnly() {
        Map<Long, BigDecimal> totals = policy.validateAndAggregateCandidates(Collections.singletonList(
                candidate(101L, "INPUT", "WH-A", new BigDecimal("1.0000"))));

        assertEquals(0, new BigDecimal("1.0000").compareTo(totals.get(101L)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OUTPUT", "input", " INPUT ", "UNKNOWN"})
    void testValidateAndAggregateCandidates_rejectsEveryNonInputRole(String role) {
        assertServiceException(() -> policy.validateAndAggregateCandidates(Collections.singletonList(
                        candidate(101L, role, "WH-A", new BigDecimal("1.0000")))),
                OUTSOURCING_ORDER_ITEM_INVALID);
    }

    @Test
    void testValidateAndAggregateCandidates_rejectsNullRole() {
        assertServiceException(() -> policy.validateAndAggregateCandidates(Collections.singletonList(
                        candidate(101L, null, "WH-A", new BigDecimal("1.0000")))),
                OUTSOURCING_ORDER_ITEM_INVALID);
    }

    @Test
    void testValidateAndAggregateCandidates_aggregatesSameOrderItemAcrossSourceWarehouses() {
        Map<Long, BigDecimal> totals = policy.validateAndAggregateCandidates(Arrays.asList(
                candidate(101L, "INPUT", "WH-A", new BigDecimal("2.2500")),
                candidate(101L, "INPUT", "WH-B", new BigDecimal("3.7500")),
                candidate(102L, "INPUT", "WH-A", new BigDecimal("1.0000"))));

        assertEquals(2, totals.size());
        assertEquals(0, new BigDecimal("6.0000").compareTo(totals.get(101L)));
        assertEquals(0, new BigDecimal("1.0000").compareTo(totals.get(102L)));
    }

    @Test
    void testValidateAndAggregateCandidates_rejectsDuplicateNormalizedOrderItemWarehousePair() {
        assertServiceException(() -> policy.validateAndAggregateCandidates(Arrays.asList(
                        candidate(101L, "INPUT", " wh-a ", new BigDecimal("1.0000")),
                        candidate(101L, "INPUT", "WH-A", new BigDecimal("2.0000")))),
                OUTSOURCING_ORDER_ITEM_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"outsourcing:600", "OUTSOURCING:600"})
    void testValidateAndAggregateCandidates_rejectsVirtualSourceWarehouse(String warehouseCode) {
        assertServiceException(() -> policy.validateAndAggregateCandidates(Collections.singletonList(
                        candidate(101L, "INPUT", warehouseCode, new BigDecimal("1.0000")))),
                OUTSOURCING_WAREHOUSE_INVALID);
    }

    @Test
    void testValidateAndAggregateCandidates_allowsSameWarehouseForDifferentOrderItems() {
        Map<Long, BigDecimal> totals = policy.validateAndAggregateCandidates(Arrays.asList(
                candidate(101L, "INPUT", " wh-a ", new BigDecimal("1.0000")),
                candidate(102L, "INPUT", "WH-A", new BigDecimal("2.0000"))));

        assertEquals(2, totals.size());
    }

    @Test
    void testValidateNetIssued_allowsExactZeroBoundary() {
        policy.validateNetIssued(new BigDecimal("10.0000"), new BigDecimal("2.0000"),
                BigDecimal.ZERO, BigDecimal.ZERO);
    }

    @Test
    void testValidateNetIssued_allowsExactPlannedMinusCancelledBoundary() {
        policy.validateNetIssued(new BigDecimal("10.0000"), new BigDecimal("2.0000"),
                new BigDecimal("3.0000"), new BigDecimal("5.0000"));
    }

    @Test
    void testValidateNetIssued_rejectsNegativeResult() {
        assertServiceException(() -> policy.validateNetIssued(new BigDecimal("10.0000"),
                        new BigDecimal("2.0000"), new BigDecimal("-1.0000"), BigDecimal.ZERO),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testValidateNetIssued_rejectsResultAbovePlannedMinusCancelled() {
        assertServiceException(() -> policy.validateNetIssued(new BigDecimal("10.0000"),
                        new BigDecimal("2.0000"), new BigDecimal("3.0000"), new BigDecimal("5.0001")),
                OUTSOURCING_QUANTITY_EXCEEDED);
    }

    @Test
    void testValidateNetIssued_rejectsCancelledQuantityAbovePlannedQuantity() {
        assertServiceException(() -> policy.validateNetIssued(new BigDecimal("1.0000"),
                        new BigDecimal("1.0001"), BigDecimal.ZERO, BigDecimal.ZERO),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    private static ProjectOutsourcingQuantityPolicy.Candidate candidate(Long orderItemId, String itemRole,
                                                                         String sourceWarehouseCode,
                                                                         BigDecimal quantity) {
        return new ProjectOutsourcingQuantityPolicy.Candidate(orderItemId, itemRole, sourceWarehouseCode, quantity);
    }

}
