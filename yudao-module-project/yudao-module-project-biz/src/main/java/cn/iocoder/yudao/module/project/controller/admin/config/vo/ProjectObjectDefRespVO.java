package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "Admin - Project business object definition Response VO")
@Data
public class ProjectObjectDefRespVO {

    @Schema(description = "Business object definition ID", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    private String objectCode;

    @Schema(description = "Business object name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Cost Apply")
    private String objectName;

    @Schema(description = "Physical table name", example = "project_cost_apply")
    private String tableName;

    @Schema(description = "Object type", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer objectType;

    @Schema(description = "Whether process is enabled", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "true")
    private Boolean enableProcess;

    @Schema(description = "Default process definition key", example = "project_cost_apply")
    private String defaultProcessKey;

    @Schema(description = "Status", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "Remark")
    private String remark;

}
