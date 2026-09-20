package cn.iocoder.yudao.module.project.dal.dataobject.outsourcing;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Confirmed receipt service totals used by cumulative-delta pricing.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReceiptServiceFactDO {

    private Long orderItemId;

    private BigDecimal receiptQuantity;

    private BigDecimal grossAmount;

    private BigDecimal netAmount;

    private BigDecimal taxAmount;

}
