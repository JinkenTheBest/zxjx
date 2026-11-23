package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectCostLedgerPostingServiceImplTest extends BaseMockitoUnitTest {

    private static final Long PROJECT_ID = 200L;
    private static final Long SOURCE_ID = 7L;
    private static final LocalDate OCCUR_DATE = LocalDate.of(2026, 7, 23);

    @InjectMocks
    private ProjectCostLedgerPostingServiceImpl service;

    @Mock
    private ProjectCostLedgerMapper ledgerMapper;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectStatsService projectStatsService;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(1L);
        org.mockito.Mockito.lenient().when(projectMapper.selectByIdForUpdate(PROJECT_ID))
                .thenReturn(ProjectBaseDO.builder().id(PROJECT_ID).build());
    }

    @ParameterizedTest
    @CsvSource({
            "process_initial_labor,labor",
            "process_dispatch_labor,labor",
            "repair_labor,labor",
            "rework_labor,labor",
            "monthly_manufacturing_allocation,manufacturing",
            "monthly_social_insurance_allocation,social_insurance",
            "freight_allocation,freight"
    })
    void testPost_phase2ActualCostPersistsMoneyWithoutWorkHours(String sourceType, String costType) {
        ProjectCostLedgerPostReqDTO req = ProjectCostLedgerPostReqDTO.builder()
                .idempotencyKey(sourceType + ":" + SOURCE_ID)
                .projectId(PROJECT_ID).sourceType(sourceType).sourceId(SOURCE_ID)
                .costType(costType).amount(new BigDecimal("400.12345678"))
                .occurDate(OCCUR_DATE).build();
        assignInsertedId(108L);
        when(projectMapper.selectByIdForUpdate(PROJECT_ID))
                .thenReturn(ProjectBaseDO.builder().id(PROJECT_ID).build());

        assertEquals(108L, service.post(req));

        ProjectCostLedgerDO inserted = captureInserted();
        assertDecimal("400.12345678", inserted.getAmount());
        assertNull(inserted.getWorkHours());
        assertEquals(sourceType + ":" + SOURCE_ID, inserted.getIdempotencyKey());
        assertEquals(1L, inserted.getTenantId());
        verify(projectStatsService).recalculateProjectCost(PROJECT_ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.000000001", "10000000000000000.00"})
    void testPost_rejectsAmountsThatCannotFitTheLedgerExactly(String amount) {
        ProjectCostLedgerPostReqDTO request = original("overflow", "outsourcing_service", amount);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.post(request));

        assertTrue(failure.getMessage().startsWith("成本入账失败："));
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_phase2SourceRejectsCallerInventedIdempotencyKey() {
        ProjectCostLedgerPostReqDTO req = ProjectCostLedgerPostReqDTO.builder()
                .idempotencyKey("different-click")
                .projectId(PROJECT_ID).sourceType("repair_labor").sourceId(SOURCE_ID)
                .costType("labor").amount(new BigDecimal("400.00"))
                .occurDate(OCCUR_DATE).build();

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_phase2ConflictingPayloadReportsChineseBusinessNode() {
        ProjectCostLedgerPostReqDTO req = post("repair_labor:7", "repair_labor", SOURCE_ID,
                "labor", "400.00", null);
        ProjectCostLedgerDO stored = ledger(109L, req);
        stored.setAmount(new BigDecimal("300.00"));
        when(projectMapper.selectByIdForUpdate(PROJECT_ID))
                .thenReturn(ProjectBaseDO.builder().id(PROJECT_ID).build());
        when(ledgerMapper.selectByIdempotencyKey(req.getIdempotencyKey())).thenReturn(stored);

        ServiceException error = assertThrows(ServiceException.class, () -> service.post(req));

        assertTrue(error.getMessage().startsWith("成本入账失败："));
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test void oldOutsourcingSourceRequiresAccessibleProjectBeforeLedgerLockOrWrite() {
        when(projectMapper.selectByIdForUpdate(PROJECT_ID)).thenReturn(null);
        ProjectCostLedgerPostReqDTO req = post("old-source", "outsourcing_reconciliation", SOURCE_ID,
                "outsourcing_service", "80.00", null);
        assertThrows(ServiceException.class, () -> service.post(req));
        org.mockito.Mockito.verifyNoInteractions(ledgerMapper);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @ParameterizedTest
    @CsvSource({
            "outsourcing_service,80.00",
            "outsourcing_loss,12.50"
    })
    void testPost_serviceAndLossOriginalsRequireAndPersistPositiveAmount(String costType, String amount) {
        ProjectCostLedgerPostReqDTO req = original("positive-" + costType, costType, amount);
        assignInsertedId(101L);

        Long id = service.post(req);

        assertEquals(101L, id);
        ProjectCostLedgerDO inserted = captureInserted();
        assertEquals(PROJECT_ID, inserted.getProjectId());
        assertEquals("outsourcing_reconciliation", inserted.getSourceType());
        assertEquals(SOURCE_ID, inserted.getSourceId());
        assertEquals(costType, inserted.getCostType());
        assertDecimal(amount, inserted.getAmount());
        assertEquals(OCCUR_DATE, inserted.getOccurDate());
        assertEquals("cost posting test", inserted.getRemark());
        assertEquals(req.getIdempotencyKey(), inserted.getIdempotencyKey());
        assertEquals(Boolean.FALSE, inserted.getReverseFlag());
        assertNull(inserted.getReverseSourceId());
    }

    @Test
    void testPost_workReportLaborPersistsZeroAmountAndExactWorkHours() {
        ProjectCostLedgerPostReqDTO req = workReportLabor("work-report-labor", 77L,
                "0.00", "4.5000");
        assignInsertedId(103L);

        Long id = service.post(req);

        assertEquals(103L, id);
        ProjectCostLedgerDO inserted = captureInserted();
        assertEquals("work_report", inserted.getSourceType());
        assertEquals(77L, inserted.getSourceId());
        assertEquals("labor", inserted.getCostType());
        assertDecimal("0.00", inserted.getAmount());
        assertDecimal("4.5000", inserted.getWorkHours());
        assertEquals(req.getIdempotencyKey(), inserted.getIdempotencyKey());
        assertEquals(Boolean.FALSE, inserted.getReverseFlag());
        assertNull(inserted.getReverseSourceId());
    }

    @Test
    void testPost_workReportLaborRejectsNonZeroAmount() {
        ProjectCostLedgerPostReqDTO req = workReportLabor("work-report-labor-amount", 78L,
                "1.00", "4.5000");

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_workReportLaborRejectsNonPositiveWorkHours() {
        ProjectCostLedgerPostReqDTO req = workReportLabor("work-report-labor-hours", 79L,
                "0.00", "0.0000");

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testSyncWorkReportLaborHours_insertsZeroAmountAndExactQuantity() {
        assignInsertedId(104L);

        Long id = service.syncWorkReportLaborHours(77L, PROJECT_ID,
                new BigDecimal("4.5000"), OCCUR_DATE);

        assertEquals(104L, id);
        ProjectCostLedgerDO inserted = captureInserted();
        assertEquals("work_report:77", inserted.getIdempotencyKey());
        assertEquals("work_report", inserted.getSourceType());
        assertEquals(77L, inserted.getSourceId());
        assertEquals("labor", inserted.getCostType());
        assertDecimal("0.00", inserted.getAmount());
        assertDecimal("4.5000", inserted.getWorkHours());
    }

    @Test
    void testSyncWorkReportLaborHours_updatesExistingSingleRowIdempotently() {
        ProjectCostLedgerDO existing = ProjectCostLedgerDO.builder()
                .id(105L).projectId(PROJECT_ID).sourceType("work_report").sourceId(77L)
                .costType("labor").amount(new BigDecimal("0.00"))
                .workHours(new BigDecimal("2.0000")).occurDate(OCCUR_DATE)
                .idempotencyKey("work_report:77").reverseFlag(false).build();
        when(ledgerMapper.selectByIdempotencyKey("work_report:77")).thenReturn(existing);
        when(ledgerMapper.updateById(any(ProjectCostLedgerDO.class))).thenReturn(1);

        Long id = service.syncWorkReportLaborHours(77L, PROJECT_ID,
                new BigDecimal("4.5000"), OCCUR_DATE.plusDays(1));

        assertEquals(105L, id);
        ArgumentCaptor<ProjectCostLedgerDO> updateCaptor = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(ledgerMapper).updateById(updateCaptor.capture());
        assertEquals(105L, updateCaptor.getValue().getId());
        assertDecimal("0.00", updateCaptor.getValue().getAmount());
        assertDecimal("4.5000", updateCaptor.getValue().getWorkHours());
        assertEquals(OCCUR_DATE.plusDays(1), updateCaptor.getValue().getOccurDate());
    }

    @Test
    void testSyncWorkReportLaborHours_samePayloadReturnsExistingIdWithoutUpdate() {
        ProjectCostLedgerDO existing = ProjectCostLedgerDO.builder()
                .id(107L).projectId(PROJECT_ID).sourceType("work_report").sourceId(77L)
                .costType("labor").amount(new BigDecimal("0.00"))
                .workHours(new BigDecimal("4.5000")).occurDate(OCCUR_DATE)
                .idempotencyKey("work_report:77").reverseFlag(false).build();
        when(ledgerMapper.selectByIdempotencyKey("work_report:77")).thenReturn(existing);

        Long id = service.syncWorkReportLaborHours(77L, PROJECT_ID,
                new BigDecimal("4.5000"), OCCUR_DATE);

        assertEquals(107L, id);
        verify(ledgerMapper, never()).updateById(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testSyncWorkReportLaborHours_rejectsExistingNonZeroAmountWithoutUpdate() {
        ProjectCostLedgerDO existing = ProjectCostLedgerDO.builder()
                .id(106L).projectId(PROJECT_ID).sourceType("work_report").sourceId(77L)
                .costType("labor").amount(new BigDecimal("1.00"))
                .workHours(new BigDecimal("2.0000")).occurDate(OCCUR_DATE)
                .idempotencyKey("work_report:77").reverseFlag(false).build();
        when(ledgerMapper.selectByIdempotencyKey("work_report:77")).thenReturn(existing);

        assertThrows(ServiceException.class, () -> service.syncWorkReportLaborHours(77L, PROJECT_ID,
                new BigDecimal("4.5000"), OCCUR_DATE));

        verify(ledgerMapper, never()).updateById(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_nonLaborRejectsWorkHours() {
        ProjectCostLedgerPostReqDTO req = original("non-labor-hours", "outsourcing_service", "80.00");
        req.setWorkHours(new BigDecimal("1.0000"));

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @ParameterizedTest
    @CsvSource({
            "outsourcing_service,0.00",
            "outsourcing_service,-0.01",
            "outsourcing_loss,0.00",
            "outsourcing_loss,-1.00"
    })
    void testPost_serviceAndLossRejectNonPositiveOriginal(String costType, String amount) {
        ProjectCostLedgerPostReqDTO req = original("non-positive-" + costType + amount, costType, amount);

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"15.25", "-15.25"})
    void testPost_adjustmentAcceptsNonZeroSignedOriginal(String amount) {
        ProjectCostLedgerPostReqDTO req = original("adjustment-" + amount,
                "outsourcing_adjustment", amount);
        assignInsertedId(102L);

        Long id = service.post(req);

        assertEquals(102L, id);
        assertDecimal(amount, captureInserted().getAmount());
    }

    @Test
    void testPost_adjustmentRejectsZero() {
        ProjectCostLedgerPostReqDTO req = original("adjustment-zero",
                "outsourcing_adjustment", "0.00");

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @ParameterizedTest(name = "invalid request type combination: {0}")
    @ValueSource(strings = {"original-reverse-source-type", "reverse-original-source-type",
            "unknown-source-type", "unknown-cost-type"})
    void testPost_rejectsInvalidSourceTypeAndCostTypeCombinations(String scenario) {
        ProjectCostLedgerPostReqDTO req;
        if ("original-reverse-source-type".equals(scenario)) {
            req = post("invalid-original-type", "outsourcing_reconciliation_reverse", SOURCE_ID,
                    "outsourcing_service", "80.00", null);
        } else if ("reverse-original-source-type".equals(scenario)) {
            req = post("invalid-reverse-type", "outsourcing_reconciliation", SOURCE_ID,
                    "outsourcing_service", "-80.00", 401L);
        } else if ("unknown-source-type".equals(scenario)) {
            req = post("unknown-source-type", "unknown_source", SOURCE_ID,
                    "outsourcing_service", "80.00", null);
        } else {
            req = original("invalid-cost-type", "unknown_cost", "80.00");
        }

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_sameKeyAndSameCompletePayloadReturnsOriginalId() {
        ProjectCostLedgerPostReqDTO req = original("same-key", "outsourcing_service", "80.00");
        when(ledgerMapper.selectByIdempotencyKey(eq(req.getIdempotencyKey())))
                .thenReturn(ledger(301L, req));

        Long id = service.post(req);

        assertEquals(301L, id);
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @ParameterizedTest(name = "different persisted payload field: {0}")
    @ValueSource(strings = {"sourceType", "sourceId", "projectId", "costType", "amount",
            "workHours", "occurDate", "remark", "reverseFlag", "reverseSourceId"})
    void testPost_sameKeyWithAnyDifferentPersistedPayloadFieldIsConflict(String field) {
        ProjectCostLedgerPostReqDTO req = original("payload-conflict", "outsourcing_service", "80.00");
        ProjectCostLedgerDO existing = ledger(302L, req);
        makePersistedPayloadDifferent(existing, field);
        when(ledgerMapper.selectByIdempotencyKey(eq(req.getIdempotencyKey()))).thenReturn(existing);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.post(req));

        assertTrue(failure.getMessage() != null && !failure.getMessage().trim().isEmpty());
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @ParameterizedTest
    @CsvSource({
            "outsourcing_service,100.12345678,-100.12345678",
            "outsourcing_loss,80.00,-80.00",
            "outsourcing_adjustment,80.00,-80.00",
            "outsourcing_adjustment,-12.34,12.34"
    })
    void testPost_reverseAmountIsExactNegationForPositiveAndNegativeOriginals(
            String costType, String originalAmount, String reverseAmount) {
        ProjectCostLedgerDO source = originalLedger(401L, costType, originalAmount);
        ProjectCostLedgerPostReqDTO req = reverse("exact-reverse-" + originalAmount,
                costType, reverseAmount, source.getId());
        when(ledgerMapper.selectByIdForUpdate(source.getId())).thenReturn(source);
        assignInsertedId(402L);

        Long id = service.post(req);

        assertEquals(402L, id);
        InOrder order = inOrder(ledgerMapper);
        order.verify(ledgerMapper).selectByIdempotencyKey(req.getIdempotencyKey());
        order.verify(ledgerMapper).selectByIdForUpdate(source.getId());
        order.verify(ledgerMapper).selectByReverseSourceIdForUpdate(source.getId());
        order.verify(ledgerMapper).insert(any(ProjectCostLedgerDO.class));
        ProjectCostLedgerDO inserted = captureInserted();
        assertDecimal(reverseAmount, inserted.getAmount());
        assertEquals(Boolean.TRUE, inserted.getReverseFlag());
        assertEquals(source.getId(), inserted.getReverseSourceId());
    }

    @ParameterizedTest
    @CsvSource({
            "80.00,-79.99",
            "-12.34,12.35"
    })
    void testPost_reverseRejectsWrongAmountForPositiveAndNegativeOriginals(
            String originalAmount, String reverseAmount) {
        ProjectCostLedgerDO source = originalLedger(405L, "outsourcing_adjustment", originalAmount);
        ProjectCostLedgerPostReqDTO req = reverse("wrong-reverse-" + originalAmount,
                "outsourcing_adjustment", reverseAmount, source.getId());
        when(ledgerMapper.selectByIdForUpdate(source.getId())).thenReturn(source);

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_reverseMissingSourceFailsExplicitlyWithoutInsert() {
        ProjectCostLedgerPostReqDTO req = reverse("missing-reverse-source",
                "outsourcing_service", "-80.00", 409L);
        when(ledgerMapper.selectByIdForUpdate(409L)).thenReturn(null);

        ServiceException failure = assertThrows(ServiceException.class, () -> service.post(req));

        assertTrue(failure.getMessage() != null && !failure.getMessage().trim().isEmpty());
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_sameReverseKeyAndCompletePayloadReturnsOriginalId() {
        ProjectCostLedgerPostReqDTO req = reverse("same-reverse-key",
                "outsourcing_service", "-80.00", 410L);
        when(ledgerMapper.selectByIdempotencyKey(req.getIdempotencyKey()))
                .thenReturn(ledger(411L, req));

        Long id = service.post(req);

        assertEquals(411L, id);
        verify(ledgerMapper, never()).selectByIdForUpdate(any());
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_sameReverseKeyFoundAfterSourceLockReturnsOriginalId() {
        ProjectCostLedgerDO source = originalLedger(412L, "outsourcing_service", "80.00");
        ProjectCostLedgerPostReqDTO req = reverse("locked-same-reverse-key",
                "outsourcing_service", "-80.00", source.getId());
        ProjectCostLedgerDO existingReverse = ledger(413L, req);
        when(ledgerMapper.selectByIdForUpdate(source.getId())).thenReturn(source);
        when(ledgerMapper.selectByReverseSourceIdForUpdate(source.getId())).thenReturn(existingReverse);

        Long id = service.post(req);

        assertEquals(existingReverse.getId(), id);
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @Test
    void testPost_outerTransactionTranslatesDuplicateKey() {
        ProjectCostLedgerPostReqDTO req = original("outer-duplicate",
                "outsourcing_service", "80.00");
        TransactionSynchronizationManager.setActualTransactionActive(true);
        when(ledgerMapper.insert(any(ProjectCostLedgerDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate source"));

        assertThrows(ServiceException.class, () -> service.post(req));
    }

    @Test
    void testPost_eachOriginalCanBeReversedOnlyOnce() {
        ProjectCostLedgerDO source = originalLedger(411L, "outsourcing_service", "80.00");
        ProjectCostLedgerPostReqDTO req = reverse("second-reverse",
                "outsourcing_service", "-80.00", source.getId());
        when(ledgerMapper.selectByIdForUpdate(source.getId())).thenReturn(source);
        when(ledgerMapper.selectByReverseSourceIdForUpdate(source.getId()))
                .thenReturn(ProjectCostLedgerDO.builder().id(412L).reverseSourceId(source.getId()).build());

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @ParameterizedTest(name = "invalid reverse source field: {0}")
    @ValueSource(strings = {"sourceType", "sourceId", "projectId", "costType"})
    void testPost_reverseValidatesSourceTypeSourceIdProjectAndCostType(String field) {
        ProjectCostLedgerDO source = originalLedger(421L, "outsourcing_service", "80.00");
        ProjectCostLedgerPostReqDTO req = reverse("invalid-source-" + field,
                "outsourcing_service", "-80.00", source.getId());
        if ("sourceType".equals(field)) {
            source.setSourceType("other_source");
        } else if ("sourceId".equals(field)) {
            source.setSourceId(SOURCE_ID + 1);
        } else if ("projectId".equals(field)) {
            source.setProjectId(PROJECT_ID + 1);
        } else if ("costType".equals(field)) {
            source.setCostType("outsourcing_loss");
        }
        when(ledgerMapper.selectByIdForUpdate(source.getId())).thenReturn(source);

        assertThrows(ServiceException.class, () -> service.post(req));

        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testPost_insertAffectedRowsMustEqualOne(int affectedRows) {
        ProjectCostLedgerPostReqDTO req = original("affected-rows-" + affectedRows,
                "outsourcing_service", "80.00");
        when(ledgerMapper.insert(any(ProjectCostLedgerDO.class))).thenReturn(affectedRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> service.post(req));

        assertTrue(failure.getMessage().contains("cost ledger insert"));
    }

    private ProjectCostLedgerPostReqDTO original(String key, String costType, String amount) {
        return post(key, "outsourcing_reconciliation", SOURCE_ID, costType, amount, null);
    }

    private ProjectCostLedgerPostReqDTO reverse(String key, String costType, String amount,
                                                 Long reverseSourceId) {
        return post(key, "outsourcing_reconciliation_reverse", SOURCE_ID,
                costType, amount, reverseSourceId);
    }

    private ProjectCostLedgerPostReqDTO workReportLabor(String key, Long sourceId,
                                                         String amount, String workHours) {
        return ProjectCostLedgerPostReqDTO.builder()
                .idempotencyKey(key)
                .projectId(PROJECT_ID)
                .sourceType("work_report")
                .sourceId(sourceId)
                .costType("labor")
                .amount(new BigDecimal(amount))
                .workHours(new BigDecimal(workHours))
                .occurDate(OCCUR_DATE)
                .remark("work report labor test")
                .build();
    }

    private ProjectCostLedgerPostReqDTO post(String key, String sourceType, Long sourceId,
                                              String costType, String amount, Long reverseSourceId) {
        return ProjectCostLedgerPostReqDTO.builder()
                .idempotencyKey(key)
                .projectId(PROJECT_ID)
                .sourceType(sourceType)
                .sourceId(sourceId)
                .costType(costType)
                .amount(new BigDecimal(amount))
                .occurDate(OCCUR_DATE)
                .remark("cost posting test")
                .reverseSourceId(reverseSourceId)
                .build();
    }

    private ProjectCostLedgerDO ledger(Long id, ProjectCostLedgerPostReqDTO req) {
        return ProjectCostLedgerDO.builder()
                .id(id)
                .projectId(req.getProjectId())
                .sourceType(req.getSourceType())
                .sourceId(req.getSourceId())
                .costType(req.getCostType())
                .amount(req.getAmount())
                .workHours(req.getWorkHours())
                .occurDate(req.getOccurDate())
                .remark(req.getRemark())
                .idempotencyKey(req.getIdempotencyKey())
                .reverseFlag(req.getReverseSourceId() != null)
                .reverseSourceId(req.getReverseSourceId())
                .build();
    }

    private ProjectCostLedgerDO originalLedger(Long id, String costType, String amount) {
        return ProjectCostLedgerDO.builder()
                .id(id)
                .projectId(PROJECT_ID)
                .sourceType("outsourcing_reconciliation")
                .sourceId(SOURCE_ID)
                .costType(costType)
                .amount(new BigDecimal(amount))
                .occurDate(OCCUR_DATE)
                .idempotencyKey("original-" + id)
                .reverseFlag(false)
                .build();
    }

    private void makePersistedPayloadDifferent(ProjectCostLedgerDO ledger, String field) {
        if ("sourceType".equals(field)) {
            ledger.setSourceType("other_source");
        } else if ("sourceId".equals(field)) {
            ledger.setSourceId(SOURCE_ID + 1);
        } else if ("projectId".equals(field)) {
            ledger.setProjectId(PROJECT_ID + 1);
        } else if ("costType".equals(field)) {
            ledger.setCostType("outsourcing_loss");
        } else if ("amount".equals(field)) {
            ledger.setAmount(new BigDecimal("80.01"));
        } else if ("workHours".equals(field)) {
            ledger.setWorkHours(new BigDecimal("1.0000"));
        } else if ("occurDate".equals(field)) {
            ledger.setOccurDate(OCCUR_DATE.plusDays(1));
        } else if ("remark".equals(field)) {
            ledger.setRemark("different remark");
        } else if ("reverseFlag".equals(field)) {
            ledger.setReverseFlag(true);
        } else if ("reverseSourceId".equals(field)) {
            ledger.setReverseFlag(true);
            ledger.setReverseSourceId(999L);
        } else {
            throw new AssertionError("unknown payload field: " + field);
        }
    }

    private void assignInsertedId(Long id) {
        when(ledgerMapper.insert(any(ProjectCostLedgerDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectCostLedgerDO.class).setId(id);
            return 1;
        });
    }

    private ProjectCostLedgerDO captureInserted() {
        ArgumentCaptor<ProjectCostLedgerDO> captor = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(ledgerMapper).insert(captor.capture());
        return captor.getValue();
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
