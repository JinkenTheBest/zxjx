package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.project.controller.admin.material.ProjectMaterialRequisitionController;
import cn.iocoder.yudao.module.project.controller.admin.mobile.ProjectMobileApplyController;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.*;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectMaterialRequisitionOutboundQueryTest {
    @AfterEach void clear(){TenantContextHolder.clear();}

    @ParameterizedTest
    @CsvSource({"true, 452.00000000", "false, 123.45678912"})
    void postedSummaryReadsMigratedAndRepricedEffectiveCosts(boolean project, String effectiveCost) {
        long tenant = 166L;
        TenantContextHolder.setTenantId(tenant);
        ProjectMaterialRequisitionOutboundQueryService query = new ProjectMaterialRequisitionOutboundQueryService();
        ProjectMaterialRequisitionOutboundQueryMapper mapper = mock(ProjectMaterialRequisitionOutboundQueryMapper.class);
        ReflectionTestUtils.setField(query, "mapper", mapper);
        ReflectionTestUtils.setField(query, "projectNames", mock(ProjectResponseNameAssembler.class));
        ReflectionTestUtils.setField(query, "traceAssembler", mock(ProjectMaterialRequisitionOutboundTraceAssembler.class));
        Long projectId = project ? 8L : null;
        ProjectMaterialRequisitionDO header = ProjectMaterialRequisitionDO.builder().id(1L).projectId(projectId).approvalStatus("confirmed").build();
        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder().id(2L).requisitionId(1L)
                .materialId(3L).warehouseId(4L).warehouseCode("W").qty(BigDecimal.ONE).build();
        LocalDateTime outbound = LocalDateTime.of(2026, 11, 20, 9, 0);
        BigDecimal cost = new BigDecimal(effectiveCost);
        ProjectStockLedgerDO ledger = ProjectStockLedgerDO.builder().id(5L).bizType("material_requisition")
                .bizId(1L).bizItemId(2L).projectId(project ? 8L : 0L).materialId(3L).warehouseCode("W")
                .direction("out").changeQty(BigDecimal.ONE.negate()).unitPrice(BigDecimal.TEN).amount(BigDecimal.TEN)
                .idempotencyKey("fifo:material_requisition:1:2:0").build();
        ledger.setTenantId(tenant); ledger.setCreator("9"); ledger.setCreateTime(outbound);
        ProjectStockBatchConsumptionDO consumption = ProjectStockBatchConsumptionDO.builder().id(6L).bizType("material_requisition")
                .bizId(1L).bizItemId(2L).batchId(7L).stockLedgerId(5L).qty(BigDecimal.ONE)
                .unitPrice(BigDecimal.TEN).amount(BigDecimal.TEN).priceVersion(0).build();
        consumption.setTenantId(tenant); consumption.setCreator("9");
        ProjectStockBatchDO batch = ProjectStockBatchDO.builder().id(7L).sourceType("project_purchase_inbound")
                .sourceId(10L).sourceDocumentId(11L).stockLedgerId(12L).warehouseId(4L).warehouseCode("W").materialId(3L)
                .inboundTime(outbound.minusDays(1)).effectiveUnitPrice(cost).priceVersion(1).build();
        batch.setTenantId(tenant);
        List<Long> ids = Collections.singletonList(1L);
        when(mapper.selectAuthorizedHeaders(ids)).thenReturn(Collections.singletonList(header));
        when(mapper.readItems(tenant, ids)).thenReturn(Collections.singletonList(item));
        when(mapper.readLedgers(tenant, ids)).thenReturn(Collections.singletonList(ledger));
        when(mapper.readConsumptions(tenant, ids, Collections.singletonList(5L))).thenReturn(Collections.singletonList(consumption));
        when(mapper.readBatches(tenant, Collections.singletonList(7L))).thenReturn(Collections.singletonList(batch));
        ProjectWarehouseDO warehouse = new ProjectWarehouseDO(); warehouse.setId(4L); warehouse.setCode("W");
        when(mapper.readWarehouses(tenant, Collections.singletonList(4L))).thenReturn(Collections.singletonList(warehouse));
        when(mapper.readMaterials(tenant, Collections.singletonList(3L))).thenReturn(Collections.singletonList(ProjectMaterialDO.builder().id(3L).build()));
        if (project) {
            when(mapper.readProjectCosts(tenant, ids)).thenReturn(Collections.singletonList(ProjectCostLedgerDO.builder()
                    .projectId(8L).sourceId(1L).sourceDocumentId(1L).sourceType("material_requisition")
                    .costType("material").occurDate(outbound.toLocalDate()).amount(cost).build()));
        } else {
            ProjectCompanyCostDO companyCost = new ProjectCompanyCostDO();
            companyCost.setSourceId(1L); companyCost.setSourceDocumentId(1L); companyCost.setSourceType("MATERIAL_REQUISITION");
            companyCost.setCostType("material"); companyCost.setOccurDate(outbound.toLocalDate()); companyCost.setAmount(cost);
            when(mapper.readCompanyCosts(tenant, ids)).thenReturn(Collections.singletonList(companyCost));
        }
        ProjectMaterialRequisitionOutboundRespVO.Summary summary = query.getOutbounds(ids).get(0).getSummary();
        assertEquals("POSTED", summary.getResultStatus());
        assertEquals(effectiveCost, summary.getEffectiveAmount());
        assertEquals("10.00", summary.getOriginalBookingAmount());
    }
    @Test void controllerReadsStartOneReadOnlySnapshotBeforeOriginalAuthorization()throws Exception{
        assertSnapshot(ProjectMaterialRequisitionController.class,"getMaterialRequisition",Long.class);
        assertSnapshot(ProjectMaterialRequisitionController.class,"getMaterialRequisitionPage",ProjectMaterialRequisitionPageReqVO.class);
        assertSnapshot(ProjectMobileApplyController.class,"getMyMaterialRequisition",Long.class);
        assertSnapshot(ProjectMobileApplyController.class,"getMyMaterialRequisitionPage",ProjectMaterialRequisitionPageReqVO.class);
        assertSnapshot(ProjectMaterialRequisitionController.class,"getMaterialRequisitionVersionChain",Long.class);
        assertSnapshot(ProjectMobileApplyController.class,"getMyMaterialRequisitionVersionChain",Long.class);
        assertSnapshot(ProjectMobileApplyController.class,"getMyMaterialRequisitionOutbound",Long.class);
        assertSnapshot(ProjectMaterialRequisitionController.class,"getMaterialRequisitionOutboundPage",ProjectMaterialRequisitionOutboundPageReqVO.class);
        Transactional detail=ProjectMaterialRequisitionController.class.getMethod("getMaterialRequisitionOutbound",Long.class,Long.class).getAnnotation(Transactional.class);
        assertNotNull(detail);assertTrue(detail.readOnly());assertEquals(Isolation.REPEATABLE_READ,detail.isolation());
    }
    @Test void unpostedResponseHasExplicitStateAndNoInventedCost(){
        ProjectMaterialRequisitionResponseAssembler assembler=new ProjectMaterialRequisitionResponseAssembler();
        ReflectionTestUtils.setField(assembler,"itemMapper",mock(ProjectMaterialRequisitionItemMapper.class));
        ReflectionTestUtils.setField(assembler,"materialMapper",mock(ProjectMaterialMapper.class));
        ReflectionTestUtils.setField(assembler,"applicationResponseAssembler",mock(ProjectApplicationResponseAssembler.class));
        ProjectMaterialRequisitionOutboundQueryMapper mapper=mock(ProjectMaterialRequisitionOutboundQueryMapper.class);
        ProjectMaterialRequisitionOutboundQueryService query=new ProjectMaterialRequisitionOutboundQueryService();
        ReflectionTestUtils.setField(query,"mapper",mapper);ReflectionTestUtils.setField(query,"projectNames",mock(ProjectResponseNameAssembler.class));
        when(mapper.selectAuthorizedHeaders(Collections.singletonList(1L))).thenReturn(Collections.singletonList(ProjectMaterialRequisitionDO.builder().id(1L).approvalStatus("draft").build()));
        TenantContextHolder.setTenantId(1L);
        ProjectMaterialRequisitionRespVO response=new ProjectMaterialRequisitionRespVO();response.setId(1L);response.setApprovalStatus("draft");
        assembler.fill(response);query.fillSummaries(Collections.singletonList(response));
        assertEquals("NOT_POSTED",new ObjectMapper().valueToTree(response).path("outboundSummary").path("resultStatus").asText());
        assertNull(response.getOutboundSummary().getEffectiveAmount());assertNull(response.getOutboundSummary().getOriginalBookingAmount());assertNull(response.getOutboundSummary().getCostDate());assertNull(response.getOutboundSummary().getOutboundTime());
    }
    @ParameterizedTest @NullSource @ValueSource(longs={0,-1}) void warehouseRequiredAtServiceBoundary(Long warehouse){
        ProjectMaterialRequisitionOutboundQueryService query=new ProjectMaterialRequisitionOutboundQueryService();ProjectMaterialRequisitionOutboundQueryMapper mapper=mock(ProjectMaterialRequisitionOutboundQueryMapper.class);ReflectionTestUtils.setField(query,"mapper",mapper);
        ProjectMaterialRequisitionOutboundPageReqVO request=new ProjectMaterialRequisitionOutboundPageReqVO();request.setWarehouseId(warehouse);
        assertEquals("领料出库查询失败：仓库参数无效",assertThrows(ServiceException.class,()->query.getOutboundPage(request)).getMessage());verifyNoInteractions(mapper);
    }
    @Test void originalAuthorizationFailurePrecedesAllFactReads(){
        ProjectMaterialRequisitionOutboundQueryService query=new ProjectMaterialRequisitionOutboundQueryService();ProjectMaterialRequisitionOutboundQueryMapper mapper=mock(ProjectMaterialRequisitionOutboundQueryMapper.class);ProjectMaterialRequisitionService service=mock(ProjectMaterialRequisitionService.class);
        ReflectionTestUtils.setField(query,"mapper",mapper);ReflectionTestUtils.setField(query,"requisitionService",service);
        ServiceException denial=new ServiceException(403,"领料申请不存在");when(service.validateMaterialRequisition(1L)).thenThrow(denial);when(service.getMyMaterialRequisition(7L,1L)).thenThrow(denial);
        assertSame(denial,assertThrows(ServiceException.class,()->query.getOutbound(1L,null)));assertSame(denial,assertThrows(ServiceException.class,()->query.getMyOutbound(7L,1L)));verifyNoInteractions(mapper);
    }
    @Test void dtoKeepsIdentifiersPrecisionAndNulls(){
        ProjectMaterialRequisitionOutboundRespVO value=new ProjectMaterialRequisitionOutboundRespVO();value.setRequisitionId("9007199254740993");value.setSummary(new ProjectMaterialRequisitionOutboundRespVO.Summary());
        com.fasterxml.jackson.databind.JsonNode json=new ObjectMapper().valueToTree(value);assertTrue(json.path("requisitionId").isTextual());assertEquals("9007199254740993",json.path("requisitionId").asText());assertTrue(json.path("summary").path("originalBookingAmount").isNull());assertTrue(json.path("warehouses").isArray());assertEquals(0,json.path("warehouses").size());
    }
    @ParameterizedTest @ValueSource(strings={"page","summary"}) void headerReadFailureIsChineseAndDoesNotLoadFacts(String entry){
        ProjectMaterialRequisitionOutboundQueryService query=new ProjectMaterialRequisitionOutboundQueryService();ProjectMaterialRequisitionOutboundQueryMapper mapper=mock(ProjectMaterialRequisitionOutboundQueryMapper.class);ReflectionTestUtils.setField(query,"mapper",mapper);
        org.springframework.dao.DataRetrievalFailureException failure=new org.springframework.dao.DataRetrievalFailureException("internal sql details");
        ProjectMaterialRequisitionOutboundPageReqVO request=new ProjectMaterialRequisitionOutboundPageReqVO();request.setWarehouseId(11L);
        when(mapper.selectOutboundPage(request)).thenThrow(failure);when(mapper.selectAuthorizedHeaders(anyList())).thenThrow(failure);
        ProjectMaterialRequisitionRespVO response=new ProjectMaterialRequisitionRespVO();response.setId(1L);
        ServiceException error=assertThrows(ServiceException.class,()->{if("page".equals(entry))query.getOutboundPage(request);else query.fillSummaries(Collections.singletonList(response));});
        assertEquals("领料出库查询失败：原单读取未完成，请重试或联系管理员核对",error.getMessage());verify(mapper,never()).readItems(any(),anyList());
    }
    @Test void allocationContractHasExplicitAbsentSourceAndEmptyExistingHistory(){
        com.fasterxml.jackson.databind.JsonNode json=new ObjectMapper().setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL).valueToTree(new ProjectMaterialRequisitionOutboundRespVO.Allocation());
        assertTrue(json.has("sourceDocumentNo"));assertTrue(json.path("sourceDocumentNo").isNull());
        assertTrue(json.path("priceRevisions").isArray());assertEquals(0,json.path("priceRevisions").size());
    }
    void assertSnapshot(Class<?> type,String name,Class<?> argument)throws Exception{
        Method method=type.getMethod(name,argument);Transactional transaction=method.getAnnotation(Transactional.class);
        assertNotNull(transaction,name);assertTrue(transaction.readOnly());assertEquals(Isolation.REPEATABLE_READ,transaction.isolation());
    }
}
