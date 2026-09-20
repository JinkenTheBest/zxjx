package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class ProjectOutsourcingChildFactGuardMapperTest {

    private static final Long ORDER_ID = 10L;
    private static final Long TENANT_ID = 20L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void testConfirmedChildQueries_useExplicitTenantDeletedStatusOrderLockingReadsWithoutOrderBy()
            throws NoSuchMethodException {
        assertLockingRead("selectConfirmedIssueIdsForUpdate", "project_outsourcing_issue");
        assertLockingRead("selectConfirmedReceiptIdsForUpdate", "project_outsourcing_receipt");
        assertLockingRead("selectConfirmedReconciliationIdsForUpdate", "project_outsourcing_reconciliation");
    }

    @Test
    void testHasConfirmedChildFactForUpdate_requiresTenantBeforeAnyQuery() {
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();

        assertThrows(NullPointerException.class, () -> mapper.hasConfirmedChildFactForUpdate(ORDER_ID));

        verify(mapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedChildFactForUpdate_issueHitUsesTenantAndShortCircuits() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        doReturn(Collections.singletonList(101L)).when(mapper)
                .selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);

        assertTrue(mapper.hasConfirmedChildFactForUpdate(ORDER_ID));

        verify(mapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedChildFactForUpdate_receiptHitUsesTenantAndShortCircuits() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        doReturn(Collections.singletonList(102L)).when(mapper)
                .selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);

        assertTrue(mapper.hasConfirmedChildFactForUpdate(ORDER_ID));

        verify(mapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedChildFactForUpdate_reconciliationHitUsesTenantAfterEarlierMisses() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        doReturn(Collections.singletonList(103L)).when(mapper)
                .selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);

        assertTrue(mapper.hasConfirmedChildFactForUpdate(ORDER_ID));

        verify(mapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedChildFactForUpdate_allEmptyContractsReturnFalse() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);

        assertFalse(mapper.hasConfirmedChildFactForUpdate(ORDER_ID));

        verify(mapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedChildFactForUpdate_issueQueryFailurePropagates() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        RuntimeException failure = new RuntimeException("issue locking read failed");
        doThrow(failure).when(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> mapper.hasConfirmedChildFactForUpdate(ORDER_ID));

        assertSame(failure, thrown);
        verify(mapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedChildFactForUpdate_receiptQueryFailurePropagates() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        RuntimeException failure = new RuntimeException("receipt locking read failed");
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        doThrow(failure).when(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> mapper.hasConfirmedChildFactForUpdate(ORDER_ID));

        assertSame(failure, thrown);
        verify(mapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedChildFactForUpdate_reconciliationQueryFailurePropagates() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        RuntimeException failure = new RuntimeException("reconciliation locking read failed");
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        doThrow(failure).when(mapper).selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> mapper.hasConfirmedChildFactForUpdate(ORDER_ID));

        assertSame(failure, thrown);
        verify(mapper).hasConfirmedChildFactForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedIssueIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedReceiptOrReconciliationForUpdate_receiptHitShortCircuits() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        doReturn(Collections.singletonList(102L)).when(mapper)
                .selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);

        assertTrue(mapper.hasConfirmedReceiptOrReconciliationForUpdate(ORDER_ID));

        verify(mapper).hasConfirmedReceiptOrReconciliationForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedReceiptOrReconciliationForUpdate_checksReconciliationAfterReceiptMiss() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        doReturn(Collections.emptyList()).when(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        doReturn(Collections.singletonList(103L)).when(mapper)
                .selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);

        assertTrue(mapper.hasConfirmedReceiptOrReconciliationForUpdate(ORDER_ID));

        verify(mapper).hasConfirmedReceiptOrReconciliationForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedReceiptIdsForUpdate(ORDER_ID, TENANT_ID);
        verify(mapper).selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testHasConfirmedReconciliationForUpdate_usesTenantLockingReadOnly() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingChildFactGuardMapper mapper = mapper();
        doReturn(Collections.singletonList(103L)).when(mapper)
                .selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);

        assertTrue(mapper.hasConfirmedReconciliationForUpdate(ORDER_ID));

        verify(mapper).hasConfirmedReconciliationForUpdate(ORDER_ID);
        verify(mapper).selectConfirmedReconciliationIdsForUpdate(ORDER_ID, TENANT_ID);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void testIssueReversalOrderGuard_usesLatestPostedTargetLedgerInsteadOfTimestamp() throws Exception {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingIssueMapper mapper = mock(ProjectOutsourcingIssueMapper.class, CALLS_REAL_METHODS);
        doReturn(Arrays.asList(101L, 102L)).when(mapper)
                .selectConfirmedIssueIdsByPostingOrderForUpdate(ORDER_ID, TENANT_ID);

        assertTrue(mapper.isLatestConfirmedIssueForUpdate(ORDER_ID, 101L));
        assertFalse(mapper.isLatestConfirmedIssueForUpdate(ORDER_ID, 102L));

        Method lockingRead = ProjectOutsourcingIssueMapper.class.getMethod(
                "selectConfirmedIssueIdsByPostingOrderForUpdate", Long.class, Long.class);
        String sql = String.join(" ", lockingRead.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
        assertTrue(sql.contains("SELECT I.ID FROM PROJECT_OUTSOURCING_ISSUE I"));
        assertTrue(sql.contains("MAX(II.TARGET_STOCK_LEDGER_ID)"));
        assertTrue(sql.contains("II.ISSUE_ID = I.ID"));
        assertTrue(sql.contains("II.TENANT_ID = #{TENANTID}"));
        assertTrue(sql.contains("II.DELETED = 0"));
        assertTrue(sql.contains("ORDER BY (SELECT MAX(II.TARGET_STOCK_LEDGER_ID)"));
        assertTrue(sql.contains("DESC, I.ID DESC"));
        assertTrue(sql.endsWith("FOR UPDATE"));
        assertFalse(sql.contains("LIMIT"));
    }

    private static ProjectOutsourcingChildFactGuardMapper mapper() {
        return mock(ProjectOutsourcingChildFactGuardMapper.class, CALLS_REAL_METHODS);
    }

    private static void assertLockingRead(String methodName, String tableName) throws NoSuchMethodException {
        Method method = ProjectOutsourcingChildFactGuardMapper.class
                .getMethod(methodName, Long.class, Long.class);
        Select select = method.getAnnotation(Select.class);
        assertTrue(select != null, methodName + " must declare @Select");
        String sql = String.join(" ", select.value()).replaceAll("\\s+", " ")
                .trim().toUpperCase(Locale.ROOT);
        assertTrue(sql.contains("SELECT ID FROM " + tableName.toUpperCase(Locale.ROOT)));
        assertTrue(sql.contains("WHERE TENANT_ID = #{TENANTID} AND DELETED = 0 "
                + "AND STATUS = 'CONFIRMED' AND ORDER_ID = #{ORDERID}"));
        assertTrue(List.class.isAssignableFrom(method.getReturnType()));
        assertTrue(sql.endsWith("FOR UPDATE"));
        assertFalse(sql.contains("LIMIT"));
        assertFalse(sql.contains("ORDER BY"));
    }

}
