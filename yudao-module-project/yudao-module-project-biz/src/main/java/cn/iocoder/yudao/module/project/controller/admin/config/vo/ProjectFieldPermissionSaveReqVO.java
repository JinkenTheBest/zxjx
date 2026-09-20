package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Schema(description = "Admin - Project field permission save Request VO")
@Data
@Accessors(chain = true)
public class ProjectFieldPermissionSaveReqVO {

    @Schema(description = "Permission ID", example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    @NotBlank(message = "Business object code cannot be blank")
    @Size(max = 64, message = "Business object code cannot exceed 64 characters")
    private String objectCode;

    @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "amount")
    @NotBlank(message = "Field code cannot be blank")
    @Size(max = 64, message = "Field code cannot exceed 64 characters")
    private String fieldCode;

    @Schema(description = "Role ID", example = "200")
    private Long roleId;

    @Schema(description = "User ID", example = "99")
    private Long userId;

    @Schema(description = "Scene", requiredMode = Schema.RequiredMode.REQUIRED, example = "approve")
    @NotBlank(message = "Scene cannot be blank")
    @Size(max = 50, message = "Scene cannot exceed 50 characters")
    private String scene;

    @Schema(description = "Whether visible", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "Visible cannot be null")
    private Boolean visible;

    @Schema(description = "Whether editable", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "Editable cannot be null")
    private Boolean editable;

}
