package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "Admin - Project field definition Response VO")
@Data
public class ProjectFieldDefRespVO {

    @Schema(description = "Field definition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    private String objectCode;

    @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "amount")
    private String fieldCode;

    @Schema(description = "Field name", requiredMode = Schema.RequiredMode.REQUIRED, example = "Amount")
    private String fieldName;

    @Schema(description = "Field type", requiredMode = Schema.RequiredMode.REQUIRED, example = "money")
    private String fieldType;

    @Schema(description = "Whether core field", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean coreFlag;

    @Schema(description = "Physical column", example = "amount")
    private String physicalColumn;

    @Schema(description = "Data source type", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer dataSourceType;

    @Schema(description = "Data source config")
    private Map<String, Object> dataSourceConfig;

    @Schema(description = "Default value", example = "0")
    private String defaultValue;

    @Schema(description = "Whether required", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean required;

    @Schema(description = "Whether unique", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean uniqueFlag;

    @Schema(description = "Whether readonly", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean readonlyFlag;

    @Schema(description = "Whether searchable", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean searchable;

    @Schema(description = "Whether sortable", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean sortable;

    @Schema(description = "Whether groupable", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean groupable;

    @Schema(description = "Whether exportable", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean exportable;

    @Schema(description = "Formula expression")
    private String formulaExpr;

    @Schema(description = "Validate rule")
    private Map<String, Object> validateRule;

    @Schema(description = "Extra config")
    private Map<String, Object> extraConfig;

    @Schema(description = "Sort number", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer sortNo;

    @Schema(description = "Status", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

}
