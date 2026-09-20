package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

@Schema(description = "Admin - Project AI task create Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiTaskCreateReqVO {

    @Schema(description = "Business object type", requiredMode = Schema.RequiredMode.REQUIRED, example = "project")
    @NotBlank(message = "Business object type cannot be blank")
    private String bizType;

    @Schema(description = "Business object ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull(message = "Business object ID cannot be null")
    private Long bizId;

    @Schema(description = "Trigger type", requiredMode = Schema.RequiredMode.REQUIRED, example = "manual")
    @NotBlank(message = "Trigger type cannot be blank")
    private String triggerType;

}
