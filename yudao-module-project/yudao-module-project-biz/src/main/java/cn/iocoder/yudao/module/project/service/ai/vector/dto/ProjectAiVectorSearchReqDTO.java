package cn.iocoder.yudao.module.project.service.ai.vector.dto;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

@Data
@Accessors(chain = true)
public class ProjectAiVectorSearchReqDTO {

    private List<Long> projectIds;

    private String objectType;

    private String embeddingModel;

    private List<Double> embedding;

    private Integer limit;

}
