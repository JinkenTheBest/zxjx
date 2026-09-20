package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiFeedbackRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiFeedbackSubmitReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiFeedbackDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiFeedbackMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_FEEDBACK_TYPE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RESULT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiFeedbackServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiFeedbackServiceImpl projectAiFeedbackService;

    @Mock
    private ProjectAiAnalysisResultMapper projectAiAnalysisResultMapper;
    @Mock
    private ProjectAiFeedbackMapper projectAiFeedbackMapper;

    @Test
    void testSubmitFeedback_successCopiesResultContextAndUser() {
        Long resultId = 20L;
        Long loginUserId = 99L;
        ProjectAiAnalysisResultDO result = ProjectAiAnalysisResultDO.builder()
                .id(resultId)
                .taskId(10L)
                .bizType("project")
                .bizId(1001L)
                .build();
        when(projectAiAnalysisResultMapper.selectById(eq(resultId))).thenReturn(result);
        doAnswer(invocation -> {
            ProjectAiFeedbackDO feedback = invocation.getArgument(0);
            feedback.setId(30L);
            return 1;
        }).when(projectAiFeedbackMapper).insert(any(ProjectAiFeedbackDO.class));

        Long feedbackId = projectAiFeedbackService.submitFeedback(loginUserId, new ProjectAiFeedbackSubmitReqVO()
                .setResultId(resultId)
                .setFeedbackType("correct")
                .setFeedbackContent("Need to add invoice evidence"));

        assertEquals(30L, feedbackId);
        ArgumentCaptor<ProjectAiFeedbackDO> feedbackCaptor = ArgumentCaptor.forClass(ProjectAiFeedbackDO.class);
        verify(projectAiFeedbackMapper).insert(feedbackCaptor.capture());
        assertEquals(resultId, feedbackCaptor.getValue().getResultId());
        assertEquals(10L, feedbackCaptor.getValue().getTaskId());
        assertEquals("project", feedbackCaptor.getValue().getBizType());
        assertEquals(1001L, feedbackCaptor.getValue().getBizId());
        assertEquals("correct", feedbackCaptor.getValue().getFeedbackType());
        assertEquals("Need to add invoice evidence", feedbackCaptor.getValue().getFeedbackContent());
        assertEquals(loginUserId, feedbackCaptor.getValue().getFeedbackUserId());
    }

    @Test
    void testSubmitFeedback_resultNotExists() {
        ProjectAiFeedbackSubmitReqVO reqVO = new ProjectAiFeedbackSubmitReqVO()
                .setResultId(20L)
                .setFeedbackType("adopt");

        assertServiceException(() -> projectAiFeedbackService.submitFeedback(99L, reqVO), AI_RESULT_NOT_EXISTS);
        verify(projectAiFeedbackMapper, never()).insert(any(ProjectAiFeedbackDO.class));
    }

    @Test
    void testSubmitFeedback_typeInvalid() {
        ProjectAiFeedbackSubmitReqVO reqVO = new ProjectAiFeedbackSubmitReqVO()
                .setResultId(20L)
                .setFeedbackType("maybe");

        assertServiceException(() -> projectAiFeedbackService.submitFeedback(99L, reqVO), AI_FEEDBACK_TYPE_INVALID);
        verify(projectAiAnalysisResultMapper, never()).selectById(any());
        verify(projectAiFeedbackMapper, never()).insert(any(ProjectAiFeedbackDO.class));
    }

    @Test
    void testGetFeedbackList_success() {
        Long resultId = 20L;
        when(projectAiAnalysisResultMapper.selectById(eq(resultId))).thenReturn(ProjectAiAnalysisResultDO.builder()
                .id(resultId)
                .build());
        ProjectAiFeedbackDO first = ProjectAiFeedbackDO.builder()
                .id(31L)
                .resultId(resultId)
                .taskId(10L)
                .bizType("project")
                .bizId(1001L)
                .feedbackType("adopt")
                .feedbackContent("Useful")
                .feedbackUserId(99L)
                .build();
        first.setCreateTime(LocalDateTime.of(2026, 7, 2, 9, 0));
        ProjectAiFeedbackDO second = ProjectAiFeedbackDO.builder()
                .id(30L)
                .resultId(resultId)
                .taskId(10L)
                .bizType("project")
                .bizId(1001L)
                .feedbackType("ignore")
                .feedbackContent("Not relevant")
                .feedbackUserId(88L)
                .build();
        second.setCreateTime(LocalDateTime.of(2026, 7, 2, 8, 0));
        when(projectAiFeedbackMapper.selectListByResultId(eq(resultId))).thenReturn(Arrays.asList(first, second));

        List<ProjectAiFeedbackRespVO> result = projectAiFeedbackService.getFeedbackList(resultId);

        assertEquals(2, result.size());
        assertEquals(31L, result.get(0).getId());
        assertEquals("adopt", result.get(0).getFeedbackType());
        assertEquals(99L, result.get(0).getFeedbackUserId());
        assertEquals(LocalDateTime.of(2026, 7, 2, 9, 0), result.get(0).getCreateTime());
        assertEquals(30L, result.get(1).getId());
        assertEquals("ignore", result.get(1).getFeedbackType());
    }

    @Test
    void testGetFeedbackList_resultNotExists() {
        assertServiceException(() -> projectAiFeedbackService.getFeedbackList(20L), AI_RESULT_NOT_EXISTS);
        verify(projectAiFeedbackMapper, never()).selectListByResultId(any());
    }

}
