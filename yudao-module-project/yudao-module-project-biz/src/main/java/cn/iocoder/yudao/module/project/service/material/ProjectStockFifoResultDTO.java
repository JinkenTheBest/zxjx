package cn.iocoder.yudao.module.project.service.material;

import lombok.*;
import java.math.BigDecimal;
import java.util.List;

/** 全部小计保持完整乘积；最终有效入账合计保留八位。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockFifoResultDTO {
    private List<Line> lines;
    private BigDecimal totalAmount;
    private BigDecimal bookingAmount;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Line {
        private Long bizItemId;
        private BigDecimal qty;
        private BigDecimal amount;
        private List<Allocation> allocations;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Allocation {
        private Long batchId;
        private Long stockLedgerId;
        private BigDecimal qty;
        private BigDecimal unitPrice;
        private BigDecimal amount;
        private BigDecimal taxRate;
        private BigDecimal netUnitPrice;
        private BigDecimal netAmount;
        private Integer priceVersion;
    }
}
