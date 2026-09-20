package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "Admin - Project form field definition save Request VO")
@Data
@Accessors(chain = true)
public class ProjectFormFieldDefSaveReqVO {

    @Schema(description = "Form field definition ID", example = "1024")
    private Long id;

    @Schema(description = "Form definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "Form definition ID cannot be null")
    private Long formId;

    @Schema(description = "Form group definition ID", example = "30")
    private Long groupId;

    @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "amount")
    @NotBlank(message = "Field code cannot be blank")
    @Size(max = 64, message = "Field code cannot exceed 64 characters")
    private String fieldCode;

    @Schema(description = "Component type", requiredMode = Schema.RequiredMode.REQUIRED, example = "money-input")
    @NotBlank(message = "Component type cannot be blank")
    @Size(max = 50, message = "Component type cannot exceed 50 characters")
    private String componentType;

    @Schema(description = "Field label", example = "Apply Amount")
    @Size(max = 100, message = "Field label cannot exceed 100 characters")
    private String label;

    @Schema(description = "Placeholder", example = "Please enter amount")
    @Size(max = 200, message = "Placeholder cannot exceed 200 characters")
    private String placeholder;

    @Schema(description = "Grid span", example = "12")
    private Integer span;

    @Schema(description = "Whether required", example = "true")
    private Boolean required;

    @Schema(description = "Whether readonly", example = "false")
    private Boolean readonly;

    @Schema(description = "Whether hidden", example = "false")
    private Boolean hidden;

    @Schema(description = "Visible rule")
    private Map<String, Object> visibleRule;

    @Schema(description = "Linkage rule")
    private Map<String, Object> linkageRule;

    @Schema(description = "Component props")
    private Map<String, Object> componentProps;

    @Schema(description = "Sort number", example = "10")
    private Integer sortNo;

}
