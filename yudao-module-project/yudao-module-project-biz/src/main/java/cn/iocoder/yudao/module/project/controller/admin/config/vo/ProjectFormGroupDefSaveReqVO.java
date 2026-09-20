package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "Admin - Project form group definition save Request VO")
@Data
@Accessors(chain = true)
public class ProjectFormGroupDefSaveReqVO {

    @Schema(description = "Form group definition ID", example = "1024")
    private Long id;

    @Schema(description = "Form definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "Form definition ID cannot be null")
    private Long formId;

    @Schema(description = "Group code", requiredMode = Schema.RequiredMode.REQUIRED, example = "apply")
    @NotBlank(message = "Group code cannot be blank")
    @Size(max = 64, message = "Group code cannot exceed 64 characters")
    private String groupCode;

    @Schema(description = "Group name", requiredMode = Schema.RequiredMode.REQUIRED, example = "Apply Info")
    @NotBlank(message = "Group name cannot be blank")
    @Size(max = 100, message = "Group name cannot exceed 100 characters")
    private String groupName;

    @Schema(description = "Icon", example = "ep:document")
    @Size(max = 100, message = "Icon cannot exceed 100 characters")
    private String icon;

    @Schema(description = "Whether collapsible", example = "true")
    private Boolean collapsible;

    @Schema(description = "Whether expanded by default", example = "true")
    private Boolean defaultExpand;

    @Schema(description = "Visible rule")
    private Map<String, Object> visibleRule;

    @Schema(description = "Sort number", example = "10")
    private Integer sortNo;

}
