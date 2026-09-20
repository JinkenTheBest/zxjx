package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectReworkAiAnalysisListenerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReworkAiAnalysisListener listener;
    @InjectMocks
    private ProjectAiTaskExecutorServiceImpl taskExecutorService;

    @Mock
    private ProjectAiAnalysisTaskMapper projectAiAnalysisTaskMapper;
    @Mock
    private ProjectAiAnalysisService projectAiAnalysisService;

    @Test
    void testProjectReworkSubmittedEvent_exposesIds() {
        ProjectReworkSubmittedEvent event = new ProjectReworkSubmittedEvent(100L, 200L);

        assertEquals(100L, event.getProjectId());
        assertEquals(200L, event.getReworkId());
    }

    @Test
    void testOnReworkSubmitted_runsAfterCommit() throws NoSuchMethodException {
        Method method = ProjectReworkAiAnalysisListener.class
                .getDeclaredMethod("onReworkSubmitted", ProjectReworkSubmittedEvent.class);

        TransactionalEventListener annotation = method.getAnnotation(TransactionalEventListener.class);
        assertNotNull(annotation);
        assertEquals(TransactionPhase.AFTER_COMMIT, annotation.phase());
        Transactional transactional = method.getAnnotation(Transactional.class);
        assertNotNull(transactional);
        assertEquals(Propagation.REQUIRES_NEW, transactional.propagation());
    }

    @Test
    void testOnReworkSubmitted_onlyQueuesExecutablePendingTask() {
        listener.onReworkSubmitted(new ProjectReworkSubmittedEvent(100L, 200L));

        ArgumentCaptor<ProjectAiTaskCreateReqVO> captor = ArgumentCaptor.forClass(ProjectAiTaskCreateReqVO.class);
        verify(projectAiAnalysisService).createTask(captor.capture());
        assertEquals(ProjectBizTypeConstants.PROJECT, captor.getValue().getBizType());
        assertEquals(100L, captor.getValue().getBizId());
        assertEquals("project_summary_rw_5k", captor.getValue().getTriggerType());
        verifyNoMoreInteractions(projectAiAnalysisService);
    }

    @Test
    void testOnReworkSubmitted_usesDistinctTriggerForEachRework() {
        listener.onReworkSubmitted(new ProjectReworkSubmittedEvent(100L, 200L));
        listener.onReworkSubmitted(new ProjectReworkSubmittedEvent(100L, 201L));

        ArgumentCaptor<ProjectAiTaskCreateReqVO> captor = ArgumentCaptor.forClass(ProjectAiTaskCreateReqVO.class);
        verify(projectAiAnalysisService, org.mockito.Mockito.times(2)).createTask(captor.capture());
        assertEquals("project_summary_rw_5k", captor.getAllValues().get(0).getTriggerType());
        assertEquals("project_summary_rw_5l", captor.getAllValues().get(1).getTriggerType());
    }

    @Test
    void testOnReworkSubmitted_queueFailureDoesNotEscapeAfterCommit() {
        doThrow(new IllegalStateException("queue failed")).when(projectAiAnalysisService)
                .createTask(org.mockito.ArgumentMatchers.any(ProjectAiTaskCreateReqVO.class));

        assertDoesNotThrow(() -> listener.onReworkSubmitted(new ProjectReworkSubmittedEvent(100L, 200L)));
    }

    @Test
    void testQueuedReworkTask_analysisFailureIsPersistedByExecutor() {
        listener.onReworkSubmitted(new ProjectReworkSubmittedEvent(100L, 200L));
        ProjectAiAnalysisTaskDO task = task(12L, 100L, "project_summary_rw_5k");
        when(projectAiAnalysisTaskMapper.selectPendingList(eq(1))).thenReturn(Collections.singletonList(task));
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(12L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        doThrow(new IllegalStateException("AI failed"))
                .when(projectAiAnalysisService).analyzeProject(eq(100L), eq("rw_5k"));

        ProjectAiTaskExecuteResult result = taskExecutorService.executePendingTasks(1);

        assertEquals(1, result.getFailedCount());
        verify(projectAiAnalysisService).markTaskFailed(eq(12L), contains("AI failed"));
    }

    private ProjectAiAnalysisTaskDO task(Long id, Long projectId, String triggerType) {
        return ProjectAiAnalysisTaskDO.builder()
                .id(id)
                .taskNo("AI-project-" + projectId + "-" + triggerType)
                .bizType(ProjectBizTypeConstants.PROJECT)
                .bizId(projectId)
                .triggerType(triggerType)
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build();
    }

}
