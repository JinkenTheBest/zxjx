package cn.iocoder.yudao.module.project.service.ai.vector.source;

import java.util.List;

public interface ProjectKnowledgeSource {

    String getObjectType();

    List<ProjectKnowledgeSourceDocument> loadProjectDocuments(Long projectId);

}
