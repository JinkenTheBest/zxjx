package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileMaterialRequisitionCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApplicationActionEnum;
import cn.iocoder.yudao.module.project.service.approval.*;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import javax.validation.*;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 服务合同单测：真实服务/归属策略/动作策略，持久化及外部依赖为替身。 */
class ProjectMaterialRequisitionOwnershipPolicyTest {
    ProjectMaterialRequisitionServiceImpl service;
    ProjectMaterialRequisitionMapper headers;
    ProjectMaterialRequisitionItemMapper items;
    ProjectBaseMapper projects;
    ProjectMaterialMapper materials;
    ProjectMaterialRequisitionStockService stock;
    ProjectPlanApprovalGateService gate;
    BpmProcessInstanceApi bpm;
    ProjectCustomIndexService index;
    ProjectOperationLogService logs;
    ApplicationEventPublisher events;
    static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    @BeforeEach void setup() throws Exception {
        service = new ProjectMaterialRequisitionServiceImpl();
        headers=mock(ProjectMaterialRequisitionMapper.class); items=mock(ProjectMaterialRequisitionItemMapper.class);
        projects=mock(ProjectBaseMapper.class); materials=mock(ProjectMaterialMapper.class);
        stock=mock(ProjectMaterialRequisitionStockService.class); gate=mock(ProjectPlanApprovalGateService.class);
        bpm=mock(BpmProcessInstanceApi.class); index=mock(ProjectCustomIndexService.class);
        logs=mock(ProjectOperationLogService.class); events=mock(ApplicationEventPublisher.class);
        set(service,"projectMaterialRequisitionMapper",headers); set(service,"projectMaterialRequisitionItemMapper",items);
        if (org.springframework.util.ReflectionUtils.findField(service.getClass(),"projectBaseMapper") != null) set(service,"projectBaseMapper",projects);
        set(service,"projectMaterialMapper",materials);
        set(service,"requisitionStockService",stock); set(service,"processInstanceApi",bpm);
        set(service,"projectCustomIndexService",index); set(service,"projectOperationLogService",logs);
        set(service,"applicationEventPublisher",events); set(service,"applicationActionPolicy",new ProjectApplicationActionPolicy());
        if (org.springframework.util.ReflectionUtils.findField(service.getClass(),"projectPlanApprovalGateService") != null) set(service,"projectPlanApprovalGateService",gate);
        // 红测编译旧代码；只有实现落地后才装入真实归属策略，不以缺类当业务红。
        if (org.springframework.util.ReflectionUtils.findField(service.getClass(),"ownershipPolicy") != null) {
            Object policy=Class.forName("cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionOwnershipPolicy").newInstance();
            set(policy,"projectBaseMapper",projects); set(service,"ownershipPolicy",policy);
        }
        ProjectWarehouseService warehouses=mock(ProjectWarehouseService.class); set(service,"warehouseService",warehouses);
        when(warehouses.requireAvailableInOrder(anyList(),anyString())).thenReturn(Collections.singletonMap(11L,
                ProjectWarehouseDO.builder().id(11L).code("A").name("甲仓").build()));
        when(projects.selectByIdForApplicationForUpdate(200L)).thenReturn(ProjectBaseDO.builder().id(200L).build());
        when(materials.selectById(20L)).thenReturn(ProjectMaterialDO.builder().id(20L).referencePrice(new BigDecimal("2.35")).build());
        when(headers.insert(any(ProjectMaterialRequisitionDO.class))).thenAnswer(call->{((ProjectMaterialRequisitionDO)call.getArgument(0)).setId(100L);return 1;});
        when(items.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);
        when(headers.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        ProjectApplicationProcessConfigService configs=mock(ProjectApplicationProcessConfigService.class);
        when(configs.getMaterialRequisitionProcessKey()).thenReturn("material-flow"); set(service,"projectApplicationProcessConfigService",configs);
        when(bpm.createProcessInstance(anyLong(),any())).thenReturn("process-032");
    }
    static void set(Object target,String field,Object value) { ReflectionTestUtils.setField(target,field,value); }
    static ProjectMaterialRequisitionSaveReqVO request(String owner,Long project) {
        Map<String,Object> values=new HashMap<>(); values.put("ownerType",owner);
        ProjectMaterialRequisitionSaveReqVO req=JSON.convertValue(values,ProjectMaterialRequisitionSaveReqVO.class);
        req.setProjectId(project);req.setRequisitionNo("LL-032");req.setApplicantUserId(7L);req.setApplicantDeptId(8L);
        ProjectMaterialRequisitionSaveReqVO.Item item=new ProjectMaterialRequisitionSaveReqVO.Item();
        item.setWarehouseId(11L);item.setMaterialId(20L);item.setQty(new BigDecimal("3"));
        req.setItems(Collections.singletonList(item));return req;
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={"UNKNOWN","company"," PROJECT "})
    void serviceRejectsMissingOrInvalidOwner(String owner) {
        ServiceException error=assertThrows(ServiceException.class,()->service.createMaterialRequisition(7L,8L,request(owner,200L)));
        assertTrue(error.getMessage().contains("领料申请")); verifyNoInteractions(projects,headers,items,stock,bpm,index,logs);
    }
    @ParameterizedTest @NullSource @ValueSource(longs={0,-1})
    void projectRequiresPositiveId(Long id) {
        ServiceException error=assertThrows(ServiceException.class,()->service.createMaterialRequisition(7L,8L,request("PROJECT",id)));
        assertTrue(error.getMessage().contains("有效项目")); verifyNoInteractions(projects,headers,items);
    }
    @Test void projectUsesOriginalApplicationLock() {
        assertEquals(100L,service.createMaterialRequisition(7L,8L,request("PROJECT",200L)));
        verify(projects).selectByIdForApplicationForUpdate(200L); verifyNoMoreInteractions(projects);
    }
    @Test void companyDoesNotQueryProjectOrPostStock() {
        assertEquals(100L,service.createMaterialRequisition(7L,8L,request("COMPANY",null)));
        verifyNoInteractions(projects,stock,bpm,logs);
        verify(headers).insert(argThat((ProjectMaterialRequisitionDO row)->row.getProjectId()==null && row.getPlanApprovalId()==null));
    }
    @Test void companyWithProjectRejected() {
        ServiceException error=assertThrows(ServiceException.class,()->service.createMaterialRequisition(7L,8L,request("COMPANY",200L)));
        assertTrue(error.getMessage().contains("公司归属不能关联项目")); verifyNoInteractions(projects,headers,items);
    }
    @Test void nonemptyPlanRejectedBeforeCreate() {
        ProjectMaterialRequisitionSaveReqVO req=request("PROJECT",200L);req.setPlanApprovalId(99L);
        ServiceException error=assertThrows(ServiceException.class,()->service.createMaterialRequisition(7L,8L,req));
        assertEquals("领料申请：已取消关联计划，请移除计划字段",error.getMessage()); verifyNoInteractions(projects,headers,items);
    }
    @Test void beanValidationRequiresOwnerAllowsCompanyAndRejectsPlan() {
        try (ValidatorFactory factory=Validation.buildDefaultValidatorFactory()) {
            Validator validator=factory.getValidator();
            assertTrue(validator.validate(request(null,200L)).stream().anyMatch(v->v.getPropertyPath().toString().equals("ownerType")));
            assertTrue(validator.validate(request("COMPANY",null)).isEmpty());
            ProjectMaterialRequisitionSaveReqVO req=request("PROJECT",200L);req.setPlanApprovalId(99L);
            assertTrue(validator.validate(req).stream().anyMatch(v->v.getMessage().contains("已取消关联计划")));
            ProjectMobileMaterialRequisitionCreateReqVO mobile=JSON.convertValue(request("COMPANY",null),ProjectMobileMaterialRequisitionCreateReqVO.class);
            assertTrue(validator.validate(mobile).isEmpty());
            mobile=JSON.convertValue(request(null,200L),ProjectMobileMaterialRequisitionCreateReqVO.class);
            assertTrue(validator.validate(mobile).stream().anyMatch(v->v.getPropertyPath().toString().equals("ownerType")));
        }
    }
    @Test void historicalPlanDoesNotGateSubmitOrClearProject() {
        ProjectMaterialRequisitionDO row=owned("draft");row.setPlanApprovalId(99L);
        when(headers.selectByIdForUpdate(100L)).thenReturn(row);
        when(items.selectListByRequisitionId(100L)).thenReturn(Collections.singletonList(ProjectMaterialRequisitionItemDO.builder().id(1L).qty(BigDecimal.ONE).amount(BigDecimal.ONE).build()));
        service.submitMaterialRequisition(7L,100L,null);
        verifyNoInteractions(gate);verify(bpm).createProcessInstance(eq(7L),any());
        verify(headers).updateById(argThat((ProjectMaterialRequisitionDO update)->"processing".equals(update.getApprovalStatus()) && update.getProjectId()==null));
        assertEquals(99L,row.getPlanApprovalId());assertEquals(200L,row.getProjectId());
    }
    @ParameterizedTest @ValueSource(strings={"approved","confirmed","processing","draft"})
    void oldChangeAlwaysRejectsWithoutVersionFlowInventoryOrLog(String status) {
        ProjectMaterialRequisitionDO row=owned(status);when(headers.selectByIdForUpdate(100L)).thenReturn(row);
        ProjectMaterialRequisitionChangeReqVO req=new ProjectMaterialRequisitionChangeReqVO();req.setId(100L);
        ServiceException error=assertThrows(ServiceException.class,()->service.changeMaterialRequisition(7L,req));
        assertEquals("领料申请变更：已关闭生效单变更，追加领料请另建申请",error.getMessage());
        assertEquals(status,row.getApprovalStatus());assertEquals(1,row.getVersionNo());assertTrue(row.getLatestFlag());
        verify(headers).selectByIdForUpdate(100L); verifyNoMoreInteractions(headers);
        verifyNoInteractions(items,materials,stock,bpm,index,logs,events);
    }
    @Test void changeRetainsExistenceAndOwnerChecks() {
        ProjectMaterialRequisitionChangeReqVO req=new ProjectMaterialRequisitionChangeReqVO();req.setId(100L);
        assertEquals("领料申请不存在",assertThrows(ServiceException.class,()->service.changeMaterialRequisition(7L,req)).getMessage());
        when(headers.selectByIdForUpdate(100L)).thenReturn(owned("confirmed"));
        ServiceException error=assertThrows(ServiceException.class,()->service.changeMaterialRequisition(9L,req));
        assertFalse(error.getMessage().contains("已关闭"));verifyNoInteractions(items,stock,bpm,index,logs,events);
    }
    @Test void materialChangeDisappearsButCostChangeRemains() {
        ProjectApplicationActionAssembler assembler=new ProjectApplicationActionAssembler();
        set(assembler,"actionPolicy",new ProjectApplicationActionPolicy());
        ProjectApplicationApprovalProgressService progress=mock(ProjectApplicationApprovalProgressService.class);
        when(progress.getProcessInstancesWithCompletedApprovalTask(anyList())).thenReturn(Collections.emptySet());set(assembler,"approvalProgressService",progress);
        ProjectMaterialRequisitionRespVO material=new ProjectMaterialRequisitionRespVO();material.setCreator("7");material.setLatestFlag(true);material.setApprovalStatus("confirmed");
        assertFalse(assembler.fillMaterial(7L,material).getAvailableActions().contains(ProjectApplicationActionEnum.CHANGE));
        ProjectCostApplyRespVO cost=new ProjectCostApplyRespVO();cost.setCreator("7");cost.setLatestFlag(true);cost.setApprovalStatus("approved");
        assertTrue(assembler.fillCost(7L,cost).getAvailableActions().contains(ProjectApplicationActionEnum.CHANGE));
    }
    @Test void historicalResponseDerivesOwnerFromPersistedProject() {
        ProjectMaterialRequisitionResponseAssembler assembler=new ProjectMaterialRequisitionResponseAssembler();
        set(assembler,"applicationResponseAssembler",mock(ProjectApplicationResponseAssembler.class));set(assembler,"itemMapper",items);set(assembler,"materialMapper",materials);
        ProjectMaterialRequisitionRespVO project=new ProjectMaterialRequisitionRespVO();project.setId(1L);project.setProjectId(200L);
        ProjectMaterialRequisitionRespVO company=new ProjectMaterialRequisitionRespVO();company.setId(2L);
        assembler.fill(Arrays.asList(project,company));
        assertEquals("PROJECT",JSON.valueToTree(project).path("ownerType").asText());assertEquals("COMPANY",JSON.valueToTree(company).path("ownerType").asText());
    }
    private ProjectMaterialRequisitionDO owned(String status) {
        ProjectMaterialRequisitionDO row=ProjectMaterialRequisitionDO.builder().id(100L).projectId(200L).approvalStatus(status).versionNo(1).latestFlag(true).processInstanceId("old-process").build();
        row.setCreator("7");if ("draft".equals(status)) row.setProcessInstanceId(null);return row;
    }
}
