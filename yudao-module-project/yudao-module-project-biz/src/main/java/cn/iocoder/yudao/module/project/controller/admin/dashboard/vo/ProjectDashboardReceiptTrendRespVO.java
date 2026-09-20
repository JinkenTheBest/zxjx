package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Admin - Project dashboard receipt trend response")
@Data
@Accessors(chain = true)
public class ProjectDashboardReceiptTrendRespVO {

    @Schema(description = "Total approved receipt amount", example = "800000.00")
    private BigDecimal totalReceiptAmount;

    @Schema(description = "Total approved receipt count", example = "18")
    private Long totalReceiptCount;

    @Schema(description = "Receipt trend list sorted by receipt date ascending")
    private List<ReceiptTrendItemRespVO> trendList;

    @Schema(description = "Receipt trend item")
    @Data
    @Accessors(chain = true)
    public static class ReceiptTrendItemRespVO {

        @Schema(description = "Receipt date")
        private LocalDate receiptDate;

        @Schema(description = "Approved receipt amount on this date", example = "120000.00")
        private BigDecimal receiptAmount;

        @Schema(description = "Approved receipt count on this date", example = "2")
        private Long receiptCount;

    }

}
