package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "Admin - Project form definition save Request VO")
@Data
@Accessors(chain = true)
public class ProjectFormDefSaveReqVO {

    @Schema(description = "Form definition ID", example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    @NotBlank(message = "Business object code cannot be blank")
    @Size(max = 64, message = "Business object code cannot exceed 64 characters")
    private String objectCode;

    @Schema(description = "Form code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply_create")
    @NotBlank(message = "Form code cannot be blank")
    @Size(max = 64, message = "Form code cannot exceed 64 characters")
    private String formCode;

    @Schema(description = "Form name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Cost Apply Create")
    @NotBlank(message = "Form name cannot be blank")
    @Size(max = 100, message = "Form name cannot exceed 100 characters")
    private String formName;

    @Schema(description = "Form scene", requiredMode = Schema.RequiredMode.REQUIRED, example = "create")
    @NotBlank(message = "Form scene cannot be blank")
    @Size(max = 50, message = "Form scene cannot exceed 50 characters")
    private String scene;

    @Schema(description = "Version", example = "1")
    private Integer version;

    @Schema(description = "Whether active", example = "true")
    private Boolean activeFlag;

    @Schema(description = "Layout config")
    private Map<String, Object> layoutConfig;

}
