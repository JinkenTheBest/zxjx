package cn.iocoder.yudao.module.project.service.ai.vector.dto;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.Map;

@Data
@Accessors(chain = true)
public class ProjectAiVectorDocumentCreateReqDTO {

    private Long projectId;

    private String objectType;

    private Long objectId;

    private String documentTitle;

    private String sourceHash;

    private String embeddingModel;

    private Map<String, Object> metadata;

}
