package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectRepairLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectReworkLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostRevisionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.labor.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 服务边界单测；Mapper均mock，租户与数据范围的SQL效果另由真实MySQL证明。 */
@ExtendWith(MockitoExtension.class)
class ProjectMonthlyLaborBasisServiceTest {
    private static final long TENANT = 994301L, PROJECT = 4301L;
    private static final YearMonth MONTH = YearMonth.of(2026, 8);
    @InjectMocks private ProjectMonthlyLaborBasisService service;
    @Mock private ProjectCostLedgerMapper ledgerMapper;
    @Mock private ProjectCostRevisionMapper revisionMapper;
    @Mock private ProjectProcessLaborMapper processLaborMapper;
    @Mock private ProjectRepairLaborMapper repairLaborMapper;
    @Mock private ProjectReworkLaborMapper reworkLaborMapper;
    @Mock private ProjectReworkRecordMapper reworkMapper;
    @Mock private ProjectBaseMapper projectMapper;

    @BeforeEach void setup() { TenantContextHolder.setTenantId(TENANT); }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void emptyLedgerHasNoEligibleBasis() {
        assertTrue(service.getMonthlyLaborBasis(MONTH).isEmpty());
        verifyNoInteractions(projectMapper, processLaborMapper, repairLaborMapper, reworkLaborMapper, reworkMapper);
    }
    @Test void missingMonthAndTenantFailAtChineseBusinessNode() {
        failure(() -> service.getMonthlyLaborBasis(null));
        TenantContextHolder.clear();
        failure(() -> service.getMonthlyLaborBasis(MONTH));
        verifyNoInteractions(ledgerMapper);
    }
    @Test void databaseFailureIsNotEmptySuccessOrRawException() {
        when(ledgerMapper.selectMonthlyDirectLabor(any(), any())).thenThrow(new IllegalStateException("SQL password internal"));
        ServiceException failure = failure(() -> service.getMonthlyLaborBasis(MONTH));
        assertFalse(failure.getMessage().contains("SQL"));
        assertFalse(failure.getMessage().contains("password"));
    }
    @Test void manufacturingUsesActualDateAndGroupsInitialAndAdditionalOnce() {
        ProjectCostLedgerDO first = ledger(1, "process_initial_labor", "300.00000001");
        ProjectCostLedgerDO extra = ledger(2, "process_dispatch_labor", "100");
        candidates(first, extra);
        ProjectProcessLaborDO initial = processFact(first, "initial");
        initial.setAmount(new BigDecimal("339"));
        initial.setNetAmount(first.getAmount());
        ProjectProcessLaborDO additional = processFact(extra, "additional");
        additional.setFeeDate(LocalDate.of(2026, 12, 1));
        when(processLaborMapper.selectBatchIds(anyCollection())).thenReturn(Arrays.asList(initial, additional));
        assertBasis("400.00000001");
        verify(ledgerMapper).selectMonthlyDirectLabor(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 1));
    }
    @Test void unpostedOrMismatchedManufacturingFactsFailInsteadOfGuessing() {
        ProjectCostLedgerDO row = ledger(1, "process_initial_labor", "300"); candidates(row);
        ProjectProcessLaborDO fact = processFact(row, "initial"); fact.setLedgerId(null);
        when(processLaborMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(fact));
        failure(() -> service.getMonthlyLaborBasis(MONTH));
        fact.setLedgerId(row.getId()); fact.setOccurDate(MONTH.plusMonths(1).atDay(1));
        failure(() -> service.getMonthlyLaborBasis(MONTH));
        fact.setOccurDate(row.getOccurDate()); fact.setKind("additional");
        failure(() -> service.getMonthlyLaborBasis(MONTH));
    }
    @Test void repairUsesItsSavedDateAndAmount() {
        ProjectCostLedgerDO row = ledger(1, "repair_labor", "50"); row.setSourceDocumentId(row.getSourceId()); candidates(row);
        ProjectRepairLaborDO fact = ProjectRepairLaborDO.builder().id(row.getSourceId()).projectId(PROJECT)
                .amount(row.getAmount()).feeDate(row.getOccurDate()).build(); fact.setTenantId(TENANT);
        when(repairLaborMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(fact));
        assertBasis("50");
        fact.setFeeDate(MONTH.plusMonths(1).atDay(1)); failure(() -> service.getMonthlyLaborBasis(MONTH));
    }
    @Test void unrevisedReworkUsesNetEvenWhenItIsZero() {
        ProjectCostLedgerDO row = ledger(1, "rework_labor", "0");
        candidates(row);
        ProjectReworkLaborDO fact = ProjectReworkLaborDO.builder().id(row.getSourceId()).projectId(PROJECT)
                .reworkId(row.getSourceDocumentId()).amount(new BigDecimal("100"))
                .netAmount(new BigDecimal("0.00000000")).feeDate(row.getOccurDate()).build();
        fact.setTenantId(TENANT);
        when(reworkLaborMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(fact));
        assertTrue(service.getMonthlyLaborBasis(MONTH).isEmpty());
        row.setAmount(new BigDecimal("100"));
        failure(() -> service.getMonthlyLaborBasis(MONTH));
    }
    @Test void reworkUsesCurrentLedgerWithoutSummingOriginalFactOrRevisionHistory() {
        ProjectCostLedgerDO row = ledger(1, "rework_labor", "120"); candidates(row);
        ProjectReworkLaborDO fact = ProjectReworkLaborDO.builder().id(row.getSourceId()).projectId(PROJECT)
                .reworkId(row.getSourceDocumentId()).amount(new BigDecimal("100"))
                .feeDate(MONTH.minusMonths(1).atDay(1)).build(); fact.setTenantId(TENANT);
        when(reworkLaborMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(fact));
        ProjectCostRevisionDO revision = ProjectCostRevisionDO.builder().ledgerId(row.getId())
                .afterOriginalAmount(new BigDecimal("135.60")).afterTaxRate(new BigDecimal("13"))
                .afterNetAmount(new BigDecimal("120")).afterAmount(new BigDecimal("120"))
                .afterOccurDate(row.getOccurDate()).build();
        revision.setTenantId(TENANT);
        when(revisionMapper.selectLatestByLedgerIds(Collections.singleton(row.getId()))).thenReturn(Collections.singletonList(revision));
        assertBasis("120");
        revision.setAfterNetAmount(new BigDecimal("121"));
        failure(() -> service.getMonthlyLaborBasis(MONTH));
        revision.setAfterNetAmount(new BigDecimal("120"));
        fact.setReworkId(999L); failure(() -> service.getMonthlyLaborBasis(MONTH));
    }
    @Test void validLegacySingleCostIsIncludedWithoutInventingHistoricalDates() {
        ProjectCostLedgerDO row = ledger(1, "rework_record", "70"); row.setSourceDocumentId(null); candidates(row);
        ProjectReworkRecordDO fact = ProjectReworkRecordDO.builder().id(row.getSourceId()).projectId(PROJECT)
                .costAmount(row.getAmount()).feeDate(row.getOccurDate()).status("voided").build(); fact.setTenantId(TENANT);
        when(reworkMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(fact));
        assertBasis("70");
        fact.setCostAmount(new BigDecimal("71")); failure(() -> service.getMonthlyLaborBasis(MONTH));
        fact.setCostAmount(row.getAmount()); fact.setFeeDate(null);
        assertTrue(service.getMonthlyLaborBasis(MONTH).isEmpty(), "无合法日期旧单笔不得拿流水日期猜分摊月份");
        assertNull(fact.getFeeDate());
    }
    @Test void missingOrForeignFactsAndDuplicateSourcesFailLoudly() {
        ProjectCostLedgerDO row = ledger(1, "process_initial_labor", "300"); candidates(row);
        failure(() -> service.getMonthlyLaborBasis(MONTH));
        ProjectProcessLaborDO fact = processFact(row, "initial"); fact.setTenantId(TENANT + 1);
        when(processLaborMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(fact));
        failure(() -> service.getMonthlyLaborBasis(MONTH));
        fact.setTenantId(TENANT); fact.setProjectId(PROJECT + 1); failure(() -> service.getMonthlyLaborBasis(MONTH));
        fact.setProjectId(PROJECT); candidates(row, row); failure(() -> service.getMonthlyLaborBasis(MONTH));
    }
    @Test void zeroDoesNotBecomeEligibleAndInvalidEffectiveAmountsAreRejected() {
        ProjectCostLedgerDO row = ledger(1, "process_initial_labor", "0"); candidates(row);
        ProjectProcessLaborDO fact = processFact(row, "initial");
        when(processLaborMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(fact));
        assertTrue(service.getMonthlyLaborBasis(MONTH).isEmpty());
        for (BigDecimal amount : Arrays.asList(null, new BigDecimal("-1"), new BigDecimal("0.000000001"))) {
            row.setAmount(amount); failure(() -> service.getMonthlyLaborBasis(MONTH));
        }
    }

    private void candidates(ProjectCostLedgerDO... rows) {
        when(ledgerMapper.selectMonthlyDirectLabor(any(), any())).thenReturn(Arrays.asList(rows));
        ProjectBaseDO project = ProjectBaseDO.builder().id(PROJECT).projectCode("PH2-043").totalCostAmount(new BigDecimal("9999")).build();
        project.setTenantId(TENANT);
        lenient().when(projectMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(project));
    }
    private ProjectCostLedgerDO ledger(long id, String source, String amount) {
        ProjectCostLedgerDO row = ProjectCostLedgerDO.builder().id(id).projectId(PROJECT).sourceType(source)
                .sourceId(id + 10).sourceDocumentId(100L).costType("labor").amount(new BigDecimal(amount))
                .occurDate(MONTH.atDay(15)).reverseFlag(false).build(); row.setTenantId(TENANT); return row;
    }
    private ProjectProcessLaborDO processFact(ProjectCostLedgerDO row, String kind) {
        ProjectProcessLaborDO fact = ProjectProcessLaborDO.builder().id(row.getSourceId()).projectId(PROJECT)
                .processTaskId(row.getSourceDocumentId()).kind(kind).amount(row.getAmount())
                .ledgerId(row.getId()).occurDate(row.getOccurDate()).build(); fact.setTenantId(TENANT); return fact;
    }
    private void assertBasis(String amount) {
        List<ProjectMonthlyExpenseAllocationCalculator.ProjectBasis> result = service.getMonthlyLaborBasis(MONTH);
        assertEquals(1, result.size()); assertEquals(PROJECT, result.get(0).getProjectId());
        assertEquals("PH2-043", result.get(0).getProjectCode());
        assertEquals(0, new BigDecimal(amount).compareTo(result.get(0).getBasis()));
    }
    private ServiceException failure(Runnable action) {
        ServiceException failure = assertThrows(ServiceException.class, action::run);
        assertTrue(failure.getMessage().startsWith("月度直接人工基数查询失败：")); return failure;
    }
}
