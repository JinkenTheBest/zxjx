package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseDetailRespVO.MonthlyResult;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.*;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseAllocationMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

/** 结果语义单测；Mapper和姓名API为mock，真实租户SQL与事务另由MySQL IT证明。 */
@ExtendWith(MockitoExtension.class)
class ProjectMonthlyExpenseResultServiceTest {
    private static final long TENANT=994201L, GROUP=442L;
    @InjectMocks private ProjectMonthlyExpenseResultService service;
    @Mock private ProjectMonthlyExpenseAllocationMapper allocationMapper;
    @Mock private AdminUserApi userApi;
    @BeforeEach void setup(){TenantContextHolder.setTenantId(TENANT);}
    @AfterEach void clear(){TenantContextHolder.clear();}

    @Test void noConfirmedVersionReturnsNullWithoutInventingAllocation() {
        ProjectMonthlyExpenseGroupDO group=group("0","0","0","0");group.setVersion(0L);
        assertNull(service.get(group));verifyNoInteractions(allocationMapper,userApi);
    }
    @Test void currentDetailsUseSnapshotNamesAndHideExitedProjects() {
        ProjectMonthlyExpenseGroupDO group=group("30","300","30","0");
        ProjectMonthlyExpenseAllocationDO a=fact(1,"P001","100","0.3333333333333333333333333333333333","10","10","0","10");
        ProjectMonthlyExpenseAllocationDO b=fact(2,"P002","200","0.6666666666666666666666666666666667","20","20","0","20");
        ProjectMonthlyExpenseAllocationDO exited=fact(3,"P003","0","0","0","0","0","0");
        rows(exited,b,a);
        MonthlyResult result=service.get(group);
        assertEquals("30.00",result.getAllocatedTotal());assertEquals("300.00",result.getTotalBasis());
        assertEquals("1",result.getVersion());assertEquals("442",result.getGroupId());
        assertEquals(2,result.getAllocations().size());
        assertEquals("1",result.getAllocations().get(0).getProjectId());
        assertEquals("快照P001",result.getAllocations().get(0).getProjectName());
        assertEquals("10.00",result.getAllocations().get(0).getAmount());
        assertEquals("0.3333333333333333333333333333333333",result.getAllocations().get(0).getRatio());
        assertNull(result.getTailProjectId());verifyNoInteractions(userApi);
    }
    @Test void positiveBasisWithZeroExpenseStillAppearsInDetails() {
        rows(fact(1,"P001","100","1","0","0","0","0"));
        MonthlyResult result=service.get(group("0","100","0","0"));
        assertEquals(1,result.getAllocations().size());
        assertEquals("0.00",result.getAllocations().get(0).getAmount());
        assertEquals("100.00",result.getAllocations().get(0).getBasis());
    }
    @Test void noBasisRetainsFullCompanyAllocationAndExitedFactsStayHidden() {
        rows(fact(1,"P001","0","0","0","0","0","0"));
        MonthlyResult result=service.get(group("120","0","0","120"));
        assertEquals("120.00",result.getCompanyAmount());assertEquals("120.00",result.getAllocatedTotal());
        assertTrue(result.getAllocations().isEmpty());assertNull(result.getTailProjectCode());
    }
    @Test void multipleTailRowsRemainVisibleAndTailCodeComesFromSnapshot() {
        ProjectMonthlyExpenseGroupDO group=group("0.02","4","0.02","0");group.setTailProjectId(1L);
        rows(fact(1,"P001","1","0.25","0.005","0.01","-0.01","0"),
                fact(2,"P002","1","0.25","0.005","0.01","-0.01","0"),
                fact(3,"P003","1","0.25","0.005","0.01","0","0.01"),
                fact(4,"P004","1","0.25","0.005","0.01","0","0.01"));
        MonthlyResult result=service.get(group);
        assertEquals(4,result.getAllocations().size());assertEquals("1",result.getTailProjectId());
        assertEquals("P001",result.getTailProjectCode());assertEquals("-0.01",result.getAllocations().get(1).getTailAdjustment());
        assertEquals("0.02",result.getAllocatedTotal());
    }
    @Test void wrongTenantGroupVersionOrDuplicateProjectCannotBecomeCurrentDetails() {
        ProjectMonthlyExpenseGroupDO group=group("10","100","10","0");
        ProjectMonthlyExpenseAllocationDO row=fact(1,"P001","100","1","10","10","0","10");rows(row);
        row.setTenantId(TENANT+1);failure(group);row.setTenantId(TENANT);
        row.setGroupId(GROUP+1);failure(group);row.setGroupId(GROUP);
        row.setVersion(0L);failure(group);row.setVersion(1L);
        rows(row,row);failure(group);
    }
    @Test void invalidNumbersAndExitedNonzeroAmountAreRejected() {
        ProjectMonthlyExpenseGroupDO group=group("10","100","10","0");
        ProjectMonthlyExpenseAllocationDO row=fact(1,"P001","100","1","10","10","0","10");rows(row);
        row.setRatio("not-a-ratio");failure(group);row.setRatio("1.01");failure(group);row.setRatio("1");
        row.setAmount(new BigDecimal("-1"));failure(group);row.setAmount(new BigDecimal("10"));
        row.setTailAdjustment(new BigDecimal("0.01"));failure(group);row.setTailAdjustment(BigDecimal.ZERO);
        row.setBasis(BigDecimal.ZERO);failure(group);
    }
    @Test void groupTotalsAndTailReferenceMustMatchFacts() {
        ProjectMonthlyExpenseGroupDO group=group("10","100","10","0");
        rows(fact(1,"P001","100","1","10","10","0","10"));
        group.setTotalBasis(new BigDecimal("101"));failure(group);group.setTotalBasis(new BigDecimal("100"));
        group.setProjectAmount(new BigDecimal("9"));failure(group);group.setProjectAmount(new BigDecimal("10"));
        group.setCompanyAmount(BigDecimal.ONE);failure(group);group.setCompanyAmount(BigDecimal.ZERO);
        group.setTailProjectId(9L);failure(group);
    }
    @Test void automaticSnapshotKeepsMonthlyResultWithoutInventingRecordOrUser() {
        rows();Map<String,Object> snapshot=service.snapshot(null,group("25","0","0","25"));
        assertFalse(snapshot.containsKey("record"));assertTrue(snapshot.get("monthly") instanceof Map);
        Map<?,?> monthly=(Map<?,?>)snapshot.get("monthly");
        assertEquals("25.00",monthly.get("companyAmount"));assertEquals("1",monthly.get("version"));
        verifyNoInteractions(userApi);
    }
    @Test void recordSnapshotKeepsStandardFieldsDatesAndMissingNamesWithoutIdFallback() {
        ProjectMonthlyExpenseGroupDO group=group("0","0","0","0");group.setVersion(0L);
        ProjectMonthlyExpenseDO record=new ProjectMonthlyExpenseDO();record.setId(44L);record.setGroupId(GROUP);
        record.setTenantId(TENANT);record.setExpenseMonth("2026-10");record.setExpenseType("manufacturing");
        record.setStatus("pending");record.setTotalAmount(new BigDecimal("25"));record.setOperatorUserId(8L);
        record.setCreateTime(LocalDateTime.of(2026,10,21,10,15));
        when(userApi.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        Map<String,Object> snapshot=service.snapshot(record,group);Map<?,?> saved=(Map<?,?>)snapshot.get("record");
        assertEquals("44",saved.get("id"));assertEquals("8",saved.get("operatorUserId"));
        assertEquals("25.00",saved.get("totalAmount"));assertEquals("0",saved.get("allocationVersion"));
        assertNull(saved.get("creatorName"));assertNull(saved.get("confirmUserName"));
        assertEquals(record.getCreateTime(),saved.get("createTime"));assertNull(snapshot.get("monthly"));
        AdminUserRespDTO user=new AdminUserRespDTO();user.setId(8L);user.setNickname("财务录入员");
        assertEquals("财务录入员",service.record(record,group,Collections.singletonMap(8L,user)).getCreatorName());
    }
    private void failure(ProjectMonthlyExpenseGroupDO group) {
        ServiceException failure=assertThrows(ServiceException.class,()->service.get(group));
        assertTrue(failure.getMessage().startsWith("月度费用"));
    }
    private void rows(ProjectMonthlyExpenseAllocationDO... rows) {
        when(allocationMapper.selectByGroupId(GROUP)).thenReturn(Arrays.asList(rows));
    }
    private ProjectMonthlyExpenseGroupDO group(String total,String basis,String project,String company) {
        ProjectMonthlyExpenseGroupDO row=new ProjectMonthlyExpenseGroupDO();row.setId(GROUP);row.setTenantId(TENANT);
        row.setExpenseMonth("2026-10");row.setExpenseType("manufacturing");row.setVersion(1L);
        row.setConfirmedTotalAmount(new BigDecimal(total));row.setTotalBasis(new BigDecimal(basis));
        row.setProjectAmount(new BigDecimal(project));row.setCompanyAmount(new BigDecimal(company));return row;
    }
    private ProjectMonthlyExpenseAllocationDO fact(long id,String code,String basis,String ratio,String raw,
            String rounded,String tail,String amount) {
        ProjectMonthlyExpenseAllocationDO row=new ProjectMonthlyExpenseAllocationDO();row.setId(id+100);
        row.setGroupId(GROUP);row.setProjectId(id);row.setTenantId(TENANT);row.setVersion(1L);row.setLedgerId(id+200);
        row.setProjectCode(code);row.setProjectName("快照"+code);row.setBasis(new BigDecimal(basis));
        row.setRatio(ratio);row.setUnroundedAmount(raw);row.setRoundedAmount(new BigDecimal(rounded));
        row.setTailAdjustment(new BigDecimal(tail));row.setAmount(new BigDecimal(amount));return row;
    }
}
