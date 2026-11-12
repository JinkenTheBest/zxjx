package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.project.controller.admin.material.ProjectMaterialRequisitionController;
import cn.iocoder.yudao.module.project.controller.admin.mobile.ProjectMobileApplyController;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.*;
import java.lang.reflect.Method;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectMaterialRequisitionOutboundQueryTest {
    @AfterEach void clear(){TenantContextHolder.clear();}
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
