package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "Admin - Project form field definition Response VO")
@Data
public class ProjectFormFieldDefRespVO {

    @Schema(description = "Form field definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "Form definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long formId;

    @Schema(description = "Form group definition ID", example = "30")
    private Long groupId;

    @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "amount")
    private String fieldCode;

    @Schema(description = "Component type", requiredMode = Schema.RequiredMode.REQUIRED, example = "money-input")
    private String componentType;

    @Schema(description = "Field label", example = "Apply Amount")
    private String label;

    @Schema(description = "Placeholder", example = "Please enter amount")
    private String placeholder;

    @Schema(description = "Grid span", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Integer span;

    @Schema(description = "Whether required", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean required;

    @Schema(description = "Whether readonly", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean readonly;

    @Schema(description = "Whether hidden", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean hidden;

    @Schema(description = "Visible rule")
    private Map<String, Object> visibleRule;

    @Schema(description = "Linkage rule")
    private Map<String, Object> linkageRule;

    @Schema(description = "Component props")
    private Map<String, Object> componentProps;

    @Schema(description = "Sort number", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer sortNo;

}
