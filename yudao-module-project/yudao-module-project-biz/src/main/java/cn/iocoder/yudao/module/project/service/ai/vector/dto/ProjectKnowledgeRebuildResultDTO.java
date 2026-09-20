package cn.iocoder.yudao.module.project.service.ai.vector.dto;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

@Data
@Accessors(chain = true)
public class ProjectKnowledgeRebuildResultDTO {

    private int total;

    private int succeeded;

    private int skipped;

    private int failed;

    private int deleted;

    private int sourceFailed;

    private List<Failure> failures = new ArrayList<>();

    @Data
    @Accessors(chain = true)
    public static class Failure {

        private Long projectId;

        private String objectType;

        private Long objectId;

        private String reason;

    }

}
