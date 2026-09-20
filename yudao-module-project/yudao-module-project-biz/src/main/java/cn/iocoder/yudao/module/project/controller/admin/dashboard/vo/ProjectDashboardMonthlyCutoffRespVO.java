package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Admin - Project dashboard monthly cutoff response")
@Data
@Accessors(chain = true)
public class ProjectDashboardMonthlyCutoffRespVO {

    @Schema(description = "Cutoff date")
    private LocalDate asOfDate;

    @Schema(description = "Period start date")
    private LocalDate periodStart;

    @Schema(description = "Period end date")
    private LocalDate periodEnd;

    @Schema(description = "Snapshot reconstruction mode", example = "current_state_approximation")
    private String reconstructionMode;

    @Schema(description = "Ordered project count", example = "12")
    private Long orderProjectCount;

    @Schema(description = "Ordered project contract amount", example = "1200000.00")
    private BigDecimal orderAmount;

    @Schema(description = "Approved receipt count", example = "8")
    private Long approvedReceiptCount;

    @Schema(description = "Approved receipt amount", example = "800000.00")
    private BigDecimal approvedReceiptAmount;

}
