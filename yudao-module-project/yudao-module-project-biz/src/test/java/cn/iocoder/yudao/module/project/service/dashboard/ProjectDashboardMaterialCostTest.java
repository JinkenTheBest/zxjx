package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMaterialRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionOutboundQueryService;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.time.LocalDate;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectDashboardMaterialCostTest {
    private final ProjectMaterialRequisitionOutboundQueryService query=mock(ProjectMaterialRequisitionOutboundQueryService.class);
    private final ProjectDashboardMaterialCostService service=new ProjectDashboardMaterialCostService();
    @BeforeEach void setup(){ReflectionTestUtils.setField(service,"outboundQuery",query);}
    private ProjectMaterialRequisitionItemDO row(long id,long requisition,String qty,String amount){
        return ProjectMaterialRequisitionItemDO.builder().id(id).requisitionId(requisition).materialId(7L).qty(new BigDecimal(qty)).amount(amount==null?null:new BigDecimal(amount)).build();
    }
    private ProjectMaterialRequisitionOutboundRespVO outbound(long id,long itemId,String qty,String... amounts){
        ProjectMaterialRequisitionOutboundRespVO result=new ProjectMaterialRequisitionOutboundRespVO();result.setRequisitionId(""+id);
        Summary summary=new Summary();summary.setResultStatus("POSTED");result.setSummary(summary);
        summary.setEffectiveAmount(Arrays.stream(amounts).map(BigDecimal::new).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(8, RoundingMode.HALF_UP).toPlainString());
        Item item=new Item();item.setRequisitionItemId(""+itemId);item.setMaterialId("7");item.setQty(qty);
        for(String amount:amounts){Allocation allocation=new Allocation();allocation.setEffectiveAmount(amount);item.getAllocations().add(allocation);}
        Warehouse warehouse=new Warehouse();warehouse.getItems().add(item);result.getWarehouses().add(warehouse);return result;
    }

    @Test
    void reportsBookedAmountAtCentBoundaryAndConservesItAcrossMaterialGroups() {
        List<Long> ids = Collections.singletonList(1L);
        ProjectMaterialRequisitionOutboundRespVO outbound = outbound(1, 11, "0.5", "0.000000005");
        outbound.getSummary().setEffectiveAmount("0.00500000");
        Item secondFact = outbound(1, 12, "0.5", "0.004999990").getWarehouses().get(0).getItems().get(0);
        secondFact.setMaterialId("8");
        outbound.getWarehouses().get(0).getItems().add(secondFact);
        when(query.getOutbounds(ids)).thenReturn(Collections.singletonList(outbound));
        ProjectMaterialRequisitionItemDO first = row(11, 1, "0.5", null);
        ProjectMaterialRequisitionItemDO second = row(12, 1, "0.5", null);
        second.setMaterialId(8L);
        List<ProjectMaterialRequisitionItemDO> items = Arrays.asList(second, first);

        service.fillAmounts(ids, items);

        ProjectMaterialRequisitionDO requisition = new ProjectMaterialRequisitionDO();
        requisition.setId(1L);
        requisition.setProjectId(101L);
        ProjectDashboardMaterialRespVO result = new ProjectDashboardMaterialAssembler().buildMaterial(
                Collections.singletonList(requisition), items, Collections.singletonMap(1L, requisition),
                Collections.emptyMap(), Collections.emptyMap());
        amount("0.00500000", result.getTotalAmount());
        assertEquals("0.01", result.getTotalAmount().setScale(2, RoundingMode.HALF_UP).toPlainString());
        amount("0.00500000", result.getProjectMaterialList().get(0).getAmount());
        Map<Long, BigDecimal> byMaterial = result.getMaterialList().stream().collect(Collectors.toMap(
                ProjectDashboardMaterialRespVO.MaterialRespVO::getMaterialId,
                ProjectDashboardMaterialRespVO.MaterialRespVO::getAmount));
        amount("0.00000001", byMaterial.get(7L));
        amount("0.00499999", byMaterial.get(8L));
    }
    @Test void currentBatchCostsReplaceZeroApplicationAmountsAcrossEveryAggregate(){
        List<Long> ids=Arrays.asList(1L,2L);
        // 第一单5个；第二单跨两个批次领8个，仅第二批3个已调价。
        when(query.getOutbounds(ids)).thenReturn(Arrays.asList(outbound(1,11,"5","220.79874485"),outbound(2,12,"8","220.79874485","90.37037034")));
        List<ProjectMaterialRequisitionItemDO> items=Arrays.asList(row(11,1,"5","0"),row(12,2,"8",null));
        service.fillAmounts(ids,items);
        ProjectMaterialRequisitionDO first=new ProjectMaterialRequisitionDO();first.setId(1L);first.setProjectId(101L);
        ProjectMaterialRequisitionDO second=new ProjectMaterialRequisitionDO();second.setId(2L);second.setProjectId(102L);
        Map<Long,ProjectMaterialRequisitionDO> headers=new HashMap<>();headers.put(1L,first);headers.put(2L,second);
        ProjectDashboardMaterialRespVO result=new ProjectDashboardMaterialAssembler().buildMaterial(Arrays.asList(first,second),items,headers,Collections.emptyMap(),Collections.emptyMap());
        amount("531.96786004",result.getTotalAmount());amount("13",result.getTotalQuantity());
        amount("531.96786004",result.getMaterialList().get(0).getAmount());
        amount("311.16911519",result.getProjectMaterialList().get(0).getAmount());
        amount("220.79874485",result.getProjectMaterialList().get(1).getAmount());
        // 原申请单号、项目、物料与数量均保留，不写库。
        assertEquals(2L,result.getRequisitionCount());assertEquals(2L,result.getItemCount());
    }
    @Test void legacyUsesRecordedAmountButNeverDefaultsMissingCostToZero(){
        ProjectMaterialRequisitionOutboundRespVO result=outbound(1,11,"5");result.getSummary().setResultStatus("LEGACY_NO_FIFO");
        when(query.getOutbounds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(result));
        ProjectMaterialRequisitionItemDO item=row(11,1,"5","123.45");
        service.fillAmounts(Collections.singletonList(1L),Collections.singletonList(item));amount("123.45",item.getAmount());
        item.setAmount(null);assertTrue(assertThrows(ServiceException.class,()->service.fillAmounts(Collections.singletonList(1L),Collections.singletonList(item))).getMessage().contains("历史领料缺少金额"));
    }
    @Test void missingOrUnpostedFactsFailInsteadOfReportingZero(){
        List<Long> ids=Collections.singletonList(1L);List<ProjectMaterialRequisitionItemDO> items=Collections.singletonList(row(11,1,"5","0"));
        when(query.getOutbounds(ids)).thenReturn(Collections.emptyList());assertThrows(ServiceException.class,()->service.fillAmounts(ids,items));
        ProjectMaterialRequisitionOutboundRespVO result=outbound(1,11,"5","10");result.getSummary().setResultStatus("NOT_POSTED");
        when(query.getOutbounds(ids)).thenReturn(Collections.singletonList(result));assertThrows(ServiceException.class,()->service.fillAmounts(ids,items));
    }
    @Test void mismatchedQuantityOrItemSetFails(){
        List<Long> ids=Collections.singletonList(1L);List<ProjectMaterialRequisitionItemDO> items=Collections.singletonList(row(11,1,"5","0"));
        when(query.getOutbounds(ids)).thenReturn(Collections.singletonList(outbound(1,11,"4","10")));assertThrows(ServiceException.class,()->service.fillAmounts(ids,items));
        when(query.getOutbounds(ids)).thenReturn(Collections.singletonList(outbound(1,12,"5","10")));assertThrows(ServiceException.class,()->service.fillAmounts(ids,items));
    }
    @Test void emptySelectionDoesNotReadOtherDocuments(){service.fillAmounts(Collections.emptyList(),Collections.emptyList());verifyNoInteractions(query);}
    @Test void actualDashboardEntryKeepsMonthSelectionAndUsesEffectiveCost(){
        TenantContextHolder.setTenantId(1L);
        try {
            ProjectDashboardServiceImpl dashboard=new ProjectDashboardServiceImpl();
            ProjectMaterialRequisitionMapper headers=mock(ProjectMaterialRequisitionMapper.class);
            ProjectMaterialRequisitionItemMapper itemMapper=mock(ProjectMaterialRequisitionItemMapper.class);
            ProjectMaterialRequisitionOutboundQueryMapper periods=mock(ProjectMaterialRequisitionOutboundQueryMapper.class);
            ReflectionTestUtils.setField(dashboard,"projectMaterialRequisitionMapper",headers);
            ReflectionTestUtils.setField(dashboard,"projectMaterialRequisitionItemMapper",itemMapper);
            ReflectionTestUtils.setField(dashboard,"materialOutboundQueryMapper",periods);
            ReflectionTestUtils.setField(dashboard,"materialCostService",service);
            ReflectionTestUtils.setField(dashboard,"projectBaseMapper",mock(ProjectBaseMapper.class));
            ReflectionTestUtils.setField(dashboard,"projectMaterialMapper",mock(ProjectMaterialMapper.class));
            ProjectMaterialRequisitionDO first=new ProjectMaterialRequisitionDO();first.setId(1L);first.setProjectId(101L);
            ProjectMaterialRequisitionDO second=new ProjectMaterialRequisitionDO();second.setId(2L);second.setProjectId(102L);
            when(headers.selectListForDashboardMaterial("confirmed")).thenReturn(Arrays.asList(first,second));
            LocalDate start=LocalDate.of(2026,11,1),end=start.plusMonths(1);
            when(periods.selectAuthorizedIdsInOutboundPeriod(1L,Arrays.asList(1L,2L),start.atStartOfDay(),end.atStartOfDay())).thenReturn(Collections.singletonList(2L));
            when(itemMapper.selectListByRequisitionIds(Collections.singletonList(2L))).thenReturn(Collections.singletonList(row(12,2,"8","0")));
            when(query.getOutbounds(Collections.singletonList(2L))).thenReturn(Collections.singletonList(outbound(2,12,"8","220.79874485","90.37037034")));
            ProjectDashboardMaterialRespVO result=dashboard.getMaterial(start,end);
            amount("311.16911519",result.getTotalAmount());amount("8",result.getTotalQuantity());
            assertEquals(1L,result.getRequisitionCount());assertEquals(102L,result.getProjectMaterialList().get(0).getProjectId());
            verify(query).getOutbounds(Collections.singletonList(2L));
        } finally {TenantContextHolder.clear();}
    }
    private void amount(String expected,BigDecimal actual){assertEquals(0,new BigDecimal(expected).compareTo(actual));}
}
