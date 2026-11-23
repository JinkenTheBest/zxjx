package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostRevisionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectCostRevisionServiceImplTest extends BaseMockitoUnitTest {
    @Test void monthlyReworkMayReviseItsEffectiveDate() {
        java.time.LocalDate today = java.time.LocalDate.now();
        ProjectCostLedgerDO ledger = lockedLedger("600.00");
        ledger.setSourceType("rework_labor"); ledger.setOccurDate(today);
        ProjectCostRevisionReqDTO request = request();
        request.setExpectedOccurDate(today); request.setOccurDate(today.plusMonths(1));
        when(ledgerMapper.updateById(any(ProjectCostLedgerDO.class))).thenReturn(1);
        when(revisionMapper.insert(any(ProjectCostRevisionDO.class))).thenReturn(1);
        assertEquals(10L, service.revise(request));
        ArgumentCaptor<ProjectCostLedgerDO> effective = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(ledgerMapper).updateById(effective.capture());
        assertEquals(today.plusMonths(1), effective.getValue().getOccurDate());
    }

    @Test void monthlyAllocationStillCannotReviseItsDate() {
        lockedLedger("600.00");
        ProjectCostRevisionReqDTO request = request();
        request.setExpectedOccurDate(java.time.LocalDate.now());
        request.setOccurDate(java.time.LocalDate.now().plusMonths(1));
        assertThrows(ServiceException.class, () -> service.revise(request));
        verifyNoInteractions(revisionMapper, projectStatsService);
    }
    @Test void reworkDateOnlyChangeUpdatesEffectiveDateAndAuditsBothDates() {
        java.time.LocalDate before = java.time.LocalDate.now();
        java.time.LocalDate after = before.plusDays(2);
        ProjectCostLedgerDO ledger = lockedLedger("600.00");
        ledger.setSourceType("rework_record"); ledger.setOccurDate(before);
        ProjectCostRevisionReqDTO req = request(); req.setAmount(req.getExpectedAmount());
        org.springframework.beans.BeanWrapper wrapper = new org.springframework.beans.BeanWrapperImpl(req);
        assertDoesNotThrow(() -> {
            wrapper.setPropertyValue("expectedOccurDate", before);
            wrapper.setPropertyValue("occurDate", after);
        });
        when(ledgerMapper.updateById(any(ProjectCostLedgerDO.class))).thenReturn(1);
        when(revisionMapper.insert(any(ProjectCostRevisionDO.class))).thenReturn(1);
        service.revise(req);
        ArgumentCaptor<ProjectCostLedgerDO> effective = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(ledgerMapper).updateById(effective.capture());
        assertEquals(after, effective.getValue().getOccurDate());
        ArgumentCaptor<ProjectCostRevisionDO> audit = ArgumentCaptor.forClass(ProjectCostRevisionDO.class);
        verify(revisionMapper).insert(audit.capture());
        org.springframework.beans.BeanWrapper auditWrapper = new org.springframework.beans.BeanWrapperImpl(audit.getValue());
        assertEquals(before, auditWrapper.getPropertyValue("beforeOccurDate"));
        assertEquals(after, auditWrapper.getPropertyValue("afterOccurDate"));
    }
    @InjectMocks private ProjectCostRevisionServiceImpl service;
    @Mock private ProjectCostLedgerMapper ledgerMapper;
    @Mock private ProjectCostRevisionMapper revisionMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectStatsService projectStatsService;

    @BeforeEach void tenant() { TenantContextHolder.setTenantId(1L); }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void revisionReplacesEffectiveAmountAndKeepsSeparateHistory() {
        lockedLedger("600.00");
        when(ledgerMapper.updateById(any(ProjectCostLedgerDO.class))).thenReturn(1);
        when(revisionMapper.insert(any(ProjectCostRevisionDO.class))).thenReturn(1);

        assertEquals(10L, service.revise(request()));

        ArgumentCaptor<ProjectCostLedgerDO> effective = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(ledgerMapper).updateById(effective.capture());
        assertEquals(new BigDecimal("720.00"), effective.getValue().getAmount());
        assertEquals(10L, effective.getValue().getId());
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
        ArgumentCaptor<ProjectCostRevisionDO> history = ArgumentCaptor.forClass(ProjectCostRevisionDO.class);
        verify(revisionMapper).insert(history.capture());
        assertEquals(new BigDecimal("600.00"), history.getValue().getBeforeAmount());
        assertEquals(new BigDecimal("720.00"), history.getValue().getAfterAmount());
        assertEquals(1L, history.getValue().getTenantId());
        assertEquals("来源费用更正", history.getValue().getReason());
        verify(projectStatsService).recalculateProjectCost(20L);
    }

    @Test void reworkRevisionPreservesEightPlaceEffectiveCostAndTaxSnapshots() {
        ProjectCostLedgerDO ledger = lockedLedger("600.00");
        ledger.setSourceType("rework_labor");
        ProjectCostRevisionReqDTO request = request();
        request.setAmount(new BigDecimal("88.49557522"));
        request.setBeforeOriginalAmount(new BigDecimal("600.00"));
        request.setAfterOriginalAmount(new BigDecimal("100.00"));
        request.setAfterTaxRate(new BigDecimal("13"));
        request.setAfterNetAmount(new BigDecimal("88.49557522"));
        when(ledgerMapper.updateById(any(ProjectCostLedgerDO.class))).thenReturn(1);
        when(revisionMapper.insert(any(ProjectCostRevisionDO.class))).thenReturn(1);

        assertEquals(10L, service.revise(request));

        ArgumentCaptor<ProjectCostLedgerDO> effective = ArgumentCaptor.forClass(ProjectCostLedgerDO.class);
        verify(ledgerMapper).updateById(effective.capture());
        assertEquals(request.getAmount(), effective.getValue().getAmount());
        ArgumentCaptor<ProjectCostRevisionDO> history = ArgumentCaptor.forClass(ProjectCostRevisionDO.class);
        verify(revisionMapper).insert(history.capture());
        assertEquals(request.getBeforeOriginalAmount(), history.getValue().getBeforeOriginalAmount());
        assertEquals(request.getAfterOriginalAmount(), history.getValue().getAfterOriginalAmount());
        assertEquals(request.getAfterTaxRate(), history.getValue().getAfterTaxRate());
        assertEquals(request.getAfterNetAmount(), history.getValue().getAfterNetAmount());
    }

    @Test void retryOfOlderRevisionDoesNotOverwriteNewerEffectiveAmount() {
        lockedLedger("800.00");
        when(revisionMapper.selectByRevisionKey("source-revision:1")).thenReturn(history());

        assertEquals(10L, service.revise(request()));

        verify(ledgerMapper, never()).updateById(any(ProjectCostLedgerDO.class));
        verify(revisionMapper, never()).insert(any(ProjectCostRevisionDO.class));
        verifyNoInteractions(projectStatsService);
    }

    @Test void staleAmountIsRejectedInsteadOfLosingAnotherRevision() {
        lockedLedger("650.00");

        assertThrows(ServiceException.class, () -> service.revise(request()));

        verify(ledgerMapper, never()).updateById(any(ProjectCostLedgerDO.class));
        verify(revisionMapper, never()).insert(any(ProjectCostRevisionDO.class));
    }

    @Test void sameRevisionKeyWithDifferentAmountIsRejected() {
        lockedLedger("720.00");
        when(revisionMapper.selectByRevisionKey("source-revision:1")).thenReturn(history());
        ProjectCostRevisionReqDTO request = request();
        request.setAmount(new BigDecimal("900.00"));

        assertThrows(ServiceException.class, () -> service.revise(request));

        verify(ledgerMapper, never()).updateById(any(ProjectCostLedgerDO.class));
    }

    @Test void anotherProjectCannotReviseLedger() {
        ProjectCostLedgerDO ledger = lockedLedger("600.00");
        ledger.setProjectId(21L);

        assertThrows(ServiceException.class, () -> service.revise(request()));

        verifyNoInteractions(revisionMapper, projectStatsService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"freight_allocation", "repair_labor", "process_initial_labor",
            "process_dispatch_labor", "outsourcing_reconciliation"})
    void immutableSourcesCannotGainAnEditEntryThroughRevisionService(String source) {
        lockedLedger("600.00").setSourceType(source);

        assertThrows(ServiceException.class, () -> service.revise(request()));

        verifyNoInteractions(revisionMapper, projectStatsService);
        verify(ledgerMapper, never()).updateById(any(ProjectCostLedgerDO.class));
    }

    @Test void auditFailureDoesNotReportSuccessOrRefresh() {
        lockedLedger("600.00");
        when(revisionMapper.insert(any(ProjectCostRevisionDO.class))).thenReturn(0);

        assertThrows(ServiceException.class, () -> service.revise(request()));

        verify(ledgerMapper, never()).updateById(any(ProjectCostLedgerDO.class));
        verifyNoInteractions(projectStatsService);
    }

    @Test void refreshFailureReturnsChineseBusinessError() {
        lockedLedger("600.00");
        when(revisionMapper.insert(any(ProjectCostRevisionDO.class))).thenReturn(1);
        when(ledgerMapper.updateById(any(ProjectCostLedgerDO.class))).thenReturn(1);
        doThrow(new IllegalStateException("internal storage exception"))
                .when(projectStatsService).recalculateProjectCost(20L);

        ServiceException error = assertThrows(ServiceException.class, () -> service.revise(request()));

        assertTrue(error.getMessage().startsWith("成本修订失败："));
        assertFalse(error.getMessage().contains("internal storage"));
    }

    private ProjectCostLedgerDO lockedLedger(String amount) {
        when(projectMapper.selectByIdForUpdate(20L)).thenReturn(ProjectBaseDO.builder().id(20L).build());
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder().id(10L).projectId(20L)
                .sourceType("monthly_manufacturing_allocation").sourceId(30L)
                .costType("manufacturing").amount(new BigDecimal(amount)).reverseFlag(false).build();
        ledger.setTenantId(1L);
        when(ledgerMapper.selectByIdForUpdate(10L)).thenReturn(ledger);
        return ledger;
    }

    private ProjectCostRevisionReqDTO request() {
        return ProjectCostRevisionReqDTO.builder().projectId(20L).ledgerId(10L)
                .revisionKey("source-revision:1").expectedAmount(new BigDecimal("600.00"))
                .amount(new BigDecimal("720.00")).reason("来源费用更正").build();
    }

    private ProjectCostRevisionDO history() {
        ProjectCostRevisionDO history = ProjectCostRevisionDO.builder().ledgerId(10L)
                .revisionKey("source-revision:1").beforeAmount(new BigDecimal("600.00"))
                .afterAmount(new BigDecimal("720.00")).reason("来源费用更正").build();
        history.setTenantId(1L);
        return history;
    }
}
