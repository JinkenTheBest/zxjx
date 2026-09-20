package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "Admin - Project AI analysis result Response VO")
@Data
@Accessors(chain = true)
public class ProjectAiResultRespVO {

    @Schema(description = "Result ID", example = "1")
    private Long id;

    @Schema(description = "Task ID", example = "10")
    private Long taskId;

    @Schema(description = "Business object type", example = "project")
    private String bizType;

    @Schema(description = "Business object ID", example = "1001")
    private Long bizId;

    @Schema(description = "Risk level", example = "high")
    private String riskLevel;

    @Schema(description = "Structured summary")
    private String summary;

    @Schema(description = "Structured AI result")
    private Map<String, Object> resultJson;

    @Schema(description = "Evidence data")
    private Map<String, Object> evidenceJson;

    @Schema(description = "Model or rule engine name", example = "rule-engine-v1")
    private String modelName;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

}
