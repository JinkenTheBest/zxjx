package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectKnowledgeChatResultDTO;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectKnowledgeChatServiceImplTest {

    private final ProjectKnowledgeRetrievalService retrievalService = mock(ProjectKnowledgeRetrievalService.class);
    private final ProjectQwenChatProvider chatProvider = mock(ProjectQwenChatProvider.class);
    private final ProjectKnowledgeChatService service = new ProjectKnowledgeChatServiceImpl(retrievalService, chatProvider);

    @Test
    void testChat_emptyAuthorizedEvidenceReturnsExplicitEmptyResultWithoutModelCall() {
        when(retrievalService.retrieve("question", Collections.singletonList(1001L), 5))
                .thenReturn(Collections.emptyList());

        ProjectKnowledgeChatResultDTO result = service.chat("question", Collections.singletonList(1001L), 5);

        assertFalse(result.getEvidenceAvailable());
        assertTrue(result.getAnswer().contains("no accessible evidence"));
        assertTrue(result.getCitations().isEmpty());
        verify(chatProvider, never()).answer(any(), any());
    }

    @Test
    void testChat_citationsAreExactlyTheAccessibleRetrievedChunks() {
        ProjectAiVectorSearchRespDTO evidence = new ProjectAiVectorSearchRespDTO()
                .setId(31L).setDocumentId(21L).setProjectId(1001L).setContent("approved evidence");
        when(retrievalService.retrieve("question", Collections.singletonList(1001L), 5))
                .thenReturn(Collections.singletonList(evidence));
        when(chatProvider.answer(eq("question"), any())).thenReturn("answer [1]");

        ProjectKnowledgeChatResultDTO result = service.chat("question", Collections.singletonList(1001L), 5);

        assertTrue(result.getEvidenceAvailable());
        assertEquals("answer [1]", result.getAnswer());
        assertEquals(Collections.singletonList(evidence), result.getCitations());
    }

    @Test
    void testChat_rejectsMissingOrOutOfRangeModelCitations() {
        ProjectAiVectorSearchRespDTO evidence = new ProjectAiVectorSearchRespDTO()
                .setId(31L).setDocumentId(21L).setProjectId(1001L).setContent("approved evidence");
        when(retrievalService.retrieve("question", Collections.singletonList(1001L), 5))
                .thenReturn(Collections.singletonList(evidence));
        when(chatProvider.answer(eq("question"), any())).thenReturn("answer [99]");

        assertThrows(IllegalStateException.class,
                () -> service.chat("question", Collections.singletonList(1001L), 5));

        when(chatProvider.answer(eq("question"), any())).thenReturn("answer without citation");
        assertThrows(IllegalStateException.class,
                () -> service.chat("question", Collections.singletonList(1001L), 5));
    }

}
