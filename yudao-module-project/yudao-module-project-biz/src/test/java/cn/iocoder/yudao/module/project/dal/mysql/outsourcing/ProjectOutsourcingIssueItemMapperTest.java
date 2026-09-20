package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueLotFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProjectOutsourcingIssueItemMapperTest {

    private static final Long ISSUE_ID = 10L;
    private static final Long TENANT_ID = 20L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void testSelectListByIssueIdAndTenantIdForUpdate_ordersRowsBeforeLocking()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingIssueItemMapper.class.getMethod(
                "selectListByIssueIdAndTenantIdForUpdate", Long.class, Long.class);

        assertTrue(normalizedSql(method).endsWith("ORDER BY ID ASC FOR UPDATE"));
    }

    @Test
    void testConfirmedQuantityLockingRead_locksRowsByIdWithoutAggregation()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingIssueItemMapper.class.getMethod(
                "selectConfirmedItemsByOrderItemIdsForUpdate", Collection.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("SELECT I.ID, I.ORDER_ITEM_ID, I.QUANTITY"));
        assertTrue(sql.endsWith("ORDER BY I.ID ASC FOR UPDATE </SCRIPT>"));
        assertFalse(sql.contains("SUM("));
        assertFalse(sql.contains("GROUP BY"));
    }

    @Test
    void testSumConfirmedNetQuantityByOrderItemIdsForUpdate_aggregatesLockedRowsInJava() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingIssueItemMapper mapper = mock(
                ProjectOutsourcingIssueItemMapper.class, CALLS_REAL_METHODS);
        List<Long> orderItemIds = Arrays.asList(101L, 102L);
        doReturn(Arrays.asList(
                item(1L, 101L, "1.2500"),
                item(2L, 101L, "2.7500"),
                item(3L, 102L, "4.0000")))
                .when(mapper).selectConfirmedItemsByOrderItemIdsForUpdate(orderItemIds, TENANT_ID);

        Map<Long, BigDecimal> quantities =
                mapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(orderItemIds);

        assertEquals(new BigDecimal("4.0000"), quantities.get(101L));
        assertEquals(new BigDecimal("4.0000"), quantities.get(102L));
        verify(mapper).selectConfirmedItemsByOrderItemIdsForUpdate(orderItemIds, TENANT_ID);
    }

    @Test
    void testSelectConfirmedIssueLotFactsForUpdate_passesCurrentTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingIssueItemMapper mapper = mock(
                ProjectOutsourcingIssueItemMapper.class, CALLS_REAL_METHODS);
        List<Long> orderItemIds = Arrays.asList(101L, 102L);
        List<ProjectOutsourcingIssueLotFactDO> rows = Arrays.asList(
                ProjectOutsourcingIssueLotFactDO.builder().issueItemId(1L).build(),
                ProjectOutsourcingIssueLotFactDO.builder().issueItemId(2L).build());
        doReturn(rows).when(mapper).selectConfirmedIssueLotFactsByOrderItemIdsAndTenantIdForUpdate(
                orderItemIds, TENANT_ID);

        assertEquals(rows, mapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(orderItemIds));
        verify(mapper).selectConfirmedIssueLotFactsByOrderItemIdsAndTenantIdForUpdate(
                orderItemIds, TENANT_ID);
    }

    @Test
    void testConfirmedIssueLotFactLockingRead_hasCompleteFactsTenantIsolationAndStableFifo()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingIssueItemMapper.class.getMethod(
                "selectConfirmedIssueLotFactsByOrderItemIdsAndTenantIdForUpdate",
                Collection.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("I.ID AS ISSUE_ITEM_ID"));
        assertTrue(sql.contains("I.ORDER_ITEM_ID"));
        assertTrue(sql.contains("I.MATERIAL_ID"));
        assertTrue(sql.contains("I.QUANTITY AS ISSUED_QUANTITY"));
        assertTrue(sql.contains("I.INVENTORY_UNIT_COST"));
        assertTrue(sql.contains("I.TARGET_STOCK_LEDGER_ID"));
        assertTrue(sql.contains("H.CONFIRMED_AT"));
        assertTrue(sql.contains("H.TENANT_ID = I.TENANT_ID AND H.DELETED = 0"));
        assertTrue(sql.contains("I.TENANT_ID = #{TENANTID} AND I.DELETED = 0"));
        assertTrue(sql.contains("H.STATUS = 'CONFIRMED'"));
        assertTrue(sql.endsWith(
                "ORDER BY H.CONFIRMED_AT ASC, I.TARGET_STOCK_LEDGER_ID ASC, I.ID ASC FOR UPDATE </SCRIPT>"));
    }

    private static ProjectOutsourcingIssueItemDO item(Long id, Long orderItemId, String quantity) {
        return ProjectOutsourcingIssueItemDO.builder().id(id).issueId(ISSUE_ID)
                .orderItemId(orderItemId).quantity(new BigDecimal(quantity)).build();
    }

    private static String normalizedSql(Method method) {
        return String.join(" ", method.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

}
