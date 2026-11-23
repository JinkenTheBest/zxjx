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
public class ProjectStockAdjustReqDTO {

    private Long materialId;

    private Long projectId;

    private String warehouseCode;

    private String warehouseName;

    private String unit;

    private BigDecimal qty;

    private BigDecimal unitPrice;

    private BigDecimal amount;
    private BigDecimal taxRate;
    private BigDecimal netUnitPrice;
    private BigDecimal netAmount;

    private String bizType;

    private String bizNo;

    private Long bizId;

    private Long bizItemId;

    // 仅供可信业务入口传入实际操作人；未传入时沿用当前登录人。
    private Long operatorUserId;

    private String idempotencyKey;

    private Boolean reverseFlag;

    private Long reverseSourceId;

    private String reverseSourceIdempotencyKey;

}
