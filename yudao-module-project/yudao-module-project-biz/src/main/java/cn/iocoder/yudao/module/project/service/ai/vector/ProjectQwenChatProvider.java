package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorSearchRespDTO;

import java.util.List;

public interface ProjectQwenChatProvider {

    String answer(String question, List<ProjectAiVectorSearchRespDTO> evidence);

}
