package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "Admin - Project form definition Response VO")
@Data
public class ProjectFormDefRespVO {

    @Schema(description = "Form definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    private String objectCode;

    @Schema(description = "Form code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply_create")
    private String formCode;

    @Schema(description = "Form name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Cost Apply Create")
    private String formName;

    @Schema(description = "Form scene", requiredMode = Schema.RequiredMode.REQUIRED, example = "create")
    private String scene;

    @Schema(description = "Version", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer version;

    @Schema(description = "Whether active", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean activeFlag;

    @Schema(description = "Layout config")
    private Map<String, Object> layoutConfig;

}
