package cn.iocoder.yudao.module.project.service.material;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockMutationDTO {

    private Long materialId;

    private Long projectId;

    private String warehouseCode;

    private String warehouseName;

    private String direction;

    private BigDecimal quantity;

    private String unit;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private String idempotencyKey;

    private Long reverseSourceLedgerId;

    private Boolean existingScopeRequired;

}
