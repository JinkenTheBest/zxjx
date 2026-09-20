package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "Admin - Project field permission Response VO")
@Data
public class ProjectFieldPermissionRespVO {

    @Schema(description = "Permission ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    private String objectCode;

    @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "amount")
    private String fieldCode;

    @Schema(description = "Role ID", example = "200")
    private Long roleId;

    @Schema(description = "User ID", example = "99")
    private Long userId;

    @Schema(description = "Scene", requiredMode = Schema.RequiredMode.REQUIRED, example = "approve")
    private String scene;

    @Schema(description = "Whether visible", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean visible;

    @Schema(description = "Whether editable", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean editable;

}
