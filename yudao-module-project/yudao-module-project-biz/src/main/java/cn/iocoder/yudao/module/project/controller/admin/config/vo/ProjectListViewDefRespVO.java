package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "Admin - Project list view definition Response VO")
@Data
public class ProjectListViewDefRespVO {

    @Schema(description = "List view definition ID", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    private String objectCode;

    @Schema(description = "List view code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply_list")
    private String viewCode;

    @Schema(description = "List view name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Cost Apply List")
    private String viewName;

    @Schema(description = "List view scene", requiredMode = Schema.RequiredMode.REQUIRED, example = "list")
    private String scene;

    @Schema(description = "Owner type: 0 system, 1 role, 2 user", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "0")
    private Integer ownerType;

    @Schema(description = "Owner ID", example = "100")
    private Long ownerId;

    @Schema(description = "Whether default view", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean defaultFlag;

    @Schema(description = "Filter config")
    private Map<String, Object> filterConfig;

    @Schema(description = "Sort config")
    private Map<String, Object> sortConfig;

    @Schema(description = "Page size", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer pageSize;

}
