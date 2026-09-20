package cn.iocoder.yudao.module.project.service.ai.vector.dto;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.Map;

@Data
@Accessors(chain = true)
public class ProjectAiVectorSearchRespDTO {

    private Long id;

    private Long documentId;

    private Long projectId;

    private String objectType;

    private Long objectId;

    private String sourceHash;

    private String embeddingModel;

    private Integer chunkNo;

    private String content;

    private Integer tokenCount;

    private Map<String, Object> metadata;

    private String documentTitle;

    private Double similarity;

}
