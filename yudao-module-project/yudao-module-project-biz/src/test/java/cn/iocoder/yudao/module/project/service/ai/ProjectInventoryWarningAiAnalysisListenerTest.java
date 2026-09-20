package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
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

class ProjectInventoryWarningAiAnalysisListenerTest extends BaseMockitoUnitTest {

    private static final String BIZ_TYPE_INVENTORY = "inventory";

    @InjectMocks
    private ProjectInventoryWarningAiAnalysisListener listener;
    @InjectMocks
    private ProjectAiTaskExecutorServiceImpl taskExecutorService;

    @Mock
    private ProjectAiAnalysisTaskMapper projectAiAnalysisTaskMapper;
    @Mock
    private ProjectAiAnalysisService projectAiAnalysisService;

    @Test
    void testProjectInventoryWarningEvent_exposesMaterialId() {
        ProjectInventoryWarningEvent event = new ProjectInventoryWarningEvent(300L);

        assertEquals(300L, event.getMaterialId());
    }

    @Test
    void testOnInventoryWarning_runsAfterCommit() throws NoSuchMethodException {
        Method method = ProjectInventoryWarningAiAnalysisListener.class
                .getDeclaredMethod("onInventoryWarning", ProjectInventoryWarningEvent.class);

        TransactionalEventListener annotation = method.getAnnotation(TransactionalEventListener.class);
        assertNotNull(annotation);
        assertEquals(TransactionPhase.AFTER_COMMIT, annotation.phase());
        Transactional transactional = method.getAnnotation(Transactional.class);
        assertNotNull(transactional);
        assertEquals(Propagation.REQUIRES_NEW, transactional.propagation());
    }

    @Test
    void testOnInventoryWarning_onlyQueuesExecutablePendingTask() {
        listener.onInventoryWarning(new ProjectInventoryWarningEvent(300L));

        ArgumentCaptor<ProjectAiTaskCreateReqVO> captor = ArgumentCaptor.forClass(ProjectAiTaskCreateReqVO.class);
        verify(projectAiAnalysisService).createTask(captor.capture());
        assertEquals(BIZ_TYPE_INVENTORY, captor.getValue().getBizType());
        assertEquals(300L, captor.getValue().getBizId());
        assertEquals("inventory_warning", captor.getValue().getTriggerType());
        verifyNoMoreInteractions(projectAiAnalysisService);
    }

    @Test
    void testOnInventoryWarning_queueFailureDoesNotEscapeAfterCommit() {
        doThrow(new IllegalStateException("queue failed")).when(projectAiAnalysisService)
                .createTask(org.mockito.ArgumentMatchers.any(ProjectAiTaskCreateReqVO.class));

        assertDoesNotThrow(() -> listener.onInventoryWarning(new ProjectInventoryWarningEvent(300L)));
    }

    @Test
    void testQueuedInventoryTask_analysisFailureIsPersistedByExecutor() {
        listener.onInventoryWarning(new ProjectInventoryWarningEvent(300L));
        ProjectAiAnalysisTaskDO task = ProjectAiAnalysisTaskDO.builder()
                .id(13L)
                .taskNo("AI-inventory-300-inventory_warning")
                .bizType(BIZ_TYPE_INVENTORY)
                .bizId(300L)
                .triggerType("inventory_warning")
                .status(ProjectAiTaskStatusEnum.PENDING.getStatus())
                .build();
        when(projectAiAnalysisTaskMapper.selectPendingList(eq(1))).thenReturn(Collections.singletonList(task));
        when(projectAiAnalysisTaskMapper.updateStatusByIdAndStatus(eq(13L),
                eq(ProjectAiTaskStatusEnum.PENDING.getStatus()), eq(ProjectAiTaskStatusEnum.RUNNING.getStatus())))
                .thenReturn(1);
        doThrow(new IllegalStateException("AI failed"))
                .when(projectAiAnalysisService).analyzeInventory(eq(300L));

        ProjectAiTaskExecuteResult result = taskExecutorService.executePendingTasks(1);

        assertEquals(1, result.getFailedCount());
        verify(projectAiAnalysisService).markTaskFailed(eq(13L), contains("AI failed"));
    }

}
