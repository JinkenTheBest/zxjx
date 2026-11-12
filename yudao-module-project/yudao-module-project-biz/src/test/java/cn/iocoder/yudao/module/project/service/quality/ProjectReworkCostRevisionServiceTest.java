package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkCostRevisionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.*;
import cn.iocoder.yudao.module.project.service.cost.*;
import org.junit.jupiter.api.*;
import org.mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectReworkCostRevisionServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectReworkCostRevisionService service;
    @Mock private ProjectReworkRecordMapper reworkMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectCostLedgerMapper ledgerMapper;
    @Mock private ProjectCostRevisionMapper revisionMapper;
    @Mock private ProjectCostRevisionService revisionService;
    @Mock private cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService operationLogService;
    @Mock private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @Mock private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void revisesOnlyExistingEffectiveLedgerAndReworkWithoutChangingState() {
        TenantContextHolder.setTenantId(1L);
        ProjectReworkRecordDO record = ProjectReworkRecordDO.builder().id(10L).projectId(20L)
                .status("pending_recheck").costAmount(new BigDecimal("200"))
                .feeDate(LocalDate.now()).build(); record.setTenantId(1L);
        when(reworkMapper.selectById(10L)).thenReturn(record);
        when(reworkMapper.selectByIdForUpdate(10L)).thenReturn(record);
        when(projectMapper.selectById(20L)).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(projectMapper.selectByIdForUpdate(20L)).thenReturn(ProjectBaseDO.builder().id(20L).build());
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder().id(30L).projectId(20L)
                .sourceType("rework_record").sourceId(10L).costType("labor")
                .amount(new BigDecimal("200")).occurDate(LocalDate.now()).reverseFlag(false).build();
        ledger.setTenantId(1L);
        when(ledgerMapper.selectBySource("rework_record", 10L)).thenReturn(ledger);
        when(ledgerMapper.selectBySourceForUpdate("rework_record", 10L)).thenReturn(ledger);
        when(revisionService.revise(any())).thenReturn(30L);
        when(operationLogService.createOperationLog(any())).thenReturn(40L);
        when(reworkMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        ProjectReworkCostRevisionReqVO req = new ProjectReworkCostRevisionReqVO();
        req.setCostAmount(new BigDecimal("250")); req.setExpectedAmount(new BigDecimal("200"));
        req.setFeeDate(LocalDate.now().plusDays(1)); req.setExpectedFeeDate(LocalDate.now());
        req.setRequestId("request-1"); req.setReason("核实工费");
        service.reviseCost(10L, 99L, req);
        ArgumentCaptor<ProjectCostRevisionReqDTO> revision = ArgumentCaptor.forClass(ProjectCostRevisionReqDTO.class);
        verify(revisionService).revise(revision.capture());
        assertEquals(30L, revision.getValue().getLedgerId());
        assertEquals(new BigDecimal("250"), revision.getValue().getAmount());
        assertEquals(req.getFeeDate(), revision.getValue().getOccurDate());
        ArgumentCaptor<ProjectReworkRecordDO> updated = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        verify(reworkMapper).updateById(updated.capture());
        assertEquals(new BigDecimal("250"), updated.getValue().getCostAmount());
        assertEquals(req.getFeeDate(), updated.getValue().getFeeDate());
        assertNull(updated.getValue().getStatus());
        verify(ledgerMapper, never()).insert(any(ProjectCostLedgerDO.class));
        InOrder locks = inOrder(projectMapper, reworkMapper, ledgerMapper, monthlyExpenseLockService);
        locks.verify(monthlyExpenseLockService).lockForMonths(
                argThat(months -> new java.util.HashSet<>(months).equals(new java.util.HashSet<>(java.util.Arrays.asList(
                        java.time.YearMonth.from(req.getExpectedFeeDate()), java.time.YearMonth.from(req.getFeeDate()))))),
                argThat(projectIds -> projectIds.size() == 1 && projectIds.contains(20L)));
        locks.verify(projectMapper).selectByIdForUpdate(20L);
        locks.verify(reworkMapper).selectByIdForUpdate(10L);
        locks.verify(ledgerMapper).selectBySourceForUpdate("rework_record", 10L);
    }
}
