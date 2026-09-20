package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "Admin - Project AI rule Response VO")
@Data
public class ProjectAiRuleRespVO {

    @Schema(description = "Rule ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "Rule code", requiredMode = Schema.RequiredMode.REQUIRED, example = "cost_amount_over_budget")
    private String ruleCode;

    @Schema(description = "Rule name", requiredMode = Schema.RequiredMode.REQUIRED, example = "Cost amount over budget")
    private String ruleName;

    @Schema(description = "Business object", requiredMode = Schema.RequiredMode.REQUIRED, example = "cost_apply")
    private String bizObject;

    @Schema(description = "Analysis type", requiredMode = Schema.RequiredMode.REQUIRED, example = "cost_apply_risk")
    private String analysisType;

    @Schema(description = "Rule type", requiredMode = Schema.RequiredMode.REQUIRED, example = "threshold")
    private String ruleType;

    @Schema(description = "Rule config JSON", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, Object> ruleConfig;

    @Schema(description = "Prompt template")
    private String promptTemplate;

    @Schema(description = "Whether enabled", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean enabled;

    @Schema(description = "Sort number", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer sortNo;

    @Schema(description = "Optimistic-lock version", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long version;

    @Schema(description = "Create time", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
