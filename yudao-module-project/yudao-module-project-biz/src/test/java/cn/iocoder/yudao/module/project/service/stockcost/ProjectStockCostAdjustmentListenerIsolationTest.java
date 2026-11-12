package cn.iocoder.yudao.module.project.service.stockcost;
import cn.iocoder.yudao.module.project.service.approval.*;

import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationListener;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** 只隔离新业务前缀；保留旧numeric业务键在共享流程上的分派行为。 */
class ProjectStockCostAdjustmentListenerIsolationTest {
    @ParameterizedTest @ValueSource(ints={2,3})
    void newPrefixNeverDispatchesToOldServicesButNumericStillDoes(int status) {
        ProjectApplicationApprovalService applications=mock(ProjectApplicationApprovalService.class);
        ProjectPlanApprovalService plans=mock(ProjectPlanApprovalService.class);
        ProjectApplicationProcessConfigService config=mock(ProjectApplicationProcessConfigService.class);
        when(config.matchesCostApplyProcessKey("shared")).thenReturn(true);
        when(config.matchesMaterialRequisitionProcessKey("shared")).thenReturn(true);
        when(config.matchesPlanApprovalProcessKey("shared")).thenReturn(true);
        ProjectCostApplyApprovalEventListener cost=new ProjectCostApplyApprovalEventListener();
        ProjectMaterialRequisitionApprovalEventListener material=new ProjectMaterialRequisitionApprovalEventListener();
        ProjectPlanApprovalEventListener plan=new ProjectPlanApprovalEventListener();
        ReflectionTestUtils.setField(cost,"projectApplicationApprovalService",applications);
        ReflectionTestUtils.setField(material,"projectApplicationApprovalService",applications);
        ReflectionTestUtils.setField(plan,"projectPlanApprovalService",plans);
        for(ApplicationListener<BpmProcessInstanceStatusEvent> listener:java.util.Arrays.asList(cost,material,plan)) {
            ReflectionTestUtils.setField(listener,"projectApplicationProcessConfigService",config);
            listener.onApplicationEvent(event("stock_cost_adjustment:123",status));
        }
        verifyNoInteractions(applications,plans);
        for(ApplicationListener<BpmProcessInstanceStatusEvent> listener:java.util.Arrays.asList(cost,material,plan))
            listener.onApplicationEvent(event("123",status));
        if(status==2){verify(applications).approveCostApply("pi",30L,"意见");verify(applications).approveMaterialRequisition("pi",30L,"意见");verify(plans).approvePlanApproval("pi",30L,"意见");}
        else {verify(applications).rejectCostApply("pi",30L,"意见");verify(applications).rejectMaterialRequisition("pi",30L,"意见");verify(plans).rejectPlanApproval("pi",30L,"意见");}
    }
    private BpmProcessInstanceStatusEvent event(String key,int status){return new BpmProcessInstanceStatusEvent(this).setBusinessKey(key).setProcessDefinitionKey("shared").setId("pi").setStatus(status).setOperatorUserId(30L).setOriginalReason("意见");}
}
