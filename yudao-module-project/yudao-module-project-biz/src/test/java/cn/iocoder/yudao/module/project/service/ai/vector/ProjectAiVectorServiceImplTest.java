package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorChunkCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorDocumentCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_VECTOR_EMBEDDING_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_VECTOR_SEARCH_LIMIT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiVectorServiceImplTest {

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final ProjectAiVectorServiceImpl projectAiVectorService = new ProjectAiVectorServiceImpl(jdbcTemplate);

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void testPublicMethodsUsePgvectorDatasource() throws Exception {
        assertPgvectorDatasource("findDocumentId", ProjectAiVectorDocumentCreateReqDTO.class);
        assertPgvectorDatasource("replaceDocument", ProjectAiVectorDocumentCreateReqDTO.class, List.class);
        assertPgvectorDatasource("deleteDocumentsMissingFromSource", Long.class, String.class, List.class);
        assertPgvectorDatasource("searchChunks", ProjectAiVectorSearchReqDTO.class);
    }

    @Test
    void testDeleteDocumentsMissingFromSource_keepsOnlyRetainedObjectIdsInTenantScope() {
        TenantContextHolder.setTenantId(7L);
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), any())).thenReturn(2);

        int deleted = projectAiVectorService.deleteDocumentsMissingFromSource(
                1001L, "technical_drawing", java.util.Arrays.asList(2001L, 2002L));

        assertEquals(2, deleted);
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(sqlCaptor.capture(), eq(7L), eq(1001L), eq("technical_drawing"),
                eq(2001L), eq(2002L));
        assertTrue(sqlCaptor.getValue().contains("tenant_id = ? AND project_id = ? AND object_type = ?"));
        assertTrue(sqlCaptor.getValue().contains("object_id NOT IN (?, ?)"));
    }

    @Test
    void testFindDocumentId_usesFullTenantProjectObjectHashAndModelScope() {
        TenantContextHolder.setTenantId(7L);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class),
                eq(7L), eq(1001L), eq("technical_drawing"), eq(2001L), eq("hash-1"),
                eq("text-embedding-v4"))).thenReturn(10L);

        Long documentId = projectAiVectorService.findDocumentId(new ProjectAiVectorDocumentCreateReqDTO()
                .setProjectId(1001L)
                .setObjectType("technical_drawing")
                .setObjectId(2001L)
                .setSourceHash("hash-1")
                .setEmbeddingModel("text-embedding-v4"));

        assertEquals(10L, documentId);
    }

    @Test
    void testReplaceDocument_formats1024EmbeddingAndUsesMetadata() {
        TenantContextHolder.setTenantId(7L);
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("section", "risk");
        List<Double> embedding = embedding();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any())).thenReturn(20L);

        ProjectAiVectorDocumentCreateReqDTO document = new ProjectAiVectorDocumentCreateReqDTO()
                .setProjectId(1001L).setObjectType("technical_drawing").setObjectId(2001L)
                .setDocumentTitle("Drawing").setSourceHash("hash-1").setEmbeddingModel("text-embedding-v4");
        Long documentId = projectAiVectorService.replaceDocument(document,
                Collections.singletonList(new ProjectAiVectorChunkCreateReqDTO()
                .setProjectId(1001L).setObjectType("technical_drawing").setObjectId(2001L)
                .setSourceHash("hash-1").setEmbeddingModel("text-embedding-v4")
                .setChunkNo(1)
                .setContent("risk content")
                .setTokenCount(12)
                .setEmbedding(embedding)
                .setMetadata(metadata)));

        assertEquals(20L, documentId);
        ArgumentCaptor<String> vectorCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(anyString(), eq(20L), eq(7L), eq(1001L), eq("technical_drawing"),
                eq(2001L), eq("hash-1"), eq("text-embedding-v4"), eq(1), eq("risk content"), eq(12),
                vectorCaptor.capture(), eq("{\"section\":\"risk\"}"));
        assertTrue(vectorCaptor.getValue().startsWith("[0.5,-1.25,0,0"));
        assertEquals(1024, vectorCaptor.getValue().substring(1, vectorCaptor.getValue().length() - 1).split(",").length);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSearchChunks_usesTenantProjectFilterAndDefaultLimit() {
        TenantContextHolder.setTenantId(7L);
        ProjectAiVectorSearchRespDTO expected = new ProjectAiVectorSearchRespDTO()
                .setId(30L)
                .setDocumentId(10L)
                .setProjectId(1001L)
                .setObjectType("technical_drawing")
                .setObjectId(2001L)
                .setChunkNo(1)
                .setContent("risk content")
                .setSimilarity(0.91);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any()))
                .thenReturn(Collections.singletonList(expected));

        List<ProjectAiVectorSearchRespDTO> result = projectAiVectorService.searchChunks(new ProjectAiVectorSearchReqDTO()
                .setProjectIds(Collections.singletonList(1001L))
                .setObjectType("technical_drawing")
                .setEmbeddingModel("text-embedding-v4")
                .setEmbedding(embedding()));

        assertEquals(1, result.size());
        assertEquals(30L, result.get(0).getId());
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), any());
        assertTrue(sqlCaptor.getValue().contains("ai_knowledge_chunk"));
        assertTrue(sqlCaptor.getValue().contains("c.embedding <=> ?::vector"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSearchChunks_rowMapperKeepsNullableFields() throws Exception {
        TenantContextHolder.setTenantId(7L);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getLong("id")).thenReturn(30L);
        when(resultSet.getLong("document_id")).thenReturn(10L);
        when(resultSet.getObject("project_id")).thenReturn(1001L);
        when(resultSet.getString("object_type")).thenReturn("technical_drawing");
        when(resultSet.getObject("object_id")).thenReturn(2001L);
        when(resultSet.getString("source_hash")).thenReturn("hash-1");
        when(resultSet.getString("embedding_model")).thenReturn("text-embedding-v4");
        when(resultSet.getInt("chunk_no")).thenReturn(1);
        when(resultSet.getString("content")).thenReturn("shared context");
        when(resultSet.getObject("token_count")).thenReturn(null);
        when(resultSet.getString("metadata_json")).thenReturn(null);
        when(resultSet.getString("document_title")).thenReturn("Shared Doc");
        when(resultSet.getDouble("similarity")).thenReturn(0.8D);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any()))
                .thenAnswer(invocation -> {
                    RowMapper<ProjectAiVectorSearchRespDTO> rowMapper = invocation.getArgument(1);
                    return Collections.singletonList(rowMapper.mapRow(resultSet, 0));
                });

        List<ProjectAiVectorSearchRespDTO> result = projectAiVectorService.searchChunks(new ProjectAiVectorSearchReqDTO()
                .setProjectIds(Collections.singletonList(1001L))
                .setEmbeddingModel("text-embedding-v4")
                .setEmbedding(embedding())
                .setLimit(1));

        assertEquals(1, result.size());
        assertEquals(30L, result.get(0).getId());
        assertNull(result.get(0).getTokenCount());
        assertNull(result.get(0).getMetadata());

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), any());
        assertFalse(sqlCaptor.getValue().contains("? IS NULL"));
        assertFalse(sqlCaptor.getValue().contains("c.object_type = ?"));
    }

    @Test
    void testReplaceDocument_rejectsWrongEmbeddingDimension() {
        TenantContextHolder.setTenantId(7L);

        ProjectAiVectorDocumentCreateReqDTO document = new ProjectAiVectorDocumentCreateReqDTO()
                .setProjectId(1001L).setObjectType("technical_drawing").setObjectId(2001L)
                .setDocumentTitle("Drawing").setSourceHash("hash-1").setEmbeddingModel("text-embedding-v4");
        assertServiceException(() -> projectAiVectorService.replaceDocument(document,
                Collections.singletonList(new ProjectAiVectorChunkCreateReqDTO()
                .setProjectId(1001L).setObjectType("technical_drawing").setObjectId(2001L)
                .setSourceHash("hash-1").setEmbeddingModel("text-embedding-v4")
                .setChunkNo(1)
                .setContent("risk content")
                .setEmbedding(Collections.singletonList(0.1)))), AI_VECTOR_EMBEDDING_INVALID);
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void testSearchChunks_rejectsInvalidLimit() {
        TenantContextHolder.setTenantId(7L);

        assertServiceException(() -> projectAiVectorService.searchChunks(new ProjectAiVectorSearchReqDTO()
                .setProjectIds(Collections.singletonList(1001L))
                .setEmbeddingModel("text-embedding-v4")
                .setEmbedding(embedding())
                .setLimit(101)), AI_VECTOR_SEARCH_LIMIT_INVALID);
        verify(jdbcTemplate, never()).query(anyString(), any(RowMapper.class), any());
    }

    private void assertPgvectorDatasource(String methodName, Class<?>... parameterTypes) throws Exception {
        Method method = ProjectAiVectorServiceImpl.class.getMethod(methodName, parameterTypes);
        DS ds = method.getAnnotation(DS.class);
        assertEquals("pgvector", ds.value());
    }

    private List<Double> embedding() {
        List<Double> values = new ArrayList<>(Collections.nCopies(1024, 0D));
        values.set(0, 0.5D);
        values.set(1, -1.25D);
        return values;
    }

}
