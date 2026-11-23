package cn.iocoder.yudao.module.project.dal.dataobject.material;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 实际入库批次；原始来源及原价保留，FIFO和价格生效由各业务服务负责。 */
@TableName("project_stock_batch")
@KeySequence("project_stock_batch_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockBatchDO extends TenantBaseDO {
    public static final String SOURCE_STOCK_INITIALIZATION = "stock_initialization";

    @TableId
    private Long id;
    private String sourceType;
    /** 原入库明细ID或真实初始确认ID。 */
    private Long sourceId;
    private Long sourceDocumentId;
    /** 仅采购来源保留采购计划明细ID，初始批次不伪造采购来源。 */
    private Long purchasePlanItemId;
    private Long stockLedgerId;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private Long materialId;
    private String materialCode;
    private String materialName;
    private String specModel;
    private String unit;
    private LocalDateTime inboundTime;
    private BigDecimal inboundQty;
    private BigDecimal remainingQty;
    private BigDecimal originalUnitPrice;
    private BigDecimal originalTaxRate;
    private BigDecimal originalNetUnitPrice;
    private BigDecimal effectiveUnitPrice;
    private BigDecimal effectiveGrossUnitPrice;
    private BigDecimal effectiveTaxRate;
    private BigDecimal effectiveNetUnitPrice;
    private Long effectiveAdjustmentId;
    /** 原始价格版本为0。 */
    private Integer priceVersion;
}
