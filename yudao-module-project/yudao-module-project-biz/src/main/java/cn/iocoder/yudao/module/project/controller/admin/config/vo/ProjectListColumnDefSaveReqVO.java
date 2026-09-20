package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "Admin - Project list column definition save Request VO")
@Data
@Accessors(chain = true)
public class ProjectListColumnDefSaveReqVO {

    @Schema(description = "List column definition ID", example = "1024")
    private Long id;

    @Schema(description = "List view definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "List view definition ID cannot be null")
    private Long viewId;

    @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "amount")
    @NotBlank(message = "Field code cannot be blank")
    @Size(max = 64, message = "Field code cannot exceed 64 characters")
    private String fieldCode;

    @Schema(description = "Column title", example = "Amount")
    @Size(max = 100, message = "Column title cannot exceed 100 characters")
    private String title;

    @Schema(description = "Column width", example = "120")
    @Min(value = 1, message = "Column width must be at least 1")
    private Integer width;

    @Schema(description = "Fixed side: left/right", example = "left")
    @Size(max = 20, message = "Fixed side cannot exceed 20 characters")
    private String fixed;

    @Schema(description = "Column alignment", example = "center")
    @Size(max = 20, message = "Column alignment cannot exceed 20 characters")
    private String align;

    @Schema(description = "Whether visible", example = "true")
    private Boolean visible;

    @Schema(description = "Whether sortable", example = "false")
    private Boolean sortable;

    @Schema(description = "Whether summary column", example = "false")
    private Boolean summary;

    @Schema(description = "Format config")
    private Map<String, Object> formatConfig;

    @Schema(description = "Sort number", example = "10")
    private Integer sortNo;

}
