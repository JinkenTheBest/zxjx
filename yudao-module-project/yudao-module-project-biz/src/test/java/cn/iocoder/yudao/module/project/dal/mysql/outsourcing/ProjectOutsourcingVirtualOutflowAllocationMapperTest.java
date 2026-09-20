package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProjectOutsourcingVirtualOutflowAllocationMapperTest {

    private static final String OUTFLOW_TYPE = "OUTSOURCING_RECEIPT";
    private static final Long OUTFLOW_ID = 10L;
    private static final Long OUTFLOW_ITEM_ID = 20L;
    private static final Long SOURCE_ISSUE_ITEM_ID = 30L;
    private static final Long TENANT_ID = 40L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void testSelectListByOutflow_passesCurrentTenantAndKeepsDatabaseOrder() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingVirtualOutflowAllocationMapper mapper = mock(
                ProjectOutsourcingVirtualOutflowAllocationMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingVirtualOutflowAllocationDO first = row(1L);
        ProjectOutsourcingVirtualOutflowAllocationDO second = row(2L);
        doReturn(Arrays.asList(second, first)).when(mapper)
                .selectListByOutflowAndTenantId(OUTFLOW_TYPE, OUTFLOW_ID, TENANT_ID);

        assertEquals(Arrays.asList(first, second), mapper.selectListByOutflow(OUTFLOW_TYPE, OUTFLOW_ID));
        verify(mapper).selectListByOutflowAndTenantId(OUTFLOW_TYPE, OUTFLOW_ID, TENANT_ID);
    }

    @Test
    void testSelectListByOutflowItemAndSource_passesCurrentTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingVirtualOutflowAllocationMapper mapper = mock(
                ProjectOutsourcingVirtualOutflowAllocationMapper.class, CALLS_REAL_METHODS);
        List<ProjectOutsourcingVirtualOutflowAllocationDO> rows = Arrays.asList(row(1L), row(2L));
        doReturn(rows).when(mapper).selectListByOutflowItemAndSourceAndTenantId(
                OUTFLOW_TYPE, OUTFLOW_ITEM_ID, SOURCE_ISSUE_ITEM_ID, TENANT_ID);

        assertEquals(rows, mapper.selectListByOutflowItemAndSource(
                OUTFLOW_TYPE, OUTFLOW_ITEM_ID, SOURCE_ISSUE_ITEM_ID));
        verify(mapper).selectListByOutflowItemAndSourceAndTenantId(
                OUTFLOW_TYPE, OUTFLOW_ITEM_ID, SOURCE_ISSUE_ITEM_ID, TENANT_ID);
    }

    @Test
    void testSelectListByOutflowAndTenantIdForUpdate_hasStrictTenantOrderedLockSql()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingVirtualOutflowAllocationMapper.class.getMethod(
                "selectListByOutflowAndTenantIdForUpdate", String.class, Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("OUTFLOW_TYPE = #{OUTFLOWTYPE} AND OUTFLOW_ID = #{OUTFLOWID}"));
        assertTrue(sql.contains("TENANT_ID = #{TENANTID} AND DELETED = 0"));
        assertTrue(sql.endsWith("ORDER BY ID ASC FOR UPDATE"));
    }

    @Test
    void testSelectListByReceiptIdForUpdate_usesCanonicalReceiptOutflowType() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingVirtualOutflowAllocationMapper mapper = mock(
                ProjectOutsourcingVirtualOutflowAllocationMapper.class, CALLS_REAL_METHODS);
        List<ProjectOutsourcingVirtualOutflowAllocationDO> rows = Arrays.asList(row(1L), row(2L));
        doReturn(rows).when(mapper).selectListByOutflowAndTenantIdForUpdate(
                "OUTSOURCING_RECEIPT", OUTFLOW_ID, TENANT_ID);

        assertEquals(rows, mapper.selectListByReceiptIdForUpdate(OUTFLOW_ID));
        verify(mapper).selectListByOutflowAndTenantIdForUpdate(
                "OUTSOURCING_RECEIPT", OUTFLOW_ID, TENANT_ID);
    }

    @Test
    void testSelectListByOutflowItemAndSourceAndTenantId_hasCompleteUniqueKeyAndSoftDeleteSql()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingVirtualOutflowAllocationMapper.class.getMethod(
                "selectListByOutflowItemAndSourceAndTenantId",
                String.class, Long.class, Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("FROM PROJECT_OUTSOURCING_VIRTUAL_OUTFLOW_ALLOCATION"));
        assertTrue(sql.contains("WHERE OUTFLOW_TYPE = #{OUTFLOWTYPE} "
                + "AND OUTFLOW_ITEM_ID = #{OUTFLOWITEMID} "
                + "AND SOURCE_ISSUE_ITEM_ID = #{SOURCEISSUEITEMID} "
                + "AND TENANT_ID = #{TENANTID} AND DELETED = 0"));
    }

    @Test
    void testSumConfirmedReceiptAllocatedQuantityBySourceIssueItemIdsForUpdate_aggregatesLockedRows() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingVirtualOutflowAllocationMapper mapper = mock(
                ProjectOutsourcingVirtualOutflowAllocationMapper.class, CALLS_REAL_METHODS);
        List<Long> sourceIssueItemIds = Arrays.asList(30L, 31L);
        doReturn(Arrays.asList(
                allocation(1L, 30L, "1.2500"),
                allocation(2L, 30L, "2.7500"),
                allocation(3L, 31L, "4.0000")))
                .when(mapper).selectConfirmedReceiptAllocationsBySourceIssueItemIdsAndTenantIdForUpdate(
                        sourceIssueItemIds, TENANT_ID);

        Map<Long, BigDecimal> quantities = mapper
                .sumConfirmedReceiptAllocatedQuantityBySourceIssueItemIdsForUpdate(sourceIssueItemIds);

        assertEquals(new BigDecimal("4.0000"), quantities.get(30L));
        assertEquals(new BigDecimal("4.0000"), quantities.get(31L));
        verify(mapper).selectConfirmedReceiptAllocationsBySourceIssueItemIdsAndTenantIdForUpdate(
                sourceIssueItemIds, TENANT_ID);
    }

    @Test
    void testConfirmedReceiptAllocationLockingRead_excludesReversedAndCrossTenantRows()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingVirtualOutflowAllocationMapper.class.getMethod(
                "selectConfirmedReceiptAllocationsBySourceIssueItemIdsAndTenantIdForUpdate",
                Collection.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("SELECT A.ID, A.SOURCE_ISSUE_ITEM_ID, A.QUANTITY, A.AMOUNT"));
        assertTrue(sql.contains("INNER JOIN PROJECT_OUTSOURCING_RECEIPT R ON R.ID = A.OUTFLOW_ID"));
        assertTrue(sql.contains("R.TENANT_ID = A.TENANT_ID AND R.DELETED = 0"));
        assertTrue(sql.contains("A.OUTFLOW_TYPE = 'OUTSOURCING_RECEIPT'"));
        assertTrue(sql.contains("A.TENANT_ID = #{TENANTID} AND A.DELETED = 0"));
        assertTrue(sql.contains("R.STATUS = 'CONFIRMED'"));
        assertTrue(sql.endsWith("ORDER BY A.ID ASC FOR UPDATE </SCRIPT>"));
    }

    private static ProjectOutsourcingVirtualOutflowAllocationDO row(Long id) {
        return ProjectOutsourcingVirtualOutflowAllocationDO.builder().id(id)
                .outflowType(OUTFLOW_TYPE).outflowId(OUTFLOW_ID).outflowItemId(OUTFLOW_ITEM_ID)
                .sourceIssueItemId(SOURCE_ISSUE_ITEM_ID).build();
    }

    private static ProjectOutsourcingVirtualOutflowAllocationDO allocation(
            Long id, Long sourceIssueItemId, String quantity) {
        return ProjectOutsourcingVirtualOutflowAllocationDO.builder().id(id)
                .outflowType("OUTSOURCING_RECEIPT").outflowId(OUTFLOW_ID)
                .outflowItemId(OUTFLOW_ITEM_ID).sourceIssueItemId(sourceIssueItemId)
                .quantity(new BigDecimal(quantity)).amount(new BigDecimal(quantity)).build();
    }

    private static String normalizedSql(Method method) {
        return String.join(" ", method.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

}
