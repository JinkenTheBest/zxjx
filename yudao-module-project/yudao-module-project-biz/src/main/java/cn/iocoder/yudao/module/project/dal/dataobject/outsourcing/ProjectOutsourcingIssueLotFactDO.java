package cn.iocoder.yudao.module.project.dal.dataobject.outsourcing;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Confirmed outsourcing issue lot used by receipt FIFO allocation.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingIssueLotFactDO {

    private Long issueItemId;

    private Long orderItemId;

    private Long materialId;

    private BigDecimal issuedQuantity;

    private BigDecimal inventoryUnitCost;

    private Long targetStockLedgerId;

    private LocalDateTime confirmedAt;

}
