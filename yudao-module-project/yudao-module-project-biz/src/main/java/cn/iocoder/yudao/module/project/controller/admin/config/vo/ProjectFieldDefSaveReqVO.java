package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "Admin - Project field definition save Request VO")
@Data
@Accessors(chain = true)
public class ProjectFieldDefSaveReqVO {

    @Schema(description = "Field definition ID", example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "cost_apply")
    @NotBlank(message = "Business object code cannot be blank")
    @Size(max = 64, message = "Business object code cannot exceed 64 characters")
    private String objectCode;

    @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "amount")
    @NotBlank(message = "Field code cannot be blank")
    @Size(max = 64, message = "Field code cannot exceed 64 characters")
    private String fieldCode;

    @Schema(description = "Field name", requiredMode = Schema.RequiredMode.REQUIRED, example = "Amount")
    @NotBlank(message = "Field name cannot be blank")
    @Size(max = 100, message = "Field name cannot exceed 100 characters")
    private String fieldName;

    @Schema(description = "Field type", requiredMode = Schema.RequiredMode.REQUIRED, example = "money")
    @NotBlank(message = "Field type cannot be blank")
    @Size(max = 50, message = "Field type cannot exceed 50 characters")
    private String fieldType;

    @Schema(description = "Whether core field", example = "false")
    private Boolean coreFlag;

    @Schema(description = "Physical column", example = "amount")
    @Size(max = 64, message = "Physical column cannot exceed 64 characters")
    private String physicalColumn;

    @Schema(description = "Data source type", example = "0")
    private Integer dataSourceType;

    @Schema(description = "Data source config")
    private Map<String, Object> dataSourceConfig;

    @Schema(description = "Default value", example = "0")
    @Size(max = 500, message = "Default value cannot exceed 500 characters")
    private String defaultValue;

    @Schema(description = "Whether required", example = "false")
    private Boolean required;

    @Schema(description = "Whether unique", example = "false")
    private Boolean uniqueFlag;

    @Schema(description = "Whether readonly", example = "false")
    private Boolean readonlyFlag;

    @Schema(description = "Whether searchable", example = "false")
    private Boolean searchable;

    @Schema(description = "Whether sortable", example = "false")
    private Boolean sortable;

    @Schema(description = "Whether groupable", example = "false")
    private Boolean groupable;

    @Schema(description = "Whether exportable", example = "true")
    private Boolean exportable;

    @Schema(description = "Formula expression")
    @Size(max = 1000, message = "Formula expression cannot exceed 1000 characters")
    private String formulaExpr;

    @Schema(description = "Validate rule")
    private Map<String, Object> validateRule;

    @Schema(description = "Extra config")
    private Map<String, Object> extraConfig;

    @Schema(description = "Sort number", example = "10")
    private Integer sortNo;

    @Schema(description = "Status", example = "0")
    private Integer status;

}
