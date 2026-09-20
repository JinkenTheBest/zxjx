package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import java.util.Map;

@Schema(description = "Admin - Project AI analysis complete Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiAnalysisCompleteReqVO {

    @Schema(description = "Risk level", example = "high")
    private String riskLevel;

    @Schema(description = "Structured summary", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "AI summary cannot be blank")
    private String summary;

    @Schema(description = "Structured AI result", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "AI result cannot be empty")
    private Map<String, Object> resultJson;

    @Schema(description = "Evidence data")
    private Map<String, Object> evidenceJson;

    @Schema(description = "Model or rule engine name", example = "rule-engine-v1")
    private String modelName;

}
