package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;

import java.util.List;

public interface ProjectKnowledgeRetrievalService {

    List<ProjectAiVectorSearchRespDTO> retrieve(String query, List<Long> projectIds, Integer limit);

}
