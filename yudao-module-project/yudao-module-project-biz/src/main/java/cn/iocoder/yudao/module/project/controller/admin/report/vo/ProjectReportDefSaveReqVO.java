package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "Admin - Project report definition save Request VO")
@Data
@Accessors(chain = true)
public class ProjectReportDefSaveReqVO {

    @Schema(description = "Report definition ID", example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project_base")
    @NotBlank(message = "Business object code cannot be blank")
    @Size(max = 64, message = "Business object code cannot exceed 64 characters")
    private String objectCode;

    @Schema(description = "Report code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project_income_cost_report")
    @NotBlank(message = "Report code cannot be blank")
    @Size(max = 64, message = "Report code cannot exceed 64 characters")
    private String reportCode;

    @Schema(description = "Report name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Project Income Cost Report")
    @NotBlank(message = "Report name cannot be blank")
    @Size(max = 100, message = "Report name cannot exceed 100 characters")
    private String reportName;

    @Schema(description = "Owner type: 0 system, 1 role, 2 user", example = "0")
    private Integer ownerType;

    @Schema(description = "Owner ID", example = "100")
    private Long ownerId;

    @Schema(description = "Whether default report", example = "false")
    private Boolean defaultFlag;

    @Schema(description = "Filter config")
    private Map<String, Object> filterConfig;

    @Schema(description = "Sort config")
    private Map<String, Object> sortConfig;

    @Schema(description = "Page size", example = "20")
    @Min(value = 1, message = "Page size must be at least 1")
    private Integer pageSize;

}
