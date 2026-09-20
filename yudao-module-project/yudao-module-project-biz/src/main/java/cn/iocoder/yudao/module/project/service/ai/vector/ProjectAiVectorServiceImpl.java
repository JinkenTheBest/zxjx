package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorChunkCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorDocumentCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;
import com.baomidou.dynamic.datasource.annotation.DS;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_VECTOR_EMBEDDING_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_VECTOR_SEARCH_LIMIT_INVALID;

@Service
@RequiredArgsConstructor
public class ProjectAiVectorServiceImpl implements ProjectAiVectorService {

    public static final int EMBEDDING_DIMENSION = 1024;
    private static final int DEFAULT_SEARCH_LIMIT = 10;
    private static final int MAX_SEARCH_LIMIT = 50;
    private static final String PGVECTOR_DATASOURCE = "pgvector";

    private static final String FIND_DOCUMENT_SQL =
            "SELECT id FROM ai_knowledge_document WHERE tenant_id = ? AND project_id = ? " +
                    "AND object_type = ? AND object_id = ? AND source_hash = ? AND embedding_model = ? LIMIT 1";
    private static final String DELETE_DOCUMENT_SQL =
            "DELETE FROM ai_knowledge_document WHERE tenant_id = ? AND project_id = ? " +
                    "AND object_type = ? AND object_id = ?";
    private static final String INSERT_DOCUMENT_SQL =
            "INSERT INTO ai_knowledge_document (tenant_id, project_id, object_type, object_id, document_title, " +
                    "source_hash, embedding_model, metadata) VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb) RETURNING id";
    private static final String INSERT_CHUNK_SQL =
            "INSERT INTO ai_knowledge_chunk (document_id, tenant_id, project_id, object_type, object_id, " +
                    "source_hash, embedding_model, chunk_no, content, token_count, embedding, metadata) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::vector, ?::jsonb)";

    private final JdbcTemplate jdbcTemplate;

    @Override
    @DS(PGVECTOR_DATASOURCE)
    public Long findDocumentId(ProjectAiVectorDocumentCreateReqDTO reqDTO) {
        try {
            return jdbcTemplate.queryForObject(FIND_DOCUMENT_SQL, Long.class,
                    TenantContextHolder.getRequiredTenantId(), reqDTO.getProjectId(), reqDTO.getObjectType(),
                    reqDTO.getObjectId(), reqDTO.getSourceHash(), reqDTO.getEmbeddingModel());
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    @Override
    @DS(PGVECTOR_DATASOURCE)
    @Transactional(rollbackFor = Exception.class)
    public Long replaceDocument(ProjectAiVectorDocumentCreateReqDTO document,
                                List<ProjectAiVectorChunkCreateReqDTO> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            throw new IllegalArgumentException("knowledge document must contain at least one chunk");
        }
        List<String> vectors = new ArrayList<>(chunks.size());
        for (ProjectAiVectorChunkCreateReqDTO chunk : chunks) {
            validateChunkScope(document, chunk);
            vectors.add(toVectorLiteral(chunk.getEmbedding()));
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        jdbcTemplate.update(DELETE_DOCUMENT_SQL, tenantId, document.getProjectId(),
                document.getObjectType(), document.getObjectId());
        Long documentId = jdbcTemplate.queryForObject(INSERT_DOCUMENT_SQL, Long.class,
                tenantId, document.getProjectId(), document.getObjectType(), document.getObjectId(),
                document.getDocumentTitle(), document.getSourceHash(), document.getEmbeddingModel(),
                toJson(document.getMetadata()));
        if (documentId == null) {
            throw new IllegalStateException("pgvector did not return a knowledge document id");
        }
        for (int index = 0; index < chunks.size(); index++) {
            ProjectAiVectorChunkCreateReqDTO chunk = chunks.get(index);
            jdbcTemplate.update(INSERT_CHUNK_SQL, documentId, tenantId, chunk.getProjectId(),
                    chunk.getObjectType(), chunk.getObjectId(), chunk.getSourceHash(), chunk.getEmbeddingModel(),
                    chunk.getChunkNo(), chunk.getContent(), chunk.getTokenCount(), vectors.get(index),
                    toJson(chunk.getMetadata()));
        }
        return documentId;
    }

    @Override
    @DS(PGVECTOR_DATASOURCE)
    public int deleteDocumentsMissingFromSource(Long projectId, String objectType, List<Long> retainedObjectIds) {
        if (projectId == null) {
            throw new IllegalArgumentException("projectId cannot be null");
        }
        String normalizedObjectType = normalizeObjectType(objectType);
        if (normalizedObjectType == null) {
            throw new IllegalArgumentException("objectType cannot be null");
        }
        List<Long> normalizedObjectIds = normalizeObjectIds(retainedObjectIds);
        StringBuilder sql = new StringBuilder("DELETE FROM ai_knowledge_document ")
                .append("WHERE tenant_id = ? AND project_id = ? AND object_type = ?");
        List<Object> args = new ArrayList<>();
        args.add(TenantContextHolder.getRequiredTenantId());
        args.add(projectId);
        args.add(normalizedObjectType);
        if (!normalizedObjectIds.isEmpty()) {
            sql.append(" AND object_id NOT IN (")
                    .append(normalizedObjectIds.stream().map(id -> "?").collect(Collectors.joining(", ")))
                    .append(")");
            args.addAll(normalizedObjectIds);
        }
        return jdbcTemplate.update(sql.toString(), args.toArray());
    }

    @Override
    @DS(PGVECTOR_DATASOURCE)
    public List<ProjectAiVectorSearchRespDTO> searchChunks(ProjectAiVectorSearchReqDTO reqDTO) {
        List<Long> projectIds = normalizeProjectIds(reqDTO.getProjectIds());
        if (projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        String vectorLiteral = toVectorLiteral(reqDTO.getEmbedding());
        int limit = normalizeLimit(reqDTO.getLimit());
        String objectType = normalizeObjectType(reqDTO.getObjectType());
        String embeddingModel = normalizeEmbeddingModel(reqDTO.getEmbeddingModel());
        String placeholders = projectIds.stream().map(id -> "?").collect(Collectors.joining(", "));
        String sql = "SELECT c.id, c.document_id, c.project_id, c.object_type, c.object_id, c.source_hash, " +
                "c.embedding_model, c.chunk_no, c.content, c.token_count, c.metadata::text AS metadata_json, " +
                "d.document_title, 1 - (c.embedding <=> ?::vector) AS similarity " +
                "FROM ai_knowledge_chunk c JOIN ai_knowledge_document d ON d.id = c.document_id " +
                "AND d.tenant_id = c.tenant_id AND d.project_id = c.project_id " +
                "AND d.object_type = c.object_type AND d.object_id = c.object_id " +
                "AND d.source_hash = c.source_hash AND d.embedding_model = c.embedding_model " +
                "WHERE c.tenant_id = ? AND c.embedding_model = ? AND c.embedding IS NOT NULL " +
                (objectType == null ? "" : "AND c.object_type = ? ") +
                "AND c.project_id IN (" + placeholders + ") " +
                "ORDER BY c.embedding <=> ?::vector LIMIT ?";
        List<Object> args = new ArrayList<>();
        args.add(vectorLiteral);
        args.add(TenantContextHolder.getRequiredTenantId());
        args.add(embeddingModel);
        if (objectType != null) {
            args.add(objectType);
        }
        args.addAll(projectIds);
        args.add(vectorLiteral);
        args.add(limit);
        return jdbcTemplate.query(sql, new ProjectAiVectorSearchRowMapper(), args.toArray());
    }

    private List<Long> normalizeProjectIds(List<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        LinkedHashSet<Long> normalized = new LinkedHashSet<>();
        for (Long projectId : projectIds) {
            if (projectId == null) {
                throw new IllegalArgumentException("projectIds cannot contain null");
            }
            normalized.add(projectId);
        }
        return new ArrayList<>(normalized);
    }

    private String normalizeObjectType(String objectType) {
        if (objectType == null) {
            return null;
        }
        if (objectType.trim().isEmpty()) {
            throw new IllegalArgumentException("objectType cannot be blank");
        }
        return objectType.trim();
    }

    private String normalizeEmbeddingModel(String embeddingModel) {
        if (embeddingModel == null || embeddingModel.trim().isEmpty()) {
            throw new IllegalArgumentException("embeddingModel cannot be blank");
        }
        return embeddingModel.trim();
    }

    private List<Long> normalizeObjectIds(List<Long> objectIds) {
        if (objectIds == null || objectIds.isEmpty()) {
            return Collections.emptyList();
        }
        LinkedHashSet<Long> normalized = new LinkedHashSet<>();
        for (Long objectId : objectIds) {
            if (objectId == null) {
                throw new IllegalArgumentException("retainedObjectIds cannot contain null");
            }
            normalized.add(objectId);
        }
        return new ArrayList<>(normalized);
    }

    private void validateChunkScope(ProjectAiVectorDocumentCreateReqDTO document,
                                    ProjectAiVectorChunkCreateReqDTO chunk) {
        if (!Objects.equals(document.getProjectId(), chunk.getProjectId())
                || !Objects.equals(document.getObjectType(), chunk.getObjectType())
                || !Objects.equals(document.getObjectId(), chunk.getObjectId())
                || !Objects.equals(document.getSourceHash(), chunk.getSourceHash())
                || !Objects.equals(document.getEmbeddingModel(), chunk.getEmbeddingModel())) {
            throw new IllegalArgumentException("knowledge chunk scope must match its document");
        }
    }

    private int normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_SEARCH_LIMIT;
        }
        if (limit < 1 || limit > MAX_SEARCH_LIMIT) {
            throw exception(AI_VECTOR_SEARCH_LIMIT_INVALID);
        }
        return limit;
    }

    private String toJson(Map<String, Object> metadata) {
        return metadata == null || metadata.isEmpty() ? null : JsonUtils.toJsonString(metadata);
    }

    private String toVectorLiteral(List<Double> embedding) {
        if (embedding == null || embedding.size() != EMBEDDING_DIMENSION) {
            throw exception(AI_VECTOR_EMBEDDING_INVALID);
        }
        return embedding.stream()
                .map(this::formatVectorValue)
                .collect(Collectors.joining(",", "[", "]"));
    }

    private String formatVectorValue(Double value) {
        if (value == null || !Double.isFinite(value)) {
            throw exception(AI_VECTOR_EMBEDDING_INVALID);
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static class ProjectAiVectorSearchRowMapper implements RowMapper<ProjectAiVectorSearchRespDTO> {

        @Override
        public ProjectAiVectorSearchRespDTO mapRow(ResultSet rs, int rowNum) throws SQLException {
            return new ProjectAiVectorSearchRespDTO()
                    .setId(rs.getLong("id"))
                    .setDocumentId(rs.getLong("document_id"))
                    .setProjectId((Long) rs.getObject("project_id"))
                    .setObjectType(rs.getString("object_type"))
                    .setObjectId((Long) rs.getObject("object_id"))
                    .setSourceHash(rs.getString("source_hash"))
                    .setEmbeddingModel(rs.getString("embedding_model"))
                    .setChunkNo(rs.getInt("chunk_no"))
                    .setContent(rs.getString("content"))
                    .setTokenCount((Integer) rs.getObject("token_count"))
                    .setMetadata(JsonUtils.parseMap(rs.getString("metadata_json")))
                    .setDocumentTitle(rs.getString("document_title"))
                    .setSimilarity(rs.getDouble("similarity"));
        }

    }

}
