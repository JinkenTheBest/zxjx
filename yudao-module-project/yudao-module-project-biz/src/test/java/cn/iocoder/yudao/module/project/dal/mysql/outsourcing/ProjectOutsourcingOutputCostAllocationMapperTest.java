package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptServiceFactDO;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ProjectOutsourcingOutputCostAllocationMapperTest {

    private static final Long RECEIPT_ID = 10L;
    private static final Long OUTPUT_RECEIPT_ITEM_ID = 20L;
    private static final Long CONSUMPTION_ALLOCATION_ID = 30L;
    private static final Long TENANT_ID = 40L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void testSelectListByOutputReceiptItemId_passesCurrentTenantAndSortsByConsumptionThenId() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingOutputCostAllocationMapper mapper = mock(
                ProjectOutsourcingOutputCostAllocationMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingOutputCostAllocationDO first = row(2L, 30L);
        ProjectOutsourcingOutputCostAllocationDO second = row(1L, 40L);
        doReturn(Arrays.asList(second, first)).when(mapper).selectListByOutputReceiptItemIdAndTenantId(
                OUTPUT_RECEIPT_ITEM_ID, TENANT_ID);

        assertEquals(Arrays.asList(first, second), mapper.selectListByOutputReceiptItemId(OUTPUT_RECEIPT_ITEM_ID));
        verify(mapper).selectListByOutputReceiptItemIdAndTenantId(OUTPUT_RECEIPT_ITEM_ID, TENANT_ID);
    }

    @Test
    void testSelectListByConsumptionAllocationId_passesCurrentTenantAndPreservesOutputSegments() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingOutputCostAllocationMapper mapper = mock(
                ProjectOutsourcingOutputCostAllocationMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingOutputCostAllocationDO first = row(1L).setOutputReceiptItemId(20L);
        ProjectOutsourcingOutputCostAllocationDO second = row(2L).setOutputReceiptItemId(21L);
        doReturn(Arrays.asList(second, first)).when(mapper).selectListByConsumptionAllocationIdAndTenantId(
                CONSUMPTION_ALLOCATION_ID, TENANT_ID);

        assertEquals(Arrays.asList(first, second),
                mapper.selectListByConsumptionAllocationId(CONSUMPTION_ALLOCATION_ID));
        verify(mapper).selectListByConsumptionAllocationIdAndTenantId(
                CONSUMPTION_ALLOCATION_ID, TENANT_ID);
    }

    @Test
    void testSelectListByReceiptIdAndTenantIdForUpdate_hasJoinedTenantSoftDeleteAndStableLockSql()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingOutputCostAllocationMapper.class.getMethod(
                "selectListByReceiptIdAndTenantIdForUpdate", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("FROM PROJECT_OUTSOURCING_OUTPUT_COST_ALLOCATION A "
                + "INNER JOIN PROJECT_OUTSOURCING_RECEIPT_ITEM I "
                + "ON I.ID = A.OUTPUT_RECEIPT_ITEM_ID"));
        assertTrue(sql.contains("I.RECEIPT_ID = #{RECEIPTID}"));
        assertTrue(sql.contains("A.TENANT_ID = #{TENANTID} AND I.TENANT_ID = #{TENANTID}"));
        assertTrue(sql.contains("A.DELETED = 0 AND I.DELETED = 0"));
        assertTrue(sql.endsWith("ORDER BY A.OUTPUT_RECEIPT_ITEM_ID ASC, "
                + "A.CONSUMPTION_ALLOCATION_ID ASC, A.ID ASC FOR UPDATE"));
    }

    @Test
    void testSelectListByConsumptionAllocationIdAndTenantId_hasTenantSoftDeleteAndStableSegmentOrderSql()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingOutputCostAllocationMapper.class.getMethod(
                "selectListByConsumptionAllocationIdAndTenantId", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("FROM PROJECT_OUTSOURCING_OUTPUT_COST_ALLOCATION"));
        assertTrue(sql.contains("WHERE CONSUMPTION_ALLOCATION_ID = #{CONSUMPTIONALLOCATIONID} "
                + "AND TENANT_ID = #{TENANTID} AND DELETED = 0"));
        assertTrue(sql.endsWith("ORDER BY OUTPUT_RECEIPT_ITEM_ID ASC, ID ASC"));
    }

    @Test
    void testDataObject_preservesIndependentFactsForCompositeOutputConsumptionKey() {
        ProjectOutsourcingOutputCostAllocationDO first = row(1L).setOutputReceiptItemId(20L)
                .setAllocatedInputQuantity(new BigDecimal("0.4000"))
                .setAllocatedInputCost(new BigDecimal("0.00"));
        ProjectOutsourcingOutputCostAllocationDO second = row(2L).setOutputReceiptItemId(21L)
                .setAllocatedInputQuantity(new BigDecimal("0.6000"))
                .setAllocatedInputCost(new BigDecimal("0.01"));

        assertEquals(first.getConsumptionAllocationId(), second.getConsumptionAllocationId());
        assertEquals(new BigDecimal("1.0000"),
                first.getAllocatedInputQuantity().add(second.getAllocatedInputQuantity()));
        assertEquals(new BigDecimal("0.01"),
                first.getAllocatedInputCost().add(second.getAllocatedInputCost()));
    }

    @Test
    void testSelectConfirmedReceiptServiceFactsForUpdate_passesCurrentTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingOutputCostAllocationMapper mapper = mock(
                ProjectOutsourcingOutputCostAllocationMapper.class, CALLS_REAL_METHODS);
        List<Long> orderItemIds = Arrays.asList(101L, 102L);
        List<ProjectOutsourcingReceiptServiceFactDO> facts = Arrays.asList(
                serviceFact(101L, "2.0000", "20.00", "18.00", "2.00"),
                serviceFact(102L, "3.0000", "30.00", "27.00", "3.00"));
        doReturn(facts).when(mapper).selectConfirmedReceiptServiceFactsByOrderItemIdsAndTenantIdForUpdate(
                orderItemIds, TENANT_ID);

        assertEquals(facts, mapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(orderItemIds));
        verify(mapper).selectConfirmedReceiptServiceFactsByOrderItemIdsAndTenantIdForUpdate(
                orderItemIds, TENANT_ID);
    }

    @Test
    void testSelectConfirmedReceiptServiceFactsForUpdate_emptyInputSkipsSql() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingOutputCostAllocationMapper mapper = mock(
                ProjectOutsourcingOutputCostAllocationMapper.class, CALLS_REAL_METHODS);

        assertEquals(Collections.emptyList(),
                mapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(Collections.emptyList()));
        verify(mapper, never()).selectConfirmedReceiptServiceFactsByOrderItemIdsAndTenantIdForUpdate(
                org.mockito.ArgumentMatchers.<Collection<Long>>any(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void testConfirmedReceiptServiceFactSql_deduplicatesOutputQuantityBeforeOrderItemAggregation()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingOutputCostAllocationMapper.class.getMethod(
                "selectConfirmedReceiptServiceFactsByOrderItemIdsAndTenantIdForUpdate",
                Collection.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("FROM ( SELECT I.ID AS OUTPUT_RECEIPT_ITEM_ID, I.ORDER_ITEM_ID"));
        assertTrue(sql.contains("MAX(A.OUTPUT_QUANTITY) AS RECEIPT_QUANTITY"));
        assertTrue(sql.contains("SUM(A.SERVICE_GROSS_AMOUNT) AS GROSS_AMOUNT"));
        assertTrue(sql.contains("SUM(A.SERVICE_NET_AMOUNT) AS NET_AMOUNT"));
        assertTrue(sql.contains("SUM(A.SERVICE_TAX_AMOUNT) AS TAX_AMOUNT"));
        assertTrue(sql.contains("GROUP BY I.ID, I.ORDER_ITEM_ID ) F"));
        assertTrue(sql.contains("SELECT F.ORDER_ITEM_ID, SUM(F.RECEIPT_QUANTITY) AS RECEIPT_QUANTITY"));
        assertTrue(sql.contains("SUM(F.GROSS_AMOUNT) AS GROSS_AMOUNT"));
        assertTrue(sql.contains("SUM(F.NET_AMOUNT) AS NET_AMOUNT"));
        assertTrue(sql.contains("SUM(F.TAX_AMOUNT) AS TAX_AMOUNT"));
        assertTrue(sql.contains("INNER JOIN PROJECT_OUTSOURCING_RECEIPT_ITEM I "
                + "ON I.ID = A.OUTPUT_RECEIPT_ITEM_ID AND I.TENANT_ID = A.TENANT_ID"));
        assertTrue(sql.contains("INNER JOIN PROJECT_OUTSOURCING_RECEIPT R "
                + "ON R.ID = I.RECEIPT_ID AND R.TENANT_ID = I.TENANT_ID"));
        assertTrue(sql.contains("A.TENANT_ID = #{TENANTID} AND A.DELETED = 0"));
        assertTrue(sql.contains("I.DELETED = 0 AND R.DELETED = 0 AND R.STATUS = 'CONFIRMED'"));
        assertTrue(sql.contains("I.ORDER_ITEM_ID IN <FOREACH COLLECTION='ORDERITEMIDS' "
                + "ITEM='ORDERITEMID' OPEN='(' SEPARATOR=',' CLOSE=')'> #{ORDERITEMID} </FOREACH>"));
        assertTrue(sql.endsWith("GROUP BY F.ORDER_ITEM_ID ORDER BY F.ORDER_ITEM_ID ASC FOR UPDATE </SCRIPT>"));
    }

    private static ProjectOutsourcingOutputCostAllocationDO row(Long id) {
        return row(id, CONSUMPTION_ALLOCATION_ID);
    }

    private static ProjectOutsourcingOutputCostAllocationDO row(Long id, Long consumptionAllocationId) {
        return ProjectOutsourcingOutputCostAllocationDO.builder().id(id)
                .outputReceiptItemId(OUTPUT_RECEIPT_ITEM_ID)
                .consumptionAllocationId(consumptionAllocationId).build();
    }

    private static ProjectOutsourcingReceiptServiceFactDO serviceFact(Long orderItemId, String receiptQuantity,
            String grossAmount, String netAmount, String taxAmount) {
        return ProjectOutsourcingReceiptServiceFactDO.builder().orderItemId(orderItemId)
                .receiptQuantity(new BigDecimal(receiptQuantity))
                .grossAmount(new BigDecimal(grossAmount))
                .netAmount(new BigDecimal(netAmount))
                .taxAmount(new BigDecimal(taxAmount)).build();
    }

    private static String normalizedSql(Method method) {
        return String.join(" ", method.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

}
