package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseDetailRespVO;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseDetailRespVO.Preview;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.finance.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationCalculator.ProjectBasis;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 预览使用真实计算器，只替换查询依赖；不代表真实HTTP或数据库联调。 */
class ProjectMonthlyExpensePreviewTest {
    private ProjectMonthlyExpensePreviewService service;
    private ProjectMonthlyLaborBasisService basis;
    private ProjectBaseMapper projects;
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        service=new ProjectMonthlyExpensePreviewService();
        basis=mock(ProjectMonthlyLaborBasisService.class);projects=mock(ProjectBaseMapper.class);
        ReflectionTestUtils.setField(service,"basisService",basis);
        ReflectionTestUtils.setField(service,"projectMapper",projects);
        ReflectionTestUtils.setField(service,"calculator",new ProjectMonthlyExpenseAllocationCalculator());
    }
    @AfterEach void clear(){TenantContextHolder.clear();}

    @Test void pendingSixHundredShowsTwoProjectsBeforeAnyConfirmation() {
        twoProjects("100","200");
        ProjectMonthlyExpenseDO record=record("600");ProjectMonthlyExpenseGroupDO group=group("0");
        Preview value=service.get(record,group);
        assertEquals("600.00",value.getRecordAmount());assertEquals("0.00",value.getConfirmedAmount());
        assertEquals("600.00",value.getTotalAmount());assertEquals("300",value.getTotalBasis());
        assertEquals("项目一",value.getAllocations().get(0).getProjectName());
        assertEquals("200.00",value.getAllocations().get(0).getAmount());
        assertEquals("400.00",value.getAllocations().get(1).getAmount());
        assertEquals("pending",record.getStatus());assertEquals(BigDecimal.ZERO,group.getConfirmedTotalAmount());
        verify(basis).getMonthlyLaborBasis(YearMonth.of(2026,11));verify(projects).selectBatchIds(Arrays.asList(11L,12L));
        verifyNoMoreInteractions(basis,projects);
    }
    @Test void previewAddsOnlyThisRecordToConfirmedMonthlyTotalAndKeepsTailRule() {
        twoProjects("1","1");
        Preview value=service.get(record("0.01"),group("0.02000001"));
        assertEquals("0.03000001",value.getTotalAmount());assertEquals("0.015",value.getAllocations().get(0).getAmount());
        assertEquals("-0.00000001",value.getAllocations().get(0).getTailAdjustment());
        assertEquals("0.01500001",value.getAllocations().get(1).getAmount());
        assertEquals("0.03000001",value.getProjectAmount());assertEquals("0.00",value.getCompanyAmount());
    }
    @Test void pendingPreviewAddsExactEffectiveAmountToMonthlyGroup() {
        twoProjects("1.00000001","1.00000001");
        ProjectMonthlyExpenseDO record=record("1");
        record.setTaxRate(new BigDecimal("13"));
        record.setNetTotalAmount(new BigDecimal("0.88495575"));
        Preview value=service.get(record,group("1.76991150"));
        assertEquals("0.88495575",value.getRecordAmount());
        assertEquals("2.65486725",value.getTotalAmount());
        assertEquals("1.32743362",value.getAllocations().get(0).getAmount());
        assertEquals("-0.00000001",value.getAllocations().get(0).getTailAdjustment());
        assertEquals("1.32743363",value.getAllocations().get(1).getAmount());
    }
    @Test void noBasisShowsCompanyDestinationWithoutInventingProject() {
        when(basis.getMonthlyLaborBasis(any())).thenReturn(Collections.emptyList());
        Preview value=service.get(record("600"),group("200"));
        assertEquals("800.00",value.getTotalAmount());assertEquals("800.00",value.getCompanyAmount());
        assertEquals("0.00",value.getProjectAmount());assertTrue(value.getAllocations().isEmpty());
        verifyNoInteractions(projects);
    }
    @Test void monthlyTotalCanExceedOneRecordLimitWhenSplitAcrossProjects() {
        twoProjects("1","1");
        Preview value=service.get(record("9999999999999999.99"),group("9999999999999999.99"));
        assertEquals("19999999999999999.98",value.getTotalAmount());
        assertEquals("9999999999999999.99",value.getAllocations().get(0).getAmount());
        assertEquals("9999999999999999.99",value.getAllocations().get(1).getAmount());
    }
    @Test void confirmedRecordDoesNotGetAddedAgain() {
        ProjectMonthlyExpenseDO record=record("600");record.setStatus("confirmed");
        assertNull(service.get(record,group("600")));verifyNoInteractions(basis,projects);
    }
    @Test void wrongTenantOrMissingProjectCannotAppearAsSuccessfulPreview() {
        ProjectMonthlyExpenseDO record=record("600");record.setTenantId(2L);
        assertThrows(ServiceException.class,()->service.get(record,group("0")));verifyNoInteractions(basis,projects);
        record.setTenantId(1L);twoProjects("100","200");
        when(projects.selectBatchIds(anyCollection())).thenReturn(Collections.emptyList());
        assertThrows(ServiceException.class,()->service.get(record,group("0")));
        ProjectBaseDO foreign=project(11L,"项目一");foreign.setTenantId(2L);
        when(projects.selectBatchIds(anyCollection())).thenReturn(Arrays.asList(foreign,project(12L,"项目二")));
        assertThrows(ServiceException.class,()->service.get(record,group("0")));
    }
    @Test void getDetailReturnsPreviewAlongsideNullEffectiveAllocation() {
        twoProjects("100","200");
        ProjectMonthlyExpenseQueryService query=query(record("600"),group("0"));
        ProjectMonthlyExpenseDetailRespVO detail=query.get(21L);
        assertNull(detail.getMonthly());assertNotNull(detail.getPreview());
        assertEquals("600.00",detail.getRecord().getTotalAmount());
        assertEquals("400.00",detail.getPreview().getAllocations().get(1).getAmount());
    }
    @Test void queryFailureIsExplicitInsteadOfEmptySuccessfulAllocation() {
        when(basis.getMonthlyLaborBasis(any())).thenThrow(new IllegalStateException("基数查询异常"));
        ProjectMonthlyExpenseQueryService query=query(record("600"),group("0"));
        ServiceException failure=assertThrows(ServiceException.class,()->query.get(21L));
        assertTrue(failure.getMessage().startsWith("月度费用详情查询失败"));verifyNoInteractions(projects);
    }
    private ProjectMonthlyExpenseQueryService query(ProjectMonthlyExpenseDO record,ProjectMonthlyExpenseGroupDO group) {
        ProjectMonthlyExpenseQueryService query=new ProjectMonthlyExpenseQueryService();
        ProjectMonthlyExpenseMapper expenses=mock(ProjectMonthlyExpenseMapper.class);
        ProjectMonthlyExpenseGroupMapper groups=mock(ProjectMonthlyExpenseGroupMapper.class);
        AdminUserApi users=mock(AdminUserApi.class);
        when(expenses.selectById(21L)).thenReturn(record);when(groups.selectById(31L)).thenReturn(group);
        when(users.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        ReflectionTestUtils.setField(query,"expenseMapper",expenses);ReflectionTestUtils.setField(query,"groupMapper",groups);
        ReflectionTestUtils.setField(query,"userApi",users);ReflectionTestUtils.setField(query,"previewService",service);
        ReflectionTestUtils.setField(query,"resultService",new ProjectMonthlyExpenseResultService());return query;
    }
    private void twoProjects(String a,String b) {
        when(basis.getMonthlyLaborBasis(any())).thenReturn(Arrays.asList(new ProjectBasis(11L,"P11",new BigDecimal(a)),new ProjectBasis(12L,"P12",new BigDecimal(b))));
        when(projects.selectBatchIds(anyCollection())).thenReturn(Arrays.asList(project(11L,"项目一"),project(12L,"项目二")));
    }
    private ProjectBaseDO project(Long id,String name) {
        ProjectBaseDO value=new ProjectBaseDO();value.setId(id);value.setTenantId(1L);value.setProjectCode("P"+id);value.setProjectName(name);return value;
    }
    private ProjectMonthlyExpenseDO record(String amount) {
        ProjectMonthlyExpenseDO value=new ProjectMonthlyExpenseDO();value.setId(21L);value.setGroupId(31L);value.setTenantId(1L);
        value.setExpenseMonth("2026-11");value.setExpenseType("manufacturing");value.setStatus("pending");
        value.setTotalAmount(new BigDecimal(amount));value.setOperatorUserId(1L);return value;
    }
    private ProjectMonthlyExpenseGroupDO group(String confirmed) {
        ProjectMonthlyExpenseGroupDO value=new ProjectMonthlyExpenseGroupDO();value.setId(31L);value.setTenantId(1L);
        value.setExpenseMonth("2026-11");value.setExpenseType("manufacturing");value.setConfirmedTotalAmount(new BigDecimal(confirmed));
        value.setVersion(new BigDecimal(confirmed).signum()==0?0L:1L);value.setTotalBasis(BigDecimal.ZERO);
        value.setProjectAmount(BigDecimal.ZERO);value.setCompanyAmount(new BigDecimal(confirmed));return value;
    }
}
