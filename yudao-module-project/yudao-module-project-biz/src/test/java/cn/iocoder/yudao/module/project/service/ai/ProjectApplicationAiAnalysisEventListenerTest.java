package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class ProjectApplicationAiAnalysisEventListenerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectApplicationAiAnalysisEventListener listener;

    @Mock
    private ProjectAiAnalysisService projectAiAnalysisService;

    @Test
    void testOnApplicationSubmitted_costApplyAnalyzesCostApply() {
        listener.onApplicationSubmitted(new ProjectApplicationSubmittedEvent(ProjectBizTypeConstants.COST_APPLY, 10L));

        verify(projectAiAnalysisService).analyzeCostApply(10L);
    }

    @Test
    void testOnApplicationSubmitted_materialRequisitionAnalyzesRequisition() {
        listener.onApplicationSubmitted(new ProjectApplicationSubmittedEvent(
                ProjectBizTypeConstants.MATERIAL_REQUISITION, 20L));

        verify(projectAiAnalysisService).analyzeMaterialRequisition(20L);
    }

    @Test
    void testOnApplicationSubmitted_aiFailureDoesNotThrow() {
        doThrow(new IllegalStateException("AI failed")).when(projectAiAnalysisService).analyzeCostApply(10L);

        assertDoesNotThrow(() -> listener.onApplicationSubmitted(
                new ProjectApplicationSubmittedEvent(ProjectBizTypeConstants.COST_APPLY, 10L)));
    }

    @Test
    void testOnApplicationSubmitted_unknownBizTypeDoesNothing() {
        listener.onApplicationSubmitted(new ProjectApplicationSubmittedEvent("unknown", 30L));

        verifyNoInteractions(projectAiAnalysisService);
    }

}
