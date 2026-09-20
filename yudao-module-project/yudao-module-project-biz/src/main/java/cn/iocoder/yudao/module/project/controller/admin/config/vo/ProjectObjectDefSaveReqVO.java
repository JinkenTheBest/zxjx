package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Schema(description = "Admin - Project business object definition save Request VO")
@Data
@Accessors(chain = true)
public class ProjectObjectDefSaveReqVO {

    @Schema(description = "Business object definition ID", example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    @NotBlank(message = "Business object code cannot be blank")
    @Size(max = 64, message = "Business object code cannot exceed 64 characters")
    private String objectCode;

    @Schema(description = "Business object name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Cost Apply")
    @NotBlank(message = "Business object name cannot be blank")
    @Size(max = 100, message = "Business object name cannot exceed 100 characters")
    private String objectName;

    @Schema(description = "Physical table name", example = "project_cost_apply")
    @Size(max = 100, message = "Physical table name cannot exceed 100 characters")
    private String tableName;

    @Schema(description = "Object type", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "Object type cannot be null")
    private Integer objectType;

    @Schema(description = "Whether process is enabled", example = "true")
    private Boolean enableProcess;

    @Schema(description = "Default process definition key", example = "project_cost_apply")
    @Size(max = 100, message = "Default process definition key cannot exceed 100 characters")
    private String defaultProcessKey;

    @Schema(description = "Status", example = "0")
    private Integer status;

    @Schema(description = "Remark")
    @Size(max = 500, message = "Remark cannot exceed 500 characters")
    private String remark;

}
