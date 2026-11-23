package cn.iocoder.yudao.module.project.dal.dataobject.stockcost;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 库存成本调整申请：一单一原采购入库批次，未发生事实保留NULL。 */
@TableName("project_stock_cost_adjustment")
@KeySequence("project_stock_cost_adjustment_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockCostAdjustmentDO extends TenantBaseDO {
    @TableId
    private Long id;
    private String adjustmentNo;
    private String requestKey;
    private Long sourceDocumentId;
    private String sourceDocumentNo;
    private Long sourceItemId;
    private Long purchasePlanItemId;
    private Long batchId;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private Long materialId;
    private String materialCode;
    private String materialName;
    private String specModel;
    private String unit;
    /** 完整原入库量；本申请调整数量等于此值。 */
    private BigDecimal inboundQty;
    private BigDecimal originalUnitPrice;
    private BigDecimal targetUnitPrice;
    private BigDecimal taxRate;
    private BigDecimal netTargetUnitPrice;
    private String reason;
    private String status;
    private Integer checkRound;
    private Integer checkedPriceVersion;
    private BigDecimal checkedUnitPrice;
    private BigDecimal checkedGrossUnitPrice;
    private BigDecimal checkedTaxRate;
    private BigDecimal checkedNetUnitPrice;
    private Long checkerUserId;
    private LocalDateTime checkTime;
    private Long applicantUserId;
    private LocalDateTime submitTime;
    private Long financeUserId;
    private LocalDateTime financeTime;
    private String decisionReason;
    private String processDefinitionKey;
    private String processInstanceId;
    private BigDecimal beforeUnitPrice;
    private BigDecimal beforeGrossUnitPrice;
    private BigDecimal beforeTaxRate;
    private BigDecimal beforeNetUnitPrice;
    private BigDecimal beforeAmount;
    private BigDecimal afterAmount;
    private BigDecimal differenceAmount;
    private BigDecimal remainingQty;
    private BigDecimal beforeRemainingAmount;
    private BigDecimal afterRemainingAmount;
}
