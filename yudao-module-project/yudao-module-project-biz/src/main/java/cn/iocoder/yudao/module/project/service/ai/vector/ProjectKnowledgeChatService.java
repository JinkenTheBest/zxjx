package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectKnowledgeChatResultDTO;

import java.util.List;

public interface ProjectKnowledgeChatService {

    ProjectKnowledgeChatResultDTO chat(String question, List<Long> projectIds, Integer limit);

}
