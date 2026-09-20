package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingOrderItemDTO {

    private Long id;

    private String itemRole;

    private Long returnOfItemId;

    private Long materialId;

    private BigDecimal plannedQuantity;

    private String settlementBasis;

    private BigDecimal taxIncludedUnitPrice;

    private BigDecimal taxRate;

}
