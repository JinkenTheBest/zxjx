package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Schema(description = "Admin - Project AI feedback submit Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiFeedbackSubmitReqVO {

    @Schema(description = "AI result ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    @NotNull(message = "AI result ID cannot be null")
    private Long resultId;

    @Schema(description = "Feedback type: adopt/ignore/correct", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "correct")
    @NotBlank(message = "Feedback type cannot be blank")
    private String feedbackType;

    @Schema(description = "Feedback content")
    @Size(max = 2000, message = "Feedback content cannot exceed 2000 characters")
    private String feedbackContent;

}
