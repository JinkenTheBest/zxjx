package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorChunkCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorDocumentCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_VECTOR_EMBEDDING_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiVectorO10ContractTest {

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final ProjectAiVectorServiceImpl service = new ProjectAiVectorServiceImpl(jdbcTemplate);

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void testReplaceDocument_acceptsExactly1024DimensionsAndRejects1536() {
        TenantContextHolder.setTenantId(7L);
        when(jdbcTemplate.queryForObject(anyString(), any(Class.class),
                any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(10L);

        Long id = service.replaceDocument(document(), Collections.singletonList(chunk(embedding(1024))));
        assertEquals(10L, id);
        assertServiceException(() -> service.replaceDocument(document(),
                Collections.singletonList(chunk(embedding(1536)))), AI_VECTOR_EMBEDDING_INVALID);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSearchChunks_filtersAuthorizedProjectsBeforeOrderAndLimit() {
        TenantContextHolder.setTenantId(7L);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                anyString(), any(), any(), any(), any(), any(), anyString(), any()))
                .thenReturn(Collections.singletonList(new ProjectAiVectorSearchRespDTO().setId(31L)));

        service.searchChunks(new ProjectAiVectorSearchReqDTO()
                .setProjectIds(Arrays.asList(1001L, 1002L))
                .setObjectType("technical_drawing")
                .setEmbeddingModel("text-embedding-v4")
                .setEmbedding(embedding(1024))
                .setLimit(5));

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class),
                anyString(), any(), any(), any(), any(), any(), anyString(), any());
        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("c.project_id IN (?, ?)"));
        assertTrue(sql.indexOf("c.project_id IN") < sql.indexOf("ORDER BY"));
        assertTrue(sql.contains("d.tenant_id = c.tenant_id"));
        assertTrue(sql.contains("d.project_id = c.project_id"));
        assertTrue(sql.contains("c.embedding_model = ?"));
    }

    @Test
    void testSearchChunks_emptyProjectScopeFailsClosed() {
        TenantContextHolder.setTenantId(7L);
        List<ProjectAiVectorSearchRespDTO> result = service.searchChunks(new ProjectAiVectorSearchReqDTO()
                .setProjectIds(Collections.<Long>emptyList()).setEmbedding(embedding(1024)));
        assertTrue(result.isEmpty());
        verify(jdbcTemplate, never()).query(anyString(), any(RowMapper.class), any(Object[].class));
    }

    private ProjectAiVectorDocumentCreateReqDTO document() {
        return new ProjectAiVectorDocumentCreateReqDTO().setProjectId(1001L).setObjectType("technical_drawing")
                .setObjectId(2001L).setDocumentTitle("Drawing A").setSourceHash("hash-1")
                .setEmbeddingModel("text-embedding-v4");
    }

    private ProjectAiVectorChunkCreateReqDTO chunk(List<Double> embedding) {
        return new ProjectAiVectorChunkCreateReqDTO().setProjectId(1001L).setObjectType("technical_drawing")
                .setObjectId(2001L).setSourceHash("hash-1").setEmbeddingModel("text-embedding-v4")
                .setChunkNo(0).setContent("drawing content").setTokenCount(3).setEmbedding(embedding);
    }

    private List<Double> embedding(int dimension) {
        return new ArrayList<>(Collections.nCopies(dimension, 0.25D));
    }

}
