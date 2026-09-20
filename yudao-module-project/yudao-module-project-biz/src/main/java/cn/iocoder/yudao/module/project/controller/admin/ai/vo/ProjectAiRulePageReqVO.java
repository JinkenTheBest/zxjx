package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project AI rule page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectAiRulePageReqVO extends PageParam {

    @Schema(description = "Rule code", example = "cost_amount_over_budget")
    private String ruleCode;

    @Schema(description = "Rule name", example = "Cost amount over budget")
    private String ruleName;

    @Schema(description = "Business object", example = "cost_apply")
    private String bizObject;

    @Schema(description = "Analysis type", example = "cost_apply_risk")
    private String analysisType;

    @Schema(description = "Rule type", example = "threshold")
    private String ruleType;

    @Schema(description = "Whether enabled", example = "true")
    private Boolean enabled;

}
