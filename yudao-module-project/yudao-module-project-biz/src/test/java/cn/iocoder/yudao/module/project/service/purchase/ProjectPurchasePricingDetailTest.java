package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRespVO;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalCenterServiceImpl;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ProjectPurchasePricingDetailTest {
    private ProjectApprovalCenterServiceImpl center;
    private ProjectPurchasePricingService pricing;
    private BpmApprovalDetailRespVO detail;

    @BeforeEach void setUp() {
        center = new ProjectApprovalCenterServiceImpl();
        inject("projectCostApplyMapper", ProjectCostApplyMapper.class);
        inject("projectMaterialRequisitionMapper", ProjectMaterialRequisitionMapper.class);
        ProjectPlanApprovalMapper plans = inject("projectPlanApprovalMapper", ProjectPlanApprovalMapper.class);
        when(plans.selectByProcessInstanceId("instance")).thenReturn(ProjectPlanApprovalDO.builder()
                .id(10L).planType("purchase").status("processing").processInstanceId("instance").build());
        inject("bpmTaskService", BpmTaskService.class);
        inject("purchaseItemService", ProjectPlanPurchaseItemService.class);
        pricing = inject("purchasePricingService", ProjectPurchasePricingService.class);
        BpmProcessInstanceService instances = inject("bpmProcessInstanceService", BpmProcessInstanceService.class);
        detail = new BpmApprovalDetailRespVO();
        when(instances.getApprovalDetail(eq(1L), any())).thenReturn(detail);
    }

    @Test void currentTodoUsesServerPricingAuthorization() {
        detail.setTodoTask(new BpmTaskRespVO().setId("current"));
        when(pricing.canPricePurchase(1L,"current","instance")).thenReturn(true);
        assertTrue(center.getTaskDetail(1L,"instance","current").getCanPricePurchase());
        verify(pricing).canPricePurchase(1L,"current","instance");
    }
    @Test void historicalTaskCannotBorrowAnotherCurrentTodoPermission() {
        detail.setTodoTask(new BpmTaskRespVO().setId("current"));
        assertFalse(center.getTaskDetail(1L,"instance","done").getCanPricePurchase());
        verifyNoInteractions(pricing);
    }
    @Test void completedDetailAlwaysFalse() {
        assertFalse(center.getTaskDetail(1L,"instance","done").getCanPricePurchase());
        verifyNoInteractions(pricing);
    }
    @Test void ordinaryCurrentTodoRemainsReadOnly() {
        detail.setTodoTask(new BpmTaskRespVO().setId("current"));
        assertFalse(center.getTaskDetail(1L,"instance","current").getCanPricePurchase());
        verify(pricing).canPricePurchase(1L,"current","instance");
    }
    private <T> T inject(String field,Class<T> type) {
        T value=mock(type); ReflectionTestUtils.setField(center,field,value); return value;
    }
}
