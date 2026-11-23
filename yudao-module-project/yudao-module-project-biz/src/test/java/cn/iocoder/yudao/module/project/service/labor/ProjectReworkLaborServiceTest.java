package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkCostRevisionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectReworkLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostRevisionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectReworkLaborMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostReqDTO;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectReworkLaborServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectReworkLaborService service;
    @Mock private ProjectReworkRecordMapper reworkMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectReworkLaborMapper laborMapper;
    @Mock private ProjectCostLedgerMapper ledgerMapper;
    @Mock private ProjectCostRevisionMapper revisionMapper;
    @Mock private AdminUserApi adminUserApi;
    @Mock private ProjectCostLedgerPostingService postingService;
    @Mock private ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @Mock private ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @Mock private ProjectOperationLogService operationLogService;

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void revisedLaborPagePreservesCurrentGrossAndReadsEffectiveLedger() {
        TenantContextHolder.setTenantId(1L);
        LocalDate originalDate = LocalDate.now();
        LocalDate currentDate = originalDate.plusMonths(1);
        ProjectReworkRecordDO record = ProjectReworkRecordDO.builder().id(10L).projectId(20L).build();
        record.setTenantId(1L);
        ProjectReworkLaborDO fact = ProjectReworkLaborDO.builder().id(15L).projectId(20L).reworkId(10L)
                .amount(new BigDecimal("113")).taxRate(new BigDecimal("13")).netAmount(new BigDecimal("100"))
                .feeDate(originalDate).operatorUserId(2L).build();
        fact.setTenantId(1L);
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder().id(30L).projectId(20L).sourceDocumentId(10L)
                .amount(new BigDecimal("221.23893805")).occurDate(currentDate).costType("labor").build();
        ledger.setTenantId(1L);
        ProjectCostRevisionDO latest = ProjectCostRevisionDO.builder().id(40L).ledgerId(30L)
                .afterOriginalAmount(new BigDecimal("250")).afterTaxRate(new BigDecimal("13"))
                .afterNetAmount(ledger.getAmount()).afterAmount(ledger.getAmount()).afterOccurDate(currentDate).build();
        ProjectReworkLaborPageReqVO request = new ProjectReworkLaborPageReqVO();
        request.setId(10L);
        when(reworkMapper.selectById(10L)).thenReturn(record);
        when(laborMapper.selectPage(request)).thenReturn(new PageResult<>(Collections.singletonList(fact), 1L));
        when(adminUserApi.getUserMap(Collections.singleton(2L))).thenReturn(Collections.emptyMap());
        when(ledgerMapper.selectBySource("rework_labor", 15L)).thenReturn(ledger);
        when(revisionMapper.selectLatestByLedgerId(30L)).thenReturn(latest);

        ProjectReworkLaborRespVO result = service.getPage(request).getList().get(0);

        assertEquals(ledger.getAmount(), result.getCostAmount());
        assertEquals(latest.getAfterOriginalAmount(), result.getOriginalCostAmount());
        assertEquals(latest.getAfterTaxRate(), result.getTaxRate());
        assertEquals(latest.getAfterNetAmount(), result.getNetCostAmount());
        assertEquals(currentDate, result.getFeeDate());
    }

    @Test
    void rejectsFractionalCentsOnRawCreateAndRevisionBeforeWriting() {
        BigDecimal gross = new BigDecimal("113.001");
        ProjectReworkLaborCreateReqVO create = new ProjectReworkLaborCreateReqVO();
        create.setCostAmount(gross);
        ProjectReworkCostRevisionReqVO revise = new ProjectReworkCostRevisionReqVO();
        revise.setCostAmount(gross);
        revise.setExpectedAmount(new BigDecimal("100.12345678"));

        assertTrue(assertThrows(ServiceException.class, () -> service.createLabor(10L, 2L, create))
                .getMessage().contains("2位小数"));
        assertTrue(assertThrows(ServiceException.class, () -> service.reviseLabor(15L, 2L, revise))
                .getMessage().contains("2位小数"));
        verifyNoInteractions(laborMapper, postingService);
    }

    @Test
    void createPersistsGrossAndPostsNetOnceWithTaxRateInRetryIdentity() {
        TenantContextHolder.setTenantId(1L);
        LocalDate date = LocalDate.now();
        ProjectReworkRecordDO record = ProjectReworkRecordDO.builder().id(10L).projectId(20L)
                .status("pending_rectification").build();
        record.setTenantId(1L);
        when(reworkMapper.selectById(10L)).thenReturn(record);
        when(reworkMapper.selectByIdForUpdate(10L)).thenReturn(record);
        ProjectBaseDO project = ProjectBaseDO.builder().id(20L).build();
        when(projectMapper.selectById(20L)).thenReturn(project);
        when(projectMapper.selectByIdForUpdate(20L)).thenReturn(project);
        when(laborMapper.insert(any(ProjectReworkLaborDO.class))).thenAnswer(call -> {
            ProjectReworkLaborDO fact = call.getArgument(0);
            fact.setId(15L);
            return 1;
        });
        ProjectReworkLaborDO stored = ProjectReworkLaborDO.builder().id(15L).projectId(20L).reworkId(10L)
                .amount(new BigDecimal("113")).taxRate(new BigDecimal("13")).netAmount(new BigDecimal("100.00000000"))
                .feeDate(date).operatorUserId(2L).requestId("labor-1").build();
        stored.setTenantId(1L);
        when(laborMapper.selectByReworkForUpdate(10L)).thenReturn(new ArrayList<>(Collections.singletonList(stored)));
        when(laborMapper.selectByRequestForUpdate(10L, 2L, "labor-1")).thenReturn(null, stored);
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder().id(30L).projectId(20L).sourceDocumentId(10L)
                .amount(new BigDecimal("100.00000000")).occurDate(date).costType("labor").build();
        ledger.setTenantId(1L);
        when(ledgerMapper.selectBySourceForUpdate("rework_labor", 15L)).thenReturn(ledger);
        when(postingService.post(any())).thenReturn(30L);
        when(reworkMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        when(operationLogService.createOperationLog(any())).thenReturn(40L);

        ProjectReworkLaborCreateReqVO request = new ProjectReworkLaborCreateReqVO();
        request.setCostAmount(new BigDecimal("113"));
        request.setTaxRate(new BigDecimal("13"));
        request.setFeeDate(date);
        request.setRequestId("labor-1");
        assertEquals(15L, service.createLabor(10L, 2L, request));
        assertEquals(15L, service.createLabor(10L, 2L, request));
        request.setTaxRate(BigDecimal.ZERO);
        assertThrows(ServiceException.class, () -> service.createLabor(10L, 2L, request));

        ArgumentCaptor<ProjectReworkLaborDO> fact = ArgumentCaptor.forClass(ProjectReworkLaborDO.class);
        verify(laborMapper).insert(fact.capture());
        assertEquals(new BigDecimal("113"), fact.getValue().getAmount());
        assertEquals(new BigDecimal("13"), fact.getValue().getTaxRate());
        assertEquals(ledger.getAmount(), fact.getValue().getNetAmount());
        ArgumentCaptor<ProjectCostLedgerPostReqDTO> post = ArgumentCaptor.forClass(ProjectCostLedgerPostReqDTO.class);
        verify(postingService).post(post.capture());
        assertEquals(ledger.getAmount(), post.getValue().getAmount());
        ArgumentCaptor<ProjectReworkRecordDO> updated = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        verify(reworkMapper).updateById(updated.capture());
        assertEquals(0, ledger.getAmount().compareTo(updated.getValue().getCostAmount()));
    }
}
