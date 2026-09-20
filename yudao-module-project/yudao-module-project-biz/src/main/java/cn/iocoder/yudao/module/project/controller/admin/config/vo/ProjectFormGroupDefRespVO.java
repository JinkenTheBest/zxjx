package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "Admin - Project form group definition Response VO")
@Data
public class ProjectFormGroupDefRespVO {

    @Schema(description = "Form group definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "Form definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long formId;

    @Schema(description = "Group code", requiredMode = Schema.RequiredMode.REQUIRED, example = "apply")
    private String groupCode;

    @Schema(description = "Group name", requiredMode = Schema.RequiredMode.REQUIRED, example = "Apply Info")
    private String groupName;

    @Schema(description = "Icon", example = "ep:document")
    private String icon;

    @Schema(description = "Whether collapsible", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean collapsible;

    @Schema(description = "Whether expanded by default", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean defaultExpand;

    @Schema(description = "Visible rule")
    private Map<String, Object> visibleRule;

    @Schema(description = "Sort number", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer sortNo;

}
