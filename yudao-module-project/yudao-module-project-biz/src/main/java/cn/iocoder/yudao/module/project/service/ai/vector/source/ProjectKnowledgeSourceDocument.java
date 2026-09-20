package cn.iocoder.yudao.module.project.service.ai.vector.source;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;
import java.util.Map;

@Data
@Accessors(chain = true)
public class ProjectKnowledgeSourceDocument {

    private Long projectId;

    private String objectType;

    private Long objectId;

    private String title;

    private String sourceHash;

    private List<String> chunks;

    private Map<String, Object> metadata;

}
