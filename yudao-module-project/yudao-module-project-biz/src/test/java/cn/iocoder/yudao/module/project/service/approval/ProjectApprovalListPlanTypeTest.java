package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import org.springframework.beans.BeanWrapperImpl;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectApprovalListPlanTypeTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectApprovalCenterServiceImpl service;
    @Mock private BpmTaskService bpmTaskService;
    @Mock private ProjectApplicationProcessConfigService config;
    @Mock private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @Mock private ProjectCostApplyMapper projectCostApplyMapper;
    @Mock private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Mock private ProjectStockCostAdjustmentApprovalHelper stockCostHelper;
    @Mock private ProjectInboundReversalApprovalHelper inboundReversalHelper;

    @Test void todoListPreservesPlanSubtypeWithoutChangingApplicationType() { check(false); }
    @Test void doneListPreservesPlanSubtypeWithoutChangingApplicationType() { check(true); }

    private void check(boolean done) {
        ProjectApprovalTaskPageReqVO req = new ProjectApprovalTaskPageReqVO();
        req.setPageNo(1); req.setPageSize(10); req.setApplicationType("plan_approval");
        when(config.getPlanApprovalProcessKey()).thenReturn("plan_flow");
        for (String type : Arrays.asList("purchase", "采购", "outsourcing", null)) {
            when(projectPlanApprovalMapper.selectByProcessInstanceId("process-1"))
                    .thenReturn(ProjectPlanApprovalDO.builder().id(20L).planType(type)
                            .planNo("申请20").status("processing").processInstanceId("process-1").build());
            PageResult<ProjectApprovalTaskRespVO> result;
            if (done) {
                HistoricTaskInstance task = mock(HistoricTaskInstance.class);
                when(task.getId()).thenReturn("task-1");
                when(task.getProcessInstanceId()).thenReturn("process-1");
                when(task.getTaskLocalVariables()).thenReturn(Collections.emptyMap());
                when(bpmTaskService.getTaskDonePage(eq(10L), any())).thenReturn(new PageResult<>(Collections.singletonList(task), 1L));
                result = service.getDoneTaskPage(10L, req);
            } else {
                Task task = mock(Task.class);
                when(task.getId()).thenReturn("task-1");
                when(task.getProcessInstanceId()).thenReturn("process-1");
                when(bpmTaskService.getTaskTodoPage(eq(10L), any())).thenReturn(new PageResult<>(Collections.singletonList(task), 1L));
                result = service.getTodoTaskPage(10L, req);
            }
            assertEquals(1L, result.getTotal());
            ProjectApprovalTaskRespVO row = result.getList().get(0);
            assertEquals("plan_approval", row.getApplicationType());
            assertEquals(20L, row.getApplicationId());
            assertEquals(type, new BeanWrapperImpl(row).getPropertyValue("planType"));
        }
    }
}
