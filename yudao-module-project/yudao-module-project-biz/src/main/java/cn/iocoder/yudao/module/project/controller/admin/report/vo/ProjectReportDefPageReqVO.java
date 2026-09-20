package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project report definition page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectReportDefPageReqVO extends PageParam {

    @Schema(description = "Business object code", example = "project_base")
    private String objectCode;

    @Schema(description = "Report code", example = "project_income_cost_report")
    private String reportCode;

    @Schema(description = "Report name", example = "Project Income Cost Report")
    private String reportName;

    @Schema(description = "Owner type: 0 system, 1 role, 2 user", example = "0")
    private Integer ownerType;

    @Schema(description = "Whether default report", example = "false")
    private Boolean defaultFlag;

}
