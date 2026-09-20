package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

@Schema(description = "Admin - Project dashboard summary response")
@Data
@Accessors(chain = true)
public class ProjectDashboardSummaryRespVO {

    @Schema(description = "Project count", example = "128")
    private Long projectCount;

    @Schema(description = "In-progress project count", example = "32")
    private Long inProgressProjectCount;

    @Schema(description = "Finished project count", example = "80")
    private Long finishedProjectCount;

    @Schema(description = "Overdue active project count", example = "6")
    private Long overdueProjectCount;

    @Schema(description = "Project process task count", example = "240")
    private Long processTaskCount;

    @Schema(description = "In-progress process task count", example = "42")
    private Long inProgressProcessTaskCount;

    @Schema(description = "Current user's pending project approval count", example = "5")
    private Long todoApprovalCount;

    @Schema(description = "Today's normal work report count", example = "18")
    private Long todayWorkReportCount;

    @Schema(description = "Total contract amount", example = "1200000.00")
    private BigDecimal totalContractAmount;

    @Schema(description = "Total received amount", example = "800000.00")
    private BigDecimal totalReceivedAmount;

    @Schema(description = "Unreceived amount", example = "400000.00")
    private BigDecimal unreceivedAmount;

    @Schema(description = "Total project cost amount", example = "650000.00")
    private BigDecimal totalCostAmount;

    @Schema(description = "Total project profit amount", example = "550000.00")
    private BigDecimal totalProfitAmount;

    @Schema(description = "Average project profit rate", example = "0.4583")
    private BigDecimal averageProfitRate;

    @Schema(description = "Average project progress percent", example = "35.5000")
    private BigDecimal averageProgressPercent;

}
