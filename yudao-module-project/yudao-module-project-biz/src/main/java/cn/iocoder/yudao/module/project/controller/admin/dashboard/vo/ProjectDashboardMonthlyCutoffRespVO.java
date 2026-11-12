package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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

    @Schema(description = "自然月成本统计开始日期")
    private LocalDate costPeriodStart;
    @Schema(description = "自然月成本统计结束日期")
    private LocalDate costPeriodEnd;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal monthlyProjectCostAmount;
    private List<MonthlyProjectCost> monthlyProjectCosts;
    private List<MonthlyCustomerCost> monthlyCustomerCosts;

    @Data
    @Accessors(chain = true)
    public static class MonthlyProjectCost {
        @JsonSerialize(using = ToStringSerializer.class) private Long projectId;
        private String projectCode;
        private String projectName;
        @JsonSerialize(using = ToStringSerializer.class) private Long customerId;
        private String customerName;
        @JsonSerialize(using = ToStringSerializer.class) private BigDecimal amount;
    }
    @Data
    @Accessors(chain = true)
    public static class MonthlyCustomerCost {
        @JsonSerialize(using = ToStringSerializer.class) private Long customerId;
        private String customerName;
        @JsonSerialize(using = ToStringSerializer.class) private BigDecimal amount;
    }

}
