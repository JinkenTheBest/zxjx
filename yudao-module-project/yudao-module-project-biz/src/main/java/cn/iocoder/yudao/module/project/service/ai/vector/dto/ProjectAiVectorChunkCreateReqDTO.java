package cn.iocoder.yudao.module.project.service.ai.vector.dto;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;
import java.util.Map;

@Data
@Accessors(chain = true)
public class ProjectAiVectorChunkCreateReqDTO {

    private Long documentId;

    private Long projectId;

    private String objectType;

    private Long objectId;

    private String sourceHash;

    private String embeddingModel;

    private Integer chunkNo;

    private String content;

    private Integer tokenCount;

    private List<Double> embedding;

    private Map<String, Object> metadata;

}
