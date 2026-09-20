package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProjectOutsourcingReceiptItemMapperTest {

    private static final Long RECEIPT_ID = 10L;
    private static final Long ORDER_ITEM_ID = 20L;
    private static final Long TENANT_ID = 30L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void testSelectListByReceiptId_passesCurrentTenantAndKeepsDatabaseOrder() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptItemMapper mapper = mock(
                ProjectOutsourcingReceiptItemMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingReceiptItemDO first = item(1L);
        ProjectOutsourcingReceiptItemDO second = item(2L);
        doReturn(Arrays.asList(second, first)).when(mapper)
                .selectListByReceiptIdAndTenantId(RECEIPT_ID, TENANT_ID);

        assertEquals(Arrays.asList(first, second), mapper.selectListByReceiptId(RECEIPT_ID));
        verify(mapper).selectListByReceiptIdAndTenantId(RECEIPT_ID, TENANT_ID);
    }

    @Test
    void testSelectListByOrderItemId_passesCurrentTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptItemMapper mapper = mock(
                ProjectOutsourcingReceiptItemMapper.class, CALLS_REAL_METHODS);
        List<ProjectOutsourcingReceiptItemDO> rows = Arrays.asList(item(1L), item(2L));
        doReturn(rows).when(mapper).selectListByOrderItemIdAndTenantId(ORDER_ITEM_ID, TENANT_ID);

        assertEquals(rows, mapper.selectListByOrderItemId(ORDER_ITEM_ID));
        verify(mapper).selectListByOrderItemIdAndTenantId(ORDER_ITEM_ID, TENANT_ID);
    }

    @Test
    void testSelectListByReceiptIdAndTenantIdForUpdate_hasStrictTenantOrderedLockSql()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingReceiptItemMapper.class.getMethod(
                "selectListByReceiptIdAndTenantIdForUpdate", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("WHERE RECEIPT_ID = #{RECEIPTID} AND TENANT_ID = #{TENANTID} AND DELETED = 0"));
        assertTrue(sql.endsWith("ORDER BY ID ASC FOR UPDATE"));
    }

    @Test
    void testConfirmedQuantityAggregation_isTenantScopedAndLocksFacts() throws NoSuchMethodException {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptItemMapper mapper = mock(
                ProjectOutsourcingReceiptItemMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingReceiptItemDO first = item(1L).setQuantity(new BigDecimal("1.2500"));
        ProjectOutsourcingReceiptItemDO second = item(2L).setQuantity(new BigDecimal("0.7500"));
        doReturn(Arrays.asList(first, second)).when(mapper)
                .selectConfirmedItemsByOrderItemIdsForUpdate(Arrays.asList(ORDER_ITEM_ID), TENANT_ID);

        Map<Long, BigDecimal> totals = mapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(
                Arrays.asList(ORDER_ITEM_ID));
        assertEquals(new BigDecimal("2.0000"), totals.get(ORDER_ITEM_ID));

        Method method = ProjectOutsourcingReceiptItemMapper.class.getMethod(
                "selectConfirmedItemsByOrderItemIdsForUpdate", java.util.Collection.class, Long.class);
        String sql = normalizedSql(method);
        assertTrue(sql.contains("H.STATUS = 'CONFIRMED'"));
        assertTrue(sql.contains("I.TENANT_ID = #{TENANTID}"));
        assertTrue(sql.endsWith("ORDER BY I.ID ASC FOR UPDATE </SCRIPT>"));
    }

    @Test
    void testUpdateLedgerLinks_isTenantScoped() throws NoSuchMethodException {
        Method method = ProjectOutsourcingReceiptItemMapper.class.getMethod(
                "updateLedgerLinksForTenant", Long.class, Long.class, Long.class, Long.class);
        String sql = String.join(" ", method.getAnnotation(Update.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
        assertTrue(sql.contains("SOURCE_STOCK_LEDGER_ID = #{SOURCESTOCKLEDGERID}"));
        assertTrue(sql.contains("TARGET_STOCK_LEDGER_ID = #{TARGETSTOCKLEDGERID}"));
        assertTrue(sql.contains("TENANT_ID = #{TENANTID} AND DELETED = 0"));
    }

    private static ProjectOutsourcingReceiptItemDO item(Long id) {
        return ProjectOutsourcingReceiptItemDO.builder().id(id).receiptId(RECEIPT_ID)
                .orderItemId(ORDER_ITEM_ID).build();
    }

    private static String normalizedSql(Method method) {
        return String.join(" ", method.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

}
