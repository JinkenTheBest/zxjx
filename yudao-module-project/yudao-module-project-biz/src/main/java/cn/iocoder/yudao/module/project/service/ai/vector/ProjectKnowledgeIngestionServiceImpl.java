package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorChunkCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorDocumentCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectKnowledgeRebuildResultDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.source.ProjectKnowledgeSource;
import cn.iocoder.yudao.module.project.service.ai.vector.source.ProjectKnowledgeSourceDocument;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectKnowledgeIngestionServiceImpl implements ProjectKnowledgeIngestionService {

    private static final String FAILURE_CODE = "KNOWLEDGE_REBUILD_FAILED";
    private final List<ProjectKnowledgeSource> knowledgeSources;
    private final ProjectQwenEmbeddingProvider embeddingProvider;
    private final ProjectAiVectorService vectorService;
    private final ProjectBaseService projectBaseService;

    @Override
    public ProjectKnowledgeRebuildResultDTO rebuildProject(Long projectId) {
        if (projectId == null) {
            throw new IllegalArgumentException("projectId cannot be null");
        }
        projectBaseService.validateProject(projectId);
        ProjectKnowledgeRebuildResultDTO result = new ProjectKnowledgeRebuildResultDTO();
        for (ProjectKnowledgeSource source : knowledgeSources) {
            String objectType = source.getClass().getSimpleName();
            List<ProjectKnowledgeSourceDocument> documents;
            try {
                objectType = source.getObjectType();
                documents = source.loadProjectDocuments(projectId);
                if (documents == null) {
                    throw new IllegalStateException(objectType + " returned null documents");
                }
                List<Long> retainedObjectIds = new ArrayList<>(documents.size());
                for (ProjectKnowledgeSourceDocument document : documents) {
                    retainedObjectIds.add(document.getObjectId());
                }
                result.setDeleted(result.getDeleted() + vectorService.deleteDocumentsMissingFromSource(
                        projectId, objectType, retainedObjectIds));
            } catch (RuntimeException ex) {
                result.setSourceFailed(result.getSourceFailed() + 1);
                result.getFailures().add(new ProjectKnowledgeRebuildResultDTO.Failure()
                        .setProjectId(projectId)
                        .setObjectType(objectType)
                        .setReason(FAILURE_CODE));
                continue;
            }
            for (ProjectKnowledgeSourceDocument document : documents) {
                result.setTotal(result.getTotal() + 1);
                indexDocument(document, result);
            }
        }
        return result;
    }

    private void indexDocument(ProjectKnowledgeSourceDocument sourceDocument,
                               ProjectKnowledgeRebuildResultDTO result) {
        try {
            String embeddingModel = embeddingProvider.getModel();
            ProjectAiVectorDocumentCreateReqDTO document = toDocumentRequest(sourceDocument, embeddingModel);
            if (vectorService.findDocumentId(document) != null) {
                result.setSkipped(result.getSkipped() + 1);
                return;
            }
            List<ProjectAiVectorChunkCreateReqDTO> chunks = toChunkRequests(sourceDocument, embeddingModel);
            vectorService.replaceDocument(document, chunks);
            result.setSucceeded(result.getSucceeded() + 1);
        } catch (RuntimeException ex) {
            result.setFailed(result.getFailed() + 1);
            result.getFailures().add(new ProjectKnowledgeRebuildResultDTO.Failure()
                    .setProjectId(sourceDocument.getProjectId())
                    .setObjectType(sourceDocument.getObjectType())
                    .setObjectId(sourceDocument.getObjectId())
                    .setReason(FAILURE_CODE));
        }
    }

    private ProjectAiVectorDocumentCreateReqDTO toDocumentRequest(ProjectKnowledgeSourceDocument source,
                                                                   String embeddingModel) {
        return new ProjectAiVectorDocumentCreateReqDTO()
                .setProjectId(source.getProjectId())
                .setObjectType(source.getObjectType())
                .setObjectId(source.getObjectId())
                .setDocumentTitle(source.getTitle())
                .setSourceHash(source.getSourceHash())
                .setEmbeddingModel(embeddingModel)
                .setMetadata(source.getMetadata());
    }

    private List<ProjectAiVectorChunkCreateReqDTO> toChunkRequests(ProjectKnowledgeSourceDocument source,
                                                                    String embeddingModel) {
        if (source.getChunks() == null || source.getChunks().isEmpty()) {
            throw new IllegalStateException("knowledge source document contains no chunks");
        }
        List<ProjectAiVectorChunkCreateReqDTO> chunks = new ArrayList<>(source.getChunks().size());
        for (int index = 0; index < source.getChunks().size(); index++) {
            String content = source.getChunks().get(index);
            chunks.add(new ProjectAiVectorChunkCreateReqDTO()
                    .setProjectId(source.getProjectId())
                    .setObjectType(source.getObjectType())
                    .setObjectId(source.getObjectId())
                    .setSourceHash(source.getSourceHash())
                    .setEmbeddingModel(embeddingModel)
                    .setChunkNo(index)
                    .setContent(content)
                    .setTokenCount(estimateTokenCount(content))
                    .setEmbedding(embeddingProvider.embed(content))
                    .setMetadata(source.getMetadata()));
        }
        return chunks;
    }

    private int estimateTokenCount(String content) {
        if (content == null || content.trim().isEmpty()) {
            throw new IllegalStateException("knowledge chunk content cannot be blank");
        }
        return Math.max(1, content.trim().split("\\s+").length);
    }

}
