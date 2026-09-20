package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectKnowledgeRetrievalServiceImplTest {

    private final ProjectBaseMapper projectBaseMapper = mock(ProjectBaseMapper.class);
    private final ProjectQwenEmbeddingProvider embeddingProvider = mock(ProjectQwenEmbeddingProvider.class);
    private final ProjectAiVectorService vectorService = mock(ProjectAiVectorService.class);
    private final ProjectKnowledgeRetrievalService service = new ProjectKnowledgeRetrievalServiceImpl(
            projectBaseMapper, embeddingProvider, vectorService, 0.35D);

    @BeforeEach
    void setUpLoginUser() {
        setLoginUser(new LoginUser().setId(9L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setTenantId(1L).setVisitTenantId(1L));
        when(embeddingProvider.getModel()).thenReturn("text-embedding-v4");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testRetrieve_anonymousOrCrossTenantFailsClosedBeforeProjectMapper() {
        SecurityContextHolder.clearContext();
        assertTrue(service.retrieve("quality issue", Collections.singletonList(1001L), 5).isEmpty());
        verify(projectBaseMapper, never()).selectListByIds(any());

        setLoginUser(new LoginUser().setId(9L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setTenantId(1L).setVisitTenantId(2L));
        assertTrue(service.retrieve("quality issue", Collections.singletonList(1001L), 5).isEmpty());
        verify(projectBaseMapper, never()).selectListByIds(any());
    }

    @Test
    void testRetrieve_deniedProjectsFailsClosedBeforeEmbeddingOrVectorQuery() {
        when(projectBaseMapper.selectListByIds(new LinkedHashSet<>(Arrays.asList(1001L, 1002L))))
                .thenReturn(Collections.emptyList());

        ServiceException failure = assertThrows(ServiceException.class,
                () -> service.retrieve("quality issue", Arrays.asList(1001L, 1002L), 5));

        assertEquals(1_050_100_000, failure.getCode());
        verify(embeddingProvider, never()).embed(any());
        verify(vectorService, never()).searchChunks(any());
    }

    @Test
    void testRetrieve_mixedVisibleAndForbiddenProjectIdsFailsClosed() {
        when(projectBaseMapper.selectListByIds(new LinkedHashSet<>(Arrays.asList(1001L, 1002L))))
                .thenReturn(Collections.singletonList(new ProjectBaseDO().setId(1002L)));

        ServiceException failure = assertThrows(ServiceException.class,
                () -> service.retrieve("quality issue", Arrays.asList(1001L, 1002L), 5));

        assertEquals(1_050_100_000, failure.getCode());
        verify(embeddingProvider, never()).embed(any());
        verify(vectorService, never()).searchChunks(any());
    }

    @Test
    void testRetrieve_vectorEvidenceOutsideAuthorizedProjectsFailsClosed() {
        when(projectBaseMapper.selectListByIds(Collections.singleton(1001L)))
                .thenReturn(Collections.singletonList(new ProjectBaseDO().setId(1001L)));
        when(embeddingProvider.embed("quality issue")).thenReturn(Collections.nCopies(1024, 0.1D));
        when(vectorService.searchChunks(any())).thenReturn(Arrays.asList(
                new cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO()
                        .setId(1L).setProjectId(1001L).setSimilarity(0.80D),
                new cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO()
                        .setId(2L).setProjectId(1002L).setSimilarity(0.90D)));

        ServiceException failure = assertThrows(ServiceException.class,
                () -> service.retrieve("quality issue", Collections.singletonList(1001L), 5));

        assertEquals(1_050_100_000, failure.getCode());
    }

    @Test
    void testRetrieve_discardsEvidenceBelowMinimumSimilarity() {
        when(projectBaseMapper.selectListByIds(Collections.singleton(1001L)))
                .thenReturn(Collections.singletonList(new ProjectBaseDO().setId(1001L)));
        when(embeddingProvider.embed("unrelated question")).thenReturn(Collections.nCopies(1024, 0.1D));
        when(vectorService.searchChunks(any())).thenReturn(Collections.singletonList(
                new cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO()
                        .setProjectId(1001L).setSimilarity(0.34D)));

        assertTrue(service.retrieve("unrelated question", Collections.singletonList(1001L), 5).isEmpty());
    }

    private void setLoginUser(LoginUser loginUser) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null));
    }

}
