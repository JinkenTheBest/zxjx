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

class ProjectOpenedAiAnalysisListenerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectOpenedAiAnalysisListener listener;
    @InjectMocks
    private ProjectAiTaskExecutorServiceImpl taskExecutorService;

    @Mock
    private ProjectAiAnalysisTaskMapper projectAiAnalysisTaskMapper;
    @Mock
    private ProjectAiAnalysisService projectAiAnalysisService;

    @Test
    void testProjectOpenedEvent_exposesProjectId() {
        ProjectOpenedEvent event = new ProjectOpenedEvent(100L);

        assertEquals(100L, event.getProjectId());
    }

    @Test
    void testOnProjectOpened_runsAfterCommit() throws NoSuchMethodException {
        Method method = ProjectOpenedAiAnalysisListener.class
                .getDeclaredMethod("onProjectOpened", ProjectOpenedEvent.class);

        TransactionalEventListener annotation = method.getAnnotation(TransactionalEventListener.class);
        assertNotNull(annotation);
        assertEquals(TransactionPhase.AFTER_COMMIT, annotation.phase());
        Transactional transactional = method.getAnnotation(Transactional.class);
        assertNotNull(transactional);
        assertEquals(Propagation.REQUIRES_NEW, transactional.propagation());
    }

    @Test
    void testOnProjectOpened_onlyQueuesExecutablePendingTask() {
        listener.onProjectOpened(new ProjectOpenedEvent(100L));

        ArgumentCaptor<ProjectAiTaskCreateReqVO> captor = ArgumentCaptor.forClass(ProjectAiTaskCreateReqVO.class);
        verify(projectAiAnalysisService).createTask(captor.capture());
        assertEquals(ProjectBizTypeConstants.PROJECT, captor.getValue().getBizType());
        assertEquals(100L, captor.getValue().getBizId());
        assertEquals("project_summary_opened", captor.getValue().getTriggerType());
        verifyNoMoreInteractions(projectAiAnalysisService);
    }

    @Test
    void testOnProjectOpened_queueFailureDoesNotEscapeAfterCommit() {
        doThrow(new IllegalStateException("queue failed")).when(projectAiAnalysisService)
                .createTask(org.mockito.ArgumentMatchers.any(ProjectAiTaskCreateReqVO.class));

        assertDoesNotThrow(() -> listener.onProjectOpened(new ProjectOpenedEvent(100L)));
    }

    @Test
    void testQueuedProjectOpenedTask_analysisFailureIsPersistedByExecutor() {
        listener.onProjectOpened(new ProjectOpenedEvent(100L));
        ProjectAiAnalysisTaskDO task = task(11L, 100L, "project_summary_opened");
        when(projectAiAnalysisTaskMapper.selectPendingList(eq(1))).thenReturn(Collections.singletonList(task));
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(11L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        doThrow(new IllegalStateException("AI failed"))
                .when(projectAiAnalysisService).analyzeProject(eq(100L), eq("opened"));

        ProjectAiTaskExecuteResult result = taskExecutorService.executePendingTasks(1);

        assertEquals(1, result.getFailedCount());
        verify(projectAiAnalysisService).markTaskFailed(eq(11L), contains("AI failed"));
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
