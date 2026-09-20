package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.Map;

@Schema(description = "Admin - Project report definition Response VO")
@Data
@Accessors(chain = true)
public class ProjectReportDefRespVO {

    @Schema(description = "Report definition ID", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1024")
    private Long id;

    @Schema(description = "Business object code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project_base")
    private String objectCode;

    @Schema(description = "Report code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project_income_cost_report")
    private String reportCode;

    @Schema(description = "Report name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Project Income Cost Report")
    private String reportName;

    @Schema(description = "Owner type: 0 system, 1 role, 2 user", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "0")
    private Integer ownerType;

    @Schema(description = "Owner ID", example = "100")
    private Long ownerId;

    @Schema(description = "Whether default report", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean defaultFlag;

    @Schema(description = "Filter config")
    private Map<String, Object> filterConfig;

    @Schema(description = "Sort config")
    private Map<String, Object> sortConfig;

    @Schema(description = "Page size", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer pageSize;

}
