package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "Admin - Project list view definition save Request VO")
@Data
@Accessors(chain = true)
public class ProjectListViewDefSaveReqVO {

    @Schema(description = "List view definition ID", example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    @NotBlank(message = "Business object code cannot be blank")
    @Size(max = 64, message = "Business object code cannot exceed 64 characters")
    private String objectCode;

    @Schema(description = "List view code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply_list")
    @NotBlank(message = "List view code cannot be blank")
    @Size(max = 64, message = "List view code cannot exceed 64 characters")
    private String viewCode;

    @Schema(description = "List view name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Cost Apply List")
    @NotBlank(message = "List view name cannot be blank")
    @Size(max = 100, message = "List view name cannot exceed 100 characters")
    private String viewName;

    @Schema(description = "List view scene", requiredMode = Schema.RequiredMode.REQUIRED, example = "list")
    @NotBlank(message = "List view scene cannot be blank")
    @Size(max = 50, message = "List view scene cannot exceed 50 characters")
    private String scene;

    @Schema(description = "Owner type: 0 system, 1 role, 2 user", example = "0")
    private Integer ownerType;

    @Schema(description = "Owner ID", example = "100")
    private Long ownerId;

    @Schema(description = "Whether default view", example = "false")
    private Boolean defaultFlag;

    @Schema(description = "Filter config")
    private Map<String, Object> filterConfig;

    @Schema(description = "Sort config")
    private Map<String, Object> sortConfig;

    @Schema(description = "Page size", example = "20")
    @Min(value = 1, message = "Page size must be at least 1")
    private Integer pageSize;

}
