package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;

@Schema(description = "Admin - Project AI project analysis Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiAnalyzeProjectReqVO {

    @Schema(description = "Project ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull(message = "Project ID cannot be null")
    private Long projectId;

    @Schema(description = "Trigger reason", example = "manual")
    private String triggerReason;

}
