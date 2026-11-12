package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Admin - Project dashboard customer trend response")
@Data
@Accessors(chain = true)
public class ProjectDashboardCustomerTrendRespVO {

    @Schema(description = "Approved receipt record count", example = "12")
    private Long approvedReceiptCount;

    @Schema(description = "Total approved receipt amount", example = "800000.00")
    private BigDecimal approvedReceiptAmount;

    @Schema(description = "Customer receipt trend sorted by receipt date and customer name")
    private List<CustomerTrendItemRespVO> trendList;

    @Schema(description = "Customer receipt trend item")
    @Data
    @Accessors(chain = true)
    public static class CustomerTrendItemRespVO {

        private Long customerId;

        @Schema(description = "Receipt date")
        private LocalDate receiptDate;

        @Schema(description = "Customer name", example = "Customer A")
        private String customerName;

        @Schema(description = "Approved receipt amount", example = "120000.00")
        private BigDecimal receiptAmount;

        @Schema(description = "Approved receipt count", example = "2")
        private Long receiptCount;

    }

}
