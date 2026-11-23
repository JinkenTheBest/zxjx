package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseConfirmReqVO;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseUpdateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseCommandDO;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseGroupDO;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseCommandMapper;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseGroupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseMapper;
import cn.iocoder.yudao.module.project.service.companycost.ProjectMonthlyExpenseCompanyCostService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectMonthlyExpenseServiceTest {
    private final ProjectMonthlyExpenseService service = new ProjectMonthlyExpenseService();
    private final ProjectMonthlyExpenseMapper expenses = mock(ProjectMonthlyExpenseMapper.class);
    private final ProjectMonthlyExpenseGroupMapper groups = mock(ProjectMonthlyExpenseGroupMapper.class);
    private final ProjectMonthlyExpenseCommandMapper commands = mock(ProjectMonthlyExpenseCommandMapper.class);
    private final ProjectMonthlyExpenseAllocationService allocation = mock(ProjectMonthlyExpenseAllocationService.class);
    private final ProjectMonthlyExpenseLockService.LockedScope scope = mock(ProjectMonthlyExpenseLockService.LockedScope.class);
    private final ProjectMonthlyExpenseDO record = record("1", "0.88495575", "pending");
    private final ProjectMonthlyExpenseGroupDO group = new ProjectMonthlyExpenseGroupDO();

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        group.setId(31L);
        group.setTenantId(1L);
        group.setExpenseMonth("2026-11");
        group.setExpenseType("manufacturing");
        group.setVersion(3L);
        group.setConfirmedTotalAmount(BigDecimal.ZERO);
        group.setTotalBasis(BigDecimal.ZERO);
        group.setCompanyAmount(BigDecimal.ZERO);
        group.setProjectAmount(BigDecimal.ZERO);
        record.setId(21L);
        record.setTaxRate(new BigDecimal("13"));
        ProjectMonthlyExpenseLockService locks = mock(ProjectMonthlyExpenseLockService.class);
        ProjectOperationLogService logs = mock(ProjectOperationLogService.class);
        when(locks.lockForMonths(anyList(), anyList())).thenReturn(scope);
        when(logs.createOperationLog(any())).thenReturn(1L);
        when(expenses.selectById(21L)).thenReturn(record);
        when(expenses.selectCurrent(21L)).thenReturn(record);
        when(expenses.updateById(any(ProjectMonthlyExpenseDO.class))).thenReturn(1);
        when(groups.selectById(31L)).thenReturn(group);
        when(commands.insert(any(ProjectMonthlyExpenseCommandDO.class))).thenAnswer(invocation -> {
            invocation.<ProjectMonthlyExpenseCommandDO>getArgument(0).setId(61L);
            return 1;
        });
        ReflectionTestUtils.setField(service, "expenseMapper", expenses);
        ReflectionTestUtils.setField(service, "groupMapper", groups);
        ReflectionTestUtils.setField(service, "commandMapper", commands);
        ReflectionTestUtils.setField(service, "lockService", locks);
        ReflectionTestUtils.setField(service, "allocationService", allocation);
        ReflectionTestUtils.setField(service, "resultService", mock(ProjectMonthlyExpenseResultService.class));
        ReflectionTestUtils.setField(service, "operationLogService", logs);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void rejectsChangingSavedRateToZeroWithoutWriting() {
        ProjectMonthlyExpenseUpdateReqVO request = update();
        request.setTaxRate(BigDecimal.ZERO);
        ServiceException failure = assertThrows(ServiceException.class, () -> service.update(request, 1L, 2L));
        assertTrue(failure.getMessage().contains("税率"));
        verify(expenses, never()).updateById(any(ProjectMonthlyExpenseDO.class));
        verifyNoInteractions(allocation);
    }

    @Test
    void oldUpdateRequestKeepsRateAndRecalculatesFromGross() {
        service.update(update(), 1L, 2L);
        assertEquals(new BigDecimal("113.00"), record.getTotalAmount());
        assertEquals(0, new BigDecimal("13").compareTo(record.getTaxRate()));
        assertEquals(new BigDecimal("100.00000000"), record.getNetTotalAmount());
        verify(expenses).updateById(record);
        verifyNoInteractions(allocation);
    }

    @Test
    void confirmationRequiresCurrentTaxAndAllocationVersionWhenSent() {
        ProjectMonthlyExpenseConfirmReqVO request = new ProjectMonthlyExpenseConfirmReqVO();
        request.setId(21L);
        request.setRequestId("confirm");
        request.setExpectedTotalAmount(BigDecimal.ONE);
        request.setExpectedTaxRate(BigDecimal.ZERO);
        request.setExpectedAllocationVersion("3");
        assertTrue(assertThrows(ServiceException.class, () -> service.confirm(request, 1L, 2L))
                .getMessage().contains("税率已变化"));
        request.setExpectedTaxRate(new BigDecimal("13.000"));
        request.setExpectedAllocationVersion("2");
        assertTrue(assertThrows(ServiceException.class, () -> service.confirm(request, 1L, 2L))
                .getMessage().contains("版本已变化"));
        verify(expenses, never()).updateById(any(ProjectMonthlyExpenseDO.class));
        verifyNoInteractions(allocation);
    }

    @Test
    void allocationSumsConfirmedEffectiveAmountsAndTransfersExactCompanyCost() {
        ProjectMonthlyExpenseAllocationService realAllocation = new ProjectMonthlyExpenseAllocationService();
        ProjectMonthlyLaborBasisService basis = mock(ProjectMonthlyLaborBasisService.class);
        ProjectMonthlyExpenseCompanyCostService company = mock(ProjectMonthlyExpenseCompanyCostService.class);
        ProjectMonthlyExpenseAllocationMapper rows = mock(ProjectMonthlyExpenseAllocationMapper.class);
        ReflectionTestUtils.setField(realAllocation, "expenseMapper", expenses);
        ReflectionTestUtils.setField(realAllocation, "groupMapper", groups);
        ReflectionTestUtils.setField(realAllocation, "basisService", basis);
        ReflectionTestUtils.setField(realAllocation, "allocationMapper", rows);
        ReflectionTestUtils.setField(realAllocation, "companyService", company);
        ReflectionTestUtils.setField(realAllocation, "calculator", new ProjectMonthlyExpenseAllocationCalculator());
        when(expenses.selectByGroupId(31L)).thenReturn(Arrays.asList(
                record("1", "0.88495575", "confirmed"), record("1", "0.94339623", "confirmed"),
                record("1", null, "confirmed"), record("1", "0.88495575", "pending")));
        when(basis.getMonthlyLaborBasis(YearMonth.of(2026, 11))).thenReturn(Collections.emptyList());
        when(rows.selectByGroupId(31L)).thenReturn(Collections.emptyList());
        when(groups.updateAllocationResult(group)).thenReturn(1);

        realAllocation.apply(group, scope, 1L, false);

        BigDecimal total = new BigDecimal("2.82835198");
        assertEquals(total, group.getConfirmedTotalAmount());
        assertEquals(total, group.getCompanyAmount());
        assertEquals(4L, group.getVersion());
        verify(company).sync(31L, "2026-11", "manufacturing", total, 1L);
    }

    private static ProjectMonthlyExpenseUpdateReqVO update() {
        ProjectMonthlyExpenseUpdateReqVO request = new ProjectMonthlyExpenseUpdateReqVO();
        request.setId(21L);
        request.setExpectedTotalAmount(BigDecimal.ONE);
        request.setTotalAmount(new BigDecimal("113"));
        request.setRequestId("update");
        return request;
    }

    private static ProjectMonthlyExpenseDO record(String gross, String net, String status) {
        ProjectMonthlyExpenseDO value = new ProjectMonthlyExpenseDO();
        value.setGroupId(31L);
        value.setTenantId(1L);
        value.setExpenseMonth("2026-11");
        value.setExpenseType("manufacturing");
        value.setStatus(status);
        value.setTotalAmount(new BigDecimal(gross));
        value.setNetTotalAmount(net == null ? null : new BigDecimal(net));
        return value;
    }
}
