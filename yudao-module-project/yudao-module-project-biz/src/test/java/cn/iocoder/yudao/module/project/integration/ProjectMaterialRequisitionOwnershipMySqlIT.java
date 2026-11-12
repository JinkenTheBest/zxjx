package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectMaterialRequisitionOwnershipMySqlIT extends ProjectMaterialRequisitionOwnershipMySqlSupport {
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void savesReadsAndSubmitsBothOwnersThroughSameWorkflowWithoutPosting(String owner){
        Long project="PROJECT".equals(owner)?200L:null;List<Map<String,Object>> stock=rows("project_stock_balance");
        long id=create(owner,project);ProjectMaterialRequisitionDO saved=service.getMaterialRequisition(id);
        assertEquals(project,saved.getProjectId());assertEquals("draft",saved.getApprovalStatus());assertEquals("7",saved.getCreator());
        assertEquals(8L,saved.getApplicantDeptId());assertEquals(1,count("project_material_requisition_item"));
        ProjectMaterialRequisitionRespVO response=responses.fill(BeanUtils.toBean(saved,ProjectMaterialRequisitionRespVO.class));
        assertEquals(owner,JSON.valueToTree(response).path("ownerType").asText());assertEquals(1,response.getItemCount());
        assertEquals(1,service.getMaterialRequisitionPage(new ProjectMaterialRequisitionPageReqVO()).getList().size());
        service.submitMaterialRequisition(7L,id,null);
        saved=service.getMaterialRequisition(id);assertEquals("processing",saved.getApprovalStatus());assertEquals(project,saved.getProjectId());
        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> dto=ArgumentCaptor.forClass(BpmProcessInstanceCreateReqDTO.class);
        verify(bpm).createProcessInstance(eq(7L),dto.capture());assertEquals("material-flow",dto.getValue().getProcessDefinitionKey());
        assertEquals(String.valueOf(id),dto.getValue().getBusinessKey());verifyNoInteractions(gate);
        assertEquals(stock,rows("project_stock_balance"));assertEquals(0,count("project_stock_ledger"));
        assertEquals(0,new BigDecimal("30").compareTo(jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class)));
    }
    @ParameterizedTest @ValueSource(booleans={false,true})
    void updatingProjectToCompanyReallyClearsProjectAndPreservesHistoricalPlan(boolean mobile){
        long id=create("PROJECT",200L);jdbc.update("UPDATE project_material_requisition SET plan_approval_id=999,ai_risk_level='low' WHERE id=?",id);
        ProjectMaterialRequisitionSaveReqVO req=request("COMPANY",null);req.setId(id);req.setReason("改为公司");req.setApplicantUserId(99L);req.setApplicantDeptId(99L);
        req.getItems().get(0).setQty(new BigDecimal("4"));req.getItems().get(0).setWarehouseId(12L);
        if(mobile)service.updateMyMaterialRequisition(7L,req);else service.updateMaterialRequisition(7L,req);
        assertNull(req.getPlanApprovalId(),"不得回填历史计划到新请求");
        ProjectMaterialRequisitionDO saved=service.getMaterialRequisition(id);assertNull(saved.getProjectId());assertEquals(999L,saved.getPlanApprovalId());
        assertEquals("改为公司",saved.getReason());assertEquals(req.getRequisitionNo(),saved.getRequisitionNo());assertEquals(7L,saved.getApplicantUserId());assertEquals(8L,saved.getApplicantDeptId());assertEquals("low",saved.getAiRiskLevel());
        assertNull(jdbc.queryForMap("SELECT project_id FROM project_material_requisition WHERE id=?",id).get("project_id"));
        assertEquals(12L,service.getMaterialRequisitionItemList(id).get(0).getWarehouseId());
        assertEquals(0,new BigDecimal("4").compareTo(service.getMaterialRequisitionItemList(id).get(0).getQty()));
        service.submitMyMaterialRequisition(7L,id,null);assertEquals(999L,service.getMaterialRequisition(id).getPlanApprovalId());verifyNoInteractions(gate);
    }
    @Test void companyCanChangeToOriginalPermittedProject(){
        long id=create("COMPANY",null);ProjectMaterialRequisitionSaveReqVO req=request("PROJECT",200L);req.setId(id);
        service.updateMaterialRequisition(7L,req);assertEquals(200L,service.getMaterialRequisition(id).getProjectId());
        // 项目负责人为99，申请人为7；保持原申请关联权限，不改成负责人项目筛选。
        assertEquals(99L,jdbc.queryForObject("SELECT owner_user_id FROM project_base WHERE id=200",Long.class));
    }
    @Test void invalidUpdateRollsBackHeaderItemsAndOwnership(){
        long id=create("PROJECT",200L);List<Map<String,Object>> before=rows("project_material_requisition");List<Map<String,Object>> detail=rows("project_material_requisition_item");
        ProjectMaterialRequisitionSaveReqVO req=request("COMPANY",null);req.setId(id);req.getItems().get(0).setWarehouseId(999L);
        assertThrows(ServiceException.class,()->service.updateMaterialRequisition(7L,req));
        assertEquals(before,rows("project_material_requisition"));assertEquals(detail,rows("project_material_requisition_item"));
    }
    @Test void secondItemDatabaseFailureRollsBackCompanyCreate(){
        jdbc.execute("CREATE TRIGGER ph2032_fail_second_item BEFORE INSERT ON project_material_requisition_item FOR EACH ROW BEGIN IF NEW.qty=4 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-032 second item failure'; END IF; END");
        ProjectMaterialRequisitionSaveReqVO req=request("COMPANY",null);
        ProjectMaterialRequisitionSaveReqVO.Item second=BeanUtils.toBean(req.getItems().get(0),ProjectMaterialRequisitionSaveReqVO.Item.class);second.setQty(new BigDecimal("4"));
        req.setItems(Arrays.asList(req.getItems().get(0),second));
        assertThrows(org.springframework.dao.DataAccessException.class,()->service.createMaterialRequisition(7L,8L,req));
        assertEquals(0,count("project_material_requisition"));assertEquals(0,count("project_material_requisition_item"));verifyNoInteractions(index,bpm,logs,events);
    }
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void requestsWithHistoricalPlanAreRejectedOnCreateAndUpdate(String owner){
        ProjectMaterialRequisitionSaveReqVO req=request(owner,"PROJECT".equals(owner)?200L:null);req.setPlanApprovalId(999L);
        assertTrue(assertThrows(ServiceException.class,()->service.createMaterialRequisition(7L,8L,req)).getMessage().contains("已取消关联计划"));assertEquals(0,count("project_material_requisition"));
        long id=create("PROJECT",200L);req.setId(id);List<Map<String,Object>> before=rows("project_material_requisition");
        assertTrue(assertThrows(ServiceException.class,()->service.updateMyMaterialRequisition(7L,req)).getMessage().contains("已取消关联计划"));assertEquals(before,rows("project_material_requisition"));
    }
    @Test void absentAndForeignTenantProjectsRejected(){
        assertThrows(ServiceException.class,()->create("PROJECT",999L));assertThrows(ServiceException.class,()->create("PROJECT",300L));assertEquals(0,count("project_material_requisition"));
    }
    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void originalDepartmentTenantAndOwnerRestrictionsRemain(String owner){
        long id=create(owner,"PROJECT".equals(owner)?200L:null);List<Map<String,Object>> before=rows("project_material_requisition");
        restrictDepartments(9L);assertNull(service.getMaterialRequisition(id));assertEquals(0,service.getMaterialRequisitionPage(new ProjectMaterialRequisitionPageReqVO()).getList().size());
        ProjectMaterialRequisitionSaveReqVO req=request(owner,"PROJECT".equals(owner)?200L:null);req.setId(id);
        assertThrows(ServiceException.class,()->service.updateMaterialRequisition(7L,req));
        restrictDepartments(8L);login(2L,7L);assertNull(service.getMaterialRequisition(id));assertThrows(ServiceException.class,()->service.updateMaterialRequisition(7L,req));
        login(1L,9L);assertThrows(ServiceException.class,()->service.updateMaterialRequisition(9L,req));
        assertEquals(before,rows("project_material_requisition"));
    }
    @ParameterizedTest @ValueSource(strings={"approved","confirmed"})
    void oldEffectiveChangePreservesAllRowsVersionsInventoryAndExternalCalls(String status){
        long id=create("PROJECT",200L);jdbc.update("UPDATE project_material_requisition SET plan_approval_id=999,approval_status=?,process_instance_id='old-process' WHERE id=?",status,id);
        List<Map<String,Object>> before=rows("project_material_requisition"),details=rows("project_material_requisition_item"),balances=rows("project_stock_balance"),materials=rows("project_material");
        clearInvocations(index,bpm,logs,events);
        ProjectMaterialRequisitionChangeReqVO req=new ProjectMaterialRequisitionChangeReqVO();req.setId(id);
        assertEquals("领料申请变更：已关闭生效单变更，追加领料请另建申请",assertThrows(ServiceException.class,()->service.changeMaterialRequisition(7L,req)).getMessage());
        assertEquals(before,rows("project_material_requisition"));assertEquals(details,rows("project_material_requisition_item"));assertEquals(balances,rows("project_stock_balance"));assertEquals(materials,rows("project_material"));assertEquals(0,count("project_stock_ledger"));
        verifyNoInteractions(index,bpm,logs,events);assertEquals(1,service.getMaterialRequisitionVersionChain(id).size());
    }
}
