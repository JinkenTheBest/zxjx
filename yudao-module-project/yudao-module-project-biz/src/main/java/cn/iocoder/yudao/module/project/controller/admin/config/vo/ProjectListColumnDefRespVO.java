package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "Admin - Project list column definition Response VO")
@Data
public class ProjectListColumnDefRespVO {

    @Schema(description = "List column definition ID", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1024")
    private Long id;

    @Schema(description = "List view definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long viewId;

    @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "amount")
    private String fieldCode;

    @Schema(description = "Column title", example = "Amount")
    private String title;

    @Schema(description = "Column width", example = "120")
    private Integer width;

    @Schema(description = "Fixed side: left/right", example = "left")
    private String fixed;

    @Schema(description = "Column alignment", requiredMode = Schema.RequiredMode.REQUIRED, example = "center")
    private String align;

    @Schema(description = "Whether visible", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean visible;

    @Schema(description = "Whether sortable", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean sortable;

    @Schema(description = "Whether summary column", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean summary;

    @Schema(description = "Format config")
    private Map<String, Object> formatConfig;

    @Schema(description = "Sort number", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer sortNo;

}
