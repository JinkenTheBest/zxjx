package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiTaskLifecycleCoordinatorTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiTaskLifecycleCoordinator coordinator;

    @Mock private ProjectAiAnalysisTaskMapper taskMapper;
    @Mock private ProjectAiAnalysisResultMapper resultMapper;
    @Mock private ProjectBaseMapper projectBaseMapper;
    @Mock private ProjectCostApplyMapper costApplyMapper;
    @Mock private ProjectMaterialRequisitionMapper requisitionMapper;
    @Mock private ProjectMaterialMapper materialMapper;

    @Test
    void createTask_reusesTaskNoAfterProjectRowLock() {
        when(projectBaseMapper.selectByIdForUpdate(eq(1001L)))
                .thenReturn(ProjectBaseDO.builder().id(1001L).build());
        when(taskMapper.selectByTaskNo(eq("AI-project-1001-manual")))
                .thenReturn(ProjectAiAnalysisTaskDO.builder().id(88L).build());

        Long taskId = coordinator.createTask(new ProjectAiTaskCreateReqVO()
                .setBizType("project").setBizId(1001L).setTriggerType("manual"));

        assertEquals(88L, taskId);
        verify(projectBaseMapper).selectByIdForUpdate(1001L);
        verify(taskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void createTask_nonProjectUsesNormalVisibilityReadAndInsertsPendingTask() {
        when(costApplyMapper.selectById(eq(2001L)))
                .thenReturn(ProjectCostApplyDO.builder().id(2001L).build());
        doAnswer(invocation -> {
            invocation.getArgument(0, ProjectAiAnalysisTaskDO.class).setId(99L);
            return 1;
        }).when(taskMapper).insert(any(ProjectAiAnalysisTaskDO.class));

        Long taskId = coordinator.createTask(new ProjectAiTaskCreateReqVO()
                .setBizType("cost_apply").setBizId(2001L).setTriggerType("submit"));

        assertEquals(99L, taskId);
        verify(costApplyMapper).selectById(2001L);
        verify(projectBaseMapper, never()).selectByIdForUpdate(any());
        ArgumentCaptor<ProjectAiAnalysisTaskDO> captor = ArgumentCaptor.forClass(ProjectAiAnalysisTaskDO.class);
        verify(taskMapper).insert(captor.capture());
        assertEquals(ProjectAiTaskStatusEnum.PENDING.getStatus(), captor.getValue().getStatus());
    }

    @Test
    void createTask_rejectsInvisibleProjectBeforeTaskMapper() {
        assertServiceException(() -> coordinator.createTask(new ProjectAiTaskCreateReqVO()
                .setBizType("project").setBizId(1001L).setTriggerType("manual")), PROJECT_NOT_EXISTS);
        verify(taskMapper, never()).selectByTaskNo(any());
        verify(taskMapper, never()).insert(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void completeTask_insertsResultAndMarksTaskSuccessful() {
        when(taskMapper.selectById(eq(77L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(77L).bizType("project").bizId(1001L)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus()).build());
        doAnswer(invocation -> {
            invocation.getArgument(0, ProjectAiAnalysisResultDO.class).setId(101L);
            return 1;
        }).when(resultMapper).insert(any(ProjectAiAnalysisResultDO.class));

        Long resultId = coordinator.completeTask(77L, new ProjectAiAnalysisCompleteReqVO()
                .setRiskLevel("low").setSummary("ok"));

        assertEquals(101L, resultId);
        verify(resultMapper).insert(any(ProjectAiAnalysisResultDO.class));
        verify(taskMapper).updateById(any(ProjectAiAnalysisTaskDO.class));
    }

    @Test
    void markTaskFailed_updatesTaskWithoutCreatingResult() {
        when(taskMapper.selectById(eq(78L))).thenReturn(ProjectAiAnalysisTaskDO.builder()
                .id(78L).status(ProjectAiTaskStatusEnum.RUNNING.getStatus()).build());

        coordinator.markTaskFailed(78L, "timeout");

        verify(taskMapper).updateById(any(ProjectAiAnalysisTaskDO.class));
        verify(resultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
    }
}
