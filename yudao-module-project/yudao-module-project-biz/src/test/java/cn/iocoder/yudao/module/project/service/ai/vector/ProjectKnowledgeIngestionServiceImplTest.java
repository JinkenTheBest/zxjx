package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorDocumentCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorChunkCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectKnowledgeRebuildResultDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.source.ProjectKnowledgeSource;
import cn.iocoder.yudao.module.project.service.ai.vector.source.ProjectKnowledgeSourceDocument;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectKnowledgeIngestionServiceImplTest {

    private final ProjectKnowledgeSource source = mock(ProjectKnowledgeSource.class);
    private final ProjectQwenEmbeddingProvider embeddingProvider = mock(ProjectQwenEmbeddingProvider.class);
    private final ProjectAiVectorService vectorService = mock(ProjectAiVectorService.class);
    private final ProjectBaseService projectBaseService = mock(ProjectBaseService.class);
    private final ProjectKnowledgeIngestionService service = new ProjectKnowledgeIngestionServiceImpl(
            Collections.singletonList(source), embeddingProvider, vectorService, projectBaseService);

    @BeforeEach
    void setUp() {
        when(embeddingProvider.getModel()).thenReturn("text-embedding-v4");
    }

    @Test
    void testRebuildProject_validatesProjectPermissionBeforeReadingSources() {
        service.rebuildProject(1001L);

        verify(projectBaseService).validateProject(1001L);
    }

    @Test
    void testRebuildProject_sameSourceHashSkipsProviderAndWrite() {
        ProjectKnowledgeSourceDocument document = document(2001L, "hash-1");
        when(source.loadProjectDocuments(1001L)).thenReturn(Collections.singletonList(document));
        when(vectorService.findDocumentId(any(ProjectAiVectorDocumentCreateReqDTO.class))).thenReturn(99L);

        ProjectKnowledgeRebuildResultDTO result = service.rebuildProject(1001L);

        assertEquals(1, result.getTotal());
        assertEquals(1, result.getSkipped());
        assertEquals(0, result.getSucceeded());
        verify(embeddingProvider, never()).embed(any());
        verify(vectorService, never()).replaceDocument(any(), any());
    }

    @Test
    void testRebuildProject_providerFailureIsCountedAndNeverReportedSuccessful() {
        when(source.loadProjectDocuments(1001L)).thenReturn(Arrays.asList(
                document(2001L, "hash-1"), document(2002L, "hash-2")));
        when(vectorService.findDocumentId(any(ProjectAiVectorDocumentCreateReqDTO.class))).thenReturn(null);
        when(embeddingProvider.embed("content-2001")).thenReturn(Collections.nCopies(1024, 0.1D));
        when(embeddingProvider.embed("content-2002")).thenThrow(new IllegalStateException("qwen unavailable"));
        when(vectorService.replaceDocument(any(), any())).thenReturn(101L);

        ProjectKnowledgeRebuildResultDTO result = service.rebuildProject(1001L);

        assertEquals(2, result.getTotal());
        assertEquals(1, result.getSucceeded());
        assertEquals(1, result.getFailed());
        assertEquals(1, result.getFailures().size());
        assertEquals(2002L, result.getFailures().get(0).getObjectId());
        assertEquals("KNOWLEDGE_REBUILD_FAILED", result.getFailures().get(0).getReason());
    }

    @Test
    void testRebuildProject_usesConfiguredEmbeddingModelForDocumentAndChunks() {
        when(source.loadProjectDocuments(1001L)).thenReturn(Collections.singletonList(document(2001L, "hash-1")));
        when(embeddingProvider.getModel()).thenReturn("text-embedding-v4-custom");
        when(embeddingProvider.embed("content-2001")).thenReturn(Collections.nCopies(1024, 0.1D));
        when(vectorService.findDocumentId(any(ProjectAiVectorDocumentCreateReqDTO.class))).thenReturn(null);
        when(vectorService.replaceDocument(any(), any())).thenReturn(101L);

        service.rebuildProject(1001L);

        ArgumentCaptor<ProjectAiVectorDocumentCreateReqDTO> documentCaptor =
                ArgumentCaptor.forClass(ProjectAiVectorDocumentCreateReqDTO.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ProjectAiVectorChunkCreateReqDTO>> chunksCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(vectorService).replaceDocument(documentCaptor.capture(), chunksCaptor.capture());
        assertEquals("text-embedding-v4-custom", documentCaptor.getValue().getEmbeddingModel());
        assertEquals("text-embedding-v4-custom", chunksCaptor.getValue().get(0).getEmbeddingModel());
    }

    @Test
    void testRebuildProject_idempotencyQueryFailureIsCountedAndBatchContinues() {
        when(source.loadProjectDocuments(1001L)).thenReturn(Arrays.asList(
                document(2001L, "hash-1"), document(2002L, "hash-2")));
        when(vectorService.findDocumentId(any(ProjectAiVectorDocumentCreateReqDTO.class)))
                .thenThrow(new IllegalStateException("pgvector unavailable"))
                .thenReturn(99L);

        ProjectKnowledgeRebuildResultDTO result = service.rebuildProject(1001L);

        assertEquals(2, result.getTotal());
        assertEquals(1, result.getFailed());
        assertEquals(1, result.getSkipped());
        assertEquals("KNOWLEDGE_REBUILD_FAILED", result.getFailures().get(0).getReason());
        assertEquals(2001L, result.getFailures().get(0).getObjectId());
    }

    @Test
    void testRebuildProject_reconcilesDeletedOrUnconfirmedSourceObjects() {
        when(source.getObjectType()).thenReturn("technical_drawing");
        when(source.loadProjectDocuments(1001L)).thenReturn(Collections.singletonList(document(2001L, "hash-1")));
        when(vectorService.deleteDocumentsMissingFromSource(1001L, "technical_drawing",
                Collections.singletonList(2001L))).thenReturn(2);
        when(vectorService.findDocumentId(any(ProjectAiVectorDocumentCreateReqDTO.class))).thenReturn(99L);

        ProjectKnowledgeRebuildResultDTO result = service.rebuildProject(1001L);

        assertEquals(2, result.getDeleted());
        verify(vectorService).deleteDocumentsMissingFromSource(1001L, "technical_drawing",
                Collections.singletonList(2001L));
    }

    @Test
    void testRebuildProject_sourceReadFailureIsReported() {
        when(source.getObjectType()).thenReturn("technical_drawing");
        when(source.loadProjectDocuments(1001L)).thenThrow(new IllegalStateException("mysql unavailable"));

        ProjectKnowledgeRebuildResultDTO result = service.rebuildProject(1001L);

        assertEquals(1, result.getSourceFailed());
        assertEquals(1, result.getFailures().size());
        assertEquals("KNOWLEDGE_REBUILD_FAILED", result.getFailures().get(0).getReason());
    }

    @Test
    void rebuildProject_usesFixedFailureIdentifierForSourceFailure() {
        ProjectKnowledgeSource failingSource = mock(ProjectKnowledgeSource.class);
        when(failingSource.getObjectType()).thenReturn("rework_history");
        doThrow(new IllegalStateException("UPSTREAM_SECRET_OR_RAW_RESPONSE"))
                .when(failingSource).loadProjectDocuments(100L);
        ProjectKnowledgeRebuildResultDTO result = newService(failingSource).rebuildProject(100L);

        assertEquals("KNOWLEDGE_REBUILD_FAILED", result.getFailures().get(0).getReason());
        assertFalse(result.getFailures().get(0).getReason().contains("UPSTREAM_SECRET_OR_RAW_RESPONSE"));
    }

    @Test
    void rebuildProject_usesFixedFailureIdentifierForIndexFailure() {
        ProjectKnowledgeSource failingSource = mock(ProjectKnowledgeSource.class);
        when(failingSource.getObjectType()).thenReturn("rework_history");
        when(failingSource.loadProjectDocuments(100L)).thenReturn(Collections.singletonList(
                new ProjectKnowledgeSourceDocument()
                        .setProjectId(100L).setObjectType("rework_history").setObjectId(200L)
                        .setChunks(Collections.singletonList("safe"))));
        ProjectAiVectorService failingVectorService = mock(ProjectAiVectorService.class);
        when(failingVectorService.findDocumentId(any(ProjectAiVectorDocumentCreateReqDTO.class))).thenThrow(
                new IllegalStateException("UPSTREAM_SECRET_OR_RAW_RESPONSE"));
        ProjectKnowledgeRebuildResultDTO result = new ProjectKnowledgeIngestionServiceImpl(
                Collections.singletonList(failingSource), embeddingProvider, failingVectorService,
                projectBaseService).rebuildProject(100L);

        assertEquals("KNOWLEDGE_REBUILD_FAILED", result.getFailures().get(0).getReason());
        assertFalse(result.getFailures().get(0).getReason().contains("UPSTREAM_SECRET_OR_RAW_RESPONSE"));
    }

    private ProjectKnowledgeIngestionServiceImpl newService(ProjectKnowledgeSource source) {
        return new ProjectKnowledgeIngestionServiceImpl(
                Collections.singletonList(source), embeddingProvider, vectorService, projectBaseService);
    }

    @Test
    void testRebuildProject_emptyConfirmedSourceDeletesAllStaleDocuments() {
        when(source.getObjectType()).thenReturn("technical_drawing");
        when(source.loadProjectDocuments(1001L)).thenReturn(Collections.emptyList());
        when(vectorService.deleteDocumentsMissingFromSource(
                1001L, "technical_drawing", Collections.emptyList())).thenReturn(3);

        ProjectKnowledgeRebuildResultDTO result = service.rebuildProject(1001L);

        assertEquals(0, result.getTotal());
        assertEquals(3, result.getDeleted());
        verify(vectorService).deleteDocumentsMissingFromSource(
                1001L, "technical_drawing", Collections.emptyList());
    }

    private ProjectKnowledgeSourceDocument document(Long objectId, String sourceHash) {
        return new ProjectKnowledgeSourceDocument().setProjectId(1001L).setObjectType("technical_drawing")
                .setObjectId(objectId).setTitle("Drawing " + objectId).setSourceHash(sourceHash)
                .setChunks(Collections.singletonList("content-" + objectId));
    }

}
