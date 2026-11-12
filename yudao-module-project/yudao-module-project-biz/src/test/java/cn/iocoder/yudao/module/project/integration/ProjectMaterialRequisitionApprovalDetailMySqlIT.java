package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskDetailRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalCenterServiceImpl;
import cn.iocoder.yudao.module.project.service.approval.ProjectInboundReversalApprovalHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 当前审批中心源码→真实原单Mapper/Service/Assembler；BPM、AI与其他业务查询为外围替身。 */
class ProjectMaterialRequisitionApprovalDetailMySqlIT extends ProjectMaterialRequisitionOutboundQueryMySqlSupport {
    private BpmProcessInstanceService bpm;

    private ProjectApprovalCenterServiceImpl center() {
        ProjectApprovalCenterServiceImpl center=new ProjectApprovalCenterServiceImpl();
        set(center,"projectMaterialRequisitionMapper",headers);set(center,"materialRequisitionService",service);
        set(center,"materialResponseAssembler",responses);
        set(center,"projectCostApplyMapper",mock(ProjectCostApplyMapper.class));
        set(center,"projectPlanApprovalMapper",mock(ProjectPlanApprovalMapper.class));
        set(center,"projectAiAnalysisResultMapper",mock(ProjectAiAnalysisResultMapper.class));
        set(center,"inboundReversalHelper",mock(ProjectInboundReversalApprovalHelper.class));
        set(center,"bpmTaskService",mock(BpmTaskService.class));
        bpm=mock(BpmProcessInstanceService.class);when(bpm.getApprovalDetail(anyLong(),any())).thenReturn(new BpmApprovalDetailRespVO());
        set(center,"bpmProcessInstanceService",bpm);return center;
    }

    @ParameterizedTest @ValueSource(strings={"PROJECT","COMPANY"})
    void approvalDetailSurvivesRealApprovalAfterItsMaterialHeaderRead(String owner)throws Exception {
        batches();long id=create(owner,item(11,20,"30"));ProjectApprovalCenterServiceImpl center=center();
        trace.sql.clear();trace.pauseAfterHeader();
        ExecutorService executor=Executors.newSingleThreadExecutor(r->new Thread(r,"ph2032-approval-detail-reader"));
        Future<ProjectApprovalTaskDetailRespVO> pending=executor.submit(()->{
            login(1L,7L);
            try{return center.getTaskDetail(7L,"process-"+id,"task-032");}
            finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}
        });
        try {
            assertTrue(trace.headerRead.await(10,TimeUnit.SECONDS),"真实审批详情尚未读取原单");
            assertFalse(trace.headerReadInsideTransaction,"不得扩大原审批详情事务");
            assertEquals("processing",jdbc.queryForObject("SELECT approval_status FROM project_material_requisition WHERE id=?",String.class,id));
            service.approveMaterialRequisition(id,77L);
            assertEquals("confirmed",jdbc.queryForObject("SELECT approval_status FROM project_material_requisition WHERE id=?",String.class,id));
            assertEquals(2,count("project_stock_batch_consumption"));
            String committed=snapshot();trace.release();
            ProjectApprovalTaskDetailRespVO detail=pending.get(15,TimeUnit.SECONDS);
            assertEquals(id,detail.getApplication().getApplicationId());assertEquals("processing",detail.getApplication().getApprovalStatus());
            assertEquals(1,detail.getMaterialItems().size());ProjectMaterialRequisitionRespVO.Item item=detail.getMaterialItems().get(0);
            assertEquals(20L,item.getMaterialId());assertEquals(11L,item.getWarehouseId());assertEquals("材料20",item.getMaterialName());
            decimal("30",item.getQty());decimal("29970",item.getAmount());assertEquals(committed,snapshot());
            assertTrue(trace.sql.stream().filter(sql->sql.startsWith("ph2032-approval-detail-reader|"))
                    .noneMatch(sql->sql.contains("project_stock_batch")||sql.contains("project_stock_ledger")||sql.contains("project_cost_ledger")||sql.contains("project_company_cost")),"原审批详情仅组装明细，不查询出库摘要");
        } finally {trace.release();executor.shutdownNow();assertTrue(executor.awaitTermination(5,TimeUnit.SECONDS));}
    }

    @Test void approvalDetailStillRejectsSourceOutsideOriginalDepartment() {
        long id=create("COMPANY",item(11,20,"1"));ProjectApprovalCenterServiceImpl center=center();restrictDepartments(9L);trace.sql.clear();
        assertEquals("业务审批失败：申请不存在或无权访问",assertThrows(ServiceException.class,()->center.getTaskDetail(7L,"process-"+id,"task-032")).getMessage());
        verifyNoInteractions(bpm);assertTrue(trace.sql.stream().noneMatch(sql->sql.contains("project_material_requisition_item")||sql.contains("project_stock_batch")));
    }
}
