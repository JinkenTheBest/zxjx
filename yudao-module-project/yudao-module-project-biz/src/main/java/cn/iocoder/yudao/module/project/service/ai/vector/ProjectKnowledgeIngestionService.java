package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectKnowledgeRebuildResultDTO;

public interface ProjectKnowledgeIngestionService {

    ProjectKnowledgeRebuildResultDTO rebuildProject(Long projectId);

}
