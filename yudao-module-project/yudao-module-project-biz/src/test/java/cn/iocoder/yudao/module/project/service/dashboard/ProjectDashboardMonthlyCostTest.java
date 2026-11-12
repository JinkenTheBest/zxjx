package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class ProjectDashboardMonthlyCostTest {
    @Test void naturalMonthUsesCurrentCustomerAndLatestEffectiveProjectCosts() {
        LocalDate date = LocalDate.of(2026, 10, 12);
        ProjectBaseDO first=ProjectBaseDO.builder().id(1L).projectCode("P1").projectName("项目一").customerId(5L).customerName("当前客户").build();
        ProjectBaseDO second=ProjectBaseDO.builder().id(2L).projectCode("P2").projectName("项目二").customerId(5L).customerName("当前客户").build();
        ProjectDashboardMonthlyCutoffRespVO result=new ProjectDashboardMonthlyCostAssembler().append(
            new ProjectDashboardMonthlyCutoffRespVO().setAsOfDate(date), Arrays.asList(first,second), Arrays.asList(
                row(1L,"material_requisition","material","12.00",1),
                row(1L,"monthly_manufacturing_allocation","manufacturing","8.00",31),
                row(2L,"rework_labor","labor","4.00",20),
                row(1L,"project_purchase_inbound","purchase","99.00",2),
                row(3L,"freight_allocation","freight","99.00",2),
                ProjectCostLedgerDO.builder().projectId(1L).sourceType("freight_allocation").costType("freight").amount(new BigDecimal("88")).occurDate(LocalDate.of(2026,9,30)).build()));
        assertEquals(LocalDate.of(2026,10,1), result.getCostPeriodStart());
        assertEquals(LocalDate.of(2026,10,31), result.getCostPeriodEnd());
        assertEquals(0, result.getMonthlyProjectCostAmount().compareTo(new BigDecimal("24.00")));
        assertEquals(2, result.getMonthlyProjectCosts().size());
        assertEquals(1, result.getMonthlyCustomerCosts().size());
        assertEquals("当前客户", result.getMonthlyCustomerCosts().get(0).getCustomerName());
        assertEquals(0, result.getMonthlyCustomerCosts().get(0).getAmount().compareTo(new BigDecimal("24.00")));
    }
    @Test void serviceReadsOnlySelectedNaturalMonth() {
        ProjectBaseMapper projects=mock(ProjectBaseMapper.class);
        ProjectCostLedgerMapper costs=mock(ProjectCostLedgerMapper.class);
        ProjectReceiptRecordMapper receipts=mock(ProjectReceiptRecordMapper.class);
        ProjectCustomerAssociationService customers=mock(ProjectCustomerAssociationService.class);
        ProjectBaseDO project=ProjectBaseDO.builder().id(1L).customerId(5L).customerName("客户").build();
        when(projects.selectListForDashboardSummary()).thenReturn(java.util.Collections.singletonList(project));
        when(costs.selectListForDashboardCostPeriod(LocalDate.of(2026,10,1), LocalDate.of(2026,11,1)))
                .thenReturn(java.util.Collections.singletonList(row(1L,"material_requisition","material","12",31)));
        ProjectDashboardServiceImpl service=new ProjectDashboardServiceImpl();
        ReflectionTestUtils.setField(service,"projectBaseMapper",projects);
        ReflectionTestUtils.setField(service,"projectCostLedgerMapper",costs);
        ReflectionTestUtils.setField(service,"projectReceiptRecordMapper",receipts);
        ReflectionTestUtils.setField(service,"customerAssociationService",customers);
        ProjectDashboardMonthlyCutoffRespVO result=service.getMonthlyCutoff(LocalDate.of(2026,10,12));
        assertEquals(0, result.getMonthlyProjectCostAmount().compareTo(new BigDecimal("12")));
        verify(costs).selectListForDashboardCostPeriod(LocalDate.of(2026,10,1),LocalDate.of(2026,11,1));
    }
    private ProjectCostLedgerDO row(long projectId,String source,String type,String amount,int day) {
        return ProjectCostLedgerDO.builder().projectId(projectId).sourceType(source).costType(type).amount(new BigDecimal(amount)).occurDate(LocalDate.of(2026,10,day)).build();
    }
}
