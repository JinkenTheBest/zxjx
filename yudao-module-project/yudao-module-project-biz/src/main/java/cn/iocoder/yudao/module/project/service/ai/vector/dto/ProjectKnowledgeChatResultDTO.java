package cn.iocoder.yudao.module.project.service.ai.vector.dto;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

@Data
@Accessors(chain = true)
public class ProjectKnowledgeChatResultDTO {

    private Boolean evidenceAvailable;

    private String answer;

    private List<ProjectAiVectorSearchRespDTO> citations = new ArrayList<>();

}
