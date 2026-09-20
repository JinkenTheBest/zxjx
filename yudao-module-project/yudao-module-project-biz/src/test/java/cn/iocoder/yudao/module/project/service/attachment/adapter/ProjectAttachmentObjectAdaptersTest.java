package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.technical.ProjectTechnicalPrepareMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

class ProjectAttachmentObjectAdaptersTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAttachmentProcessTaskAdapter processTaskAdapter;
    @InjectMocks
    private ProjectAttachmentTechnicalPrepareAdapter technicalPrepareAdapter;
    @InjectMocks
    private ProjectAttachmentDispatchHistoryAdapter dispatchHistoryAdapter;
    @InjectMocks
    private ProjectAttachmentCostApplyAdapter costApplyAdapter;
    @InjectMocks
    private ProjectAttachmentMaterialRequisitionAdapter materialRequisitionAdapter;
    @InjectMocks
    private ProjectAttachmentProductInboundAdapter productInboundAdapter;
    @InjectMocks
    private ProjectAttachmentProductOutboundAdapter productOutboundAdapter;
    @InjectMocks
    private ProjectAttachmentPlanApprovalAdapter planApprovalAdapter;

    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectTechnicalPrepareMapper technicalPrepareMapper;
    @Mock
    private ProjectDispatchHistoryMapper dispatchHistoryMapper;
    @Mock
    private ProjectCostApplyMapper costApplyMapper;
    @Mock
    private ProjectMaterialRequisitionMapper materialRequisitionMapper;
    @Mock
    private ProjectProductInboundMapper productInboundMapper;
    @Mock
    private ProjectProductOutboundMapper productOutboundMapper;
    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;

    @Test
    void testProcessTaskAdapter() {
        when(processTaskMapper.selectById(1L)).thenReturn(ProjectProcessTaskDO.builder().projectId(101L).build());

        assertEquals("project_process_task", processTaskAdapter.getObjectCode());
        assertEquals(101L, processTaskAdapter.findProjectId(1L));
        assertNull(processTaskAdapter.findProjectId(404L));
    }

    @Test
    void testTechnicalPrepareAdapter() {
        when(technicalPrepareMapper.selectById(2L)).thenReturn(ProjectTechnicalPrepareDO.builder().projectId(102L).build());

        assertEquals("project_technical_prepare", technicalPrepareAdapter.getObjectCode());
        assertEquals(102L, technicalPrepareAdapter.findProjectId(2L));
        assertNull(technicalPrepareAdapter.findProjectId(404L));
    }

    @Test
    void testDispatchHistoryAdapter() {
        when(dispatchHistoryMapper.selectById(3L)).thenReturn(ProjectDispatchHistoryDO.builder().projectId(103L).build());

        assertEquals("project_dispatch_history", dispatchHistoryAdapter.getObjectCode());
        assertEquals(103L, dispatchHistoryAdapter.findProjectId(3L));
        assertNull(dispatchHistoryAdapter.findProjectId(404L));
    }

    @Test
    void testCostApplyAdapter() {
        when(costApplyMapper.selectById(4L)).thenReturn(ProjectCostApplyDO.builder().projectId(104L).build());

        assertEquals("project_cost_apply", costApplyAdapter.getObjectCode());
        assertEquals(104L, costApplyAdapter.findProjectId(4L));
        assertNull(costApplyAdapter.findProjectId(404L));
    }

    @Test
    void testMaterialRequisitionAdapter() {
        when(materialRequisitionMapper.selectById(5L))
                .thenReturn(ProjectMaterialRequisitionDO.builder().projectId(105L).build());

        assertEquals("project_material_requisition", materialRequisitionAdapter.getObjectCode());
        assertEquals(105L, materialRequisitionAdapter.findProjectId(5L));
        assertNull(materialRequisitionAdapter.findProjectId(404L));
    }

    @Test
    void testProductInboundAdapter() {
        when(productInboundMapper.selectById(6L)).thenReturn(ProjectProductInboundDO.builder().projectId(106L).build());

        assertEquals("project_product_inbound", productInboundAdapter.getObjectCode());
        assertEquals(106L, productInboundAdapter.findProjectId(6L));
        assertNull(productInboundAdapter.findProjectId(404L));
    }

    @Test
    void testProductOutboundAdapter() {
        when(productOutboundMapper.selectById(7L)).thenReturn(ProjectProductOutboundDO.builder().projectId(107L).build());

        assertEquals("project_product_outbound", productOutboundAdapter.getObjectCode());
        assertEquals(107L, productOutboundAdapter.findProjectId(7L));
        assertNull(productOutboundAdapter.findProjectId(404L));
    }

    @Test
    void testPlanApprovalAdapter() {
        when(planApprovalMapper.selectById(8L)).thenReturn(ProjectPlanApprovalDO.builder().projectId(108L).build());

        assertEquals("project_plan_approval", planApprovalAdapter.getObjectCode());
        assertEquals(108L, planApprovalAdapter.findProjectId(8L));
        assertNull(planApprovalAdapter.findProjectId(404L));
    }

}
