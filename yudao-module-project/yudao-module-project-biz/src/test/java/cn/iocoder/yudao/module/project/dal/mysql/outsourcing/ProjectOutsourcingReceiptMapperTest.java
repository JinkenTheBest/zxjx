package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProjectOutsourcingReceiptMapperTest {

    private static final Long RECEIPT_ID = 10L;
    private static final Long ORDER_ID = 20L;
    private static final Long TENANT_ID = 30L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void testSelectVisibleById_passesCurrentTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptMapper mapper = mock(ProjectOutsourcingReceiptMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingReceiptDO receipt = ProjectOutsourcingReceiptDO.builder().id(RECEIPT_ID).build();
        doReturn(receipt).when(mapper).selectByIdAndTenantId(RECEIPT_ID, TENANT_ID);

        assertEquals(receipt, mapper.selectVisibleById(RECEIPT_ID));
        verify(mapper).selectByIdAndTenantId(RECEIPT_ID, TENANT_ID);
    }

    @Test
    void testSelectVisibleByIdIncludingDeleted_passesCurrentTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptMapper mapper = mock(ProjectOutsourcingReceiptMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingReceiptDO receipt = ProjectOutsourcingReceiptDO.builder().id(RECEIPT_ID).build();
        doReturn(receipt).when(mapper).selectByIdAndTenantIdIncludingDeleted(RECEIPT_ID, TENANT_ID);

        assertEquals(receipt, mapper.selectVisibleByIdIncludingDeleted(RECEIPT_ID));
        verify(mapper).selectByIdAndTenantIdIncludingDeleted(RECEIPT_ID, TENANT_ID);
    }

    @Test
    void testSelectByIdAndTenantIdIncludingDeleted_isExactTenantReadWithoutSoftDeleteFilter()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingReceiptMapper.class.getMethod(
                "selectByIdAndTenantIdIncludingDeleted", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("WHERE ID = #{ID} AND TENANT_ID = #{TENANTID}"));
        assertTrue(!sql.contains("DELETED = 0"));
    }

    @Test
    void testSelectListByOrderId_passesCurrentTenantAndKeepsDatabaseOrder() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptMapper mapper = mock(ProjectOutsourcingReceiptMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingReceiptDO first = ProjectOutsourcingReceiptDO.builder().id(1L).build();
        ProjectOutsourcingReceiptDO second = ProjectOutsourcingReceiptDO.builder().id(2L).build();
        doReturn(Arrays.asList(second, first)).when(mapper)
                .selectListByOrderIdAndTenantId(ORDER_ID, TENANT_ID);

        assertEquals(Arrays.asList(first, second), mapper.selectListByOrderId(ORDER_ID));
        verify(mapper).selectListByOrderIdAndTenantId(ORDER_ID, TENANT_ID);
    }

    @Test
    void testSelectByIdAndTenantIdForUpdate_hasStrictTenantOrderedLockSql() throws NoSuchMethodException {
        Method method = ProjectOutsourcingReceiptMapper.class.getMethod(
                "selectByIdAndTenantIdForUpdate", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("WHERE ID = #{ID} AND TENANT_ID = #{TENANTID} AND DELETED = 0"));
        assertTrue(sql.endsWith("ORDER BY ID ASC FOR UPDATE"));
    }

    @Test
    void testSelectListByOrderIdAndTenantIdForUpdate_hasOrderTenantSoftDeleteAndStableLockSql()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingReceiptMapper.class.getMethod(
                "selectListByOrderIdAndTenantIdForUpdate", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("FROM PROJECT_OUTSOURCING_RECEIPT"));
        assertTrue(sql.contains(
                "WHERE ORDER_ID = #{ORDERID} AND TENANT_ID = #{TENANTID} AND DELETED = 0"));
        assertTrue(sql.endsWith("ORDER BY ID ASC FOR UPDATE"));
    }

    @Test
    void testReversalOrderGuard_usesLatestPostedStockLedger() throws NoSuchMethodException {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptMapper mapper = mock(ProjectOutsourcingReceiptMapper.class, CALLS_REAL_METHODS);
        doReturn(Arrays.asList(12L, 11L)).when(mapper)
                .selectConfirmedReceiptIdsByPostingOrderForUpdate(ORDER_ID, TENANT_ID);

        assertTrue(mapper.isLatestConfirmedReceiptForUpdate(ORDER_ID, 12L));

        Method method = ProjectOutsourcingReceiptMapper.class.getMethod(
                "selectConfirmedReceiptIdsByPostingOrderForUpdate", Long.class, Long.class);
        String sql = normalizedSql(method);
        assertTrue(sql.contains("MAX(COALESCE(I.TARGET_STOCK_LEDGER_ID, I.SOURCE_STOCK_LEDGER_ID))"));
        assertTrue(sql.contains("I.TENANT_ID = #{TENANTID}"));
        assertTrue(sql.contains("ORDER BY (SELECT MAX("));
        assertTrue(sql.endsWith("FOR UPDATE"));
    }

    @Test
    void testStatusUpdates_areTenantScopedCompareAndSet() throws NoSuchMethodException {
        Method confirm = ProjectOutsourcingReceiptMapper.class.getMethod("markConfirmedForTenant",
                Long.class, String.class, Long.class, java.time.LocalDateTime.class, Long.class);
        Method reverse = ProjectOutsourcingReceiptMapper.class.getMethod("markReversedForTenant",
                Long.class, String.class, Long.class, java.time.LocalDateTime.class, String.class, Long.class);
        String confirmSql = normalizedUpdateSql(confirm);
        String reverseSql = normalizedUpdateSql(reverse);
        assertTrue(confirmSql.contains("TENANT_ID = #{TENANTID} AND DELETED = 0 AND STATUS = 'DRAFT'"));
        assertTrue(reverseSql.contains("TENANT_ID = #{TENANTID} AND DELETED = 0 AND STATUS = 'CONFIRMED'"));
    }

    private static String normalizedSql(Method method) {
        return String.join(" ", method.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizedUpdateSql(Method method) {
        return String.join(" ", method.getAnnotation(Update.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

}
