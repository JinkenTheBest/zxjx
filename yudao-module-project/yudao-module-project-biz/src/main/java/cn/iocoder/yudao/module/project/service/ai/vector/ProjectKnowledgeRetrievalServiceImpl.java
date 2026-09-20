package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
public class ProjectKnowledgeRetrievalServiceImpl implements ProjectKnowledgeRetrievalService {

    private final ProjectBaseMapper projectBaseMapper;
    private final ProjectQwenEmbeddingProvider embeddingProvider;
    private final ProjectAiVectorService vectorService;
    private final double minSimilarity;

    public ProjectKnowledgeRetrievalServiceImpl(ProjectBaseMapper projectBaseMapper,
            ProjectQwenEmbeddingProvider embeddingProvider, ProjectAiVectorService vectorService,
            @Value("${yudao.project.ai.qwen.min-similarity:0.35}") double minSimilarity) {
        if (!Double.isFinite(minSimilarity) || minSimilarity < -1D || minSimilarity > 1D) {
            throw new IllegalArgumentException("Qwen minimum similarity must be between -1 and 1");
        }
        this.projectBaseMapper = projectBaseMapper;
        this.embeddingProvider = embeddingProvider;
        this.vectorService = vectorService;
        this.minSimilarity = minSimilarity;
    }

    @Override
    public List<ProjectAiVectorSearchRespDTO> retrieve(String query, List<Long> projectIds, Integer limit) {
        if (query == null || query.trim().isEmpty()) {
            throw new IllegalArgumentException("knowledge query cannot be blank");
        }
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        if (loginUser == null
                || !Objects.equals(loginUser.getUserType(), UserTypeEnum.ADMIN.getValue())
                || SecurityFrameworkUtils.skipPermissionCheck()) {
            return Collections.emptyList();
        }
        Set<Long> requestedProjectIds = new LinkedHashSet<>();
        for (Long projectId : projectIds) {
            if (projectId == null) {
                throw exception(PROJECT_NOT_EXISTS);
            }
            requestedProjectIds.add(projectId);
        }
        List<ProjectBaseDO> visibleProjects = projectBaseMapper.selectListByIds(requestedProjectIds);
        Set<Long> visibleProjectIds = new LinkedHashSet<>();
        if (visibleProjects == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        for (ProjectBaseDO project : visibleProjects) {
            if (project != null && project.getId() != null) {
                visibleProjectIds.add(project.getId());
            }
        }
        if (!visibleProjectIds.equals(requestedProjectIds)) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        List<Long> authorizedProjectIds = new ArrayList<>(requestedProjectIds);
        String embeddingModel = embeddingProvider.getModel();
        List<ProjectAiVectorSearchRespDTO> evidence = vectorService.searchChunks(new ProjectAiVectorSearchReqDTO()
                .setProjectIds(authorizedProjectIds)
                .setEmbeddingModel(embeddingModel)
                .setEmbedding(embeddingProvider.embed(query.trim()))
                .setLimit(limit));
        if (evidence == null || evidence.isEmpty()) {
            return Collections.emptyList();
        }
        List<ProjectAiVectorSearchRespDTO> relevantEvidence = new ArrayList<>();
        for (ProjectAiVectorSearchRespDTO chunk : evidence) {
            if (chunk == null || !visibleProjectIds.contains(chunk.getProjectId())) {
                throw exception(PROJECT_NOT_EXISTS);
            }
            if (chunk != null && chunk.getSimilarity() != null && chunk.getSimilarity() >= minSimilarity) {
                relevantEvidence.add(chunk);
            }
        }
        return relevantEvidence;
    }

}
