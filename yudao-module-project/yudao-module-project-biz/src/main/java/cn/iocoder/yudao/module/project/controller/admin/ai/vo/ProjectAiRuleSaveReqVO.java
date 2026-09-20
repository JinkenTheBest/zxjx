package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "Admin - Project AI rule save Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiRuleSaveReqVO {

    @Schema(description = "Rule ID", example = "1024")
    private Long id;

    @Schema(description = "Rule code", requiredMode = Schema.RequiredMode.REQUIRED, example = "cost_amount_over_budget")
    @NotBlank(message = "Rule code cannot be blank")
    @Size(max = 64, message = "Rule code cannot exceed 64 characters")
    private String ruleCode;

    @Schema(description = "Rule name", requiredMode = Schema.RequiredMode.REQUIRED, example = "Cost amount over budget")
    @NotBlank(message = "Rule name cannot be blank")
    @Size(max = 100, message = "Rule name cannot exceed 100 characters")
    private String ruleName;

    @Schema(description = "Business object", requiredMode = Schema.RequiredMode.REQUIRED, example = "cost_apply")
    @NotBlank(message = "Business object cannot be blank")
    @Size(max = 64, message = "Business object cannot exceed 64 characters")
    private String bizObject;

    @Schema(description = "Analysis type", requiredMode = Schema.RequiredMode.REQUIRED, example = "cost_apply_risk")
    @NotBlank(message = "Analysis type cannot be blank")
    @Size(max = 64, message = "Analysis type cannot exceed 64 characters")
    private String analysisType;

    @Schema(description = "Rule type: threshold/statistics/llm/mixed", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "threshold")
    @NotBlank(message = "Rule type cannot be blank")
    @Size(max = 64, message = "Rule type cannot exceed 64 characters")
    private String ruleType;

    @Schema(description = "Rule config JSON", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "Rule config cannot be null")
    private Map<String, Object> ruleConfig;

    @Schema(description = "Prompt template")
    private String promptTemplate;

    @Schema(description = "Whether enabled", example = "true")
    private Boolean enabled;

    @Schema(description = "Sort number", example = "10")
    private Integer sortNo;

    @Schema(description = "Expected optimistic-lock version for update", example = "1")
    private Long expectedVersion;

}
