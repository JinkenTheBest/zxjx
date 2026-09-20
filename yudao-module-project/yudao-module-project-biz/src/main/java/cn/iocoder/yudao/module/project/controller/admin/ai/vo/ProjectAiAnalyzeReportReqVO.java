package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;

@Schema(description = "Admin - Project AI report analysis request")
@Data
@Accessors(chain = true)
public class ProjectAiAnalyzeReportReqVO {

    @Schema(description = "Report code", requiredMode = Schema.RequiredMode.REQUIRED, example = "expense")
    @NotBlank(message = "Report code cannot be blank")
    private String reportCode;

    @Schema(description = "Trigger reason", example = "manual")
    private String triggerReason;

}
