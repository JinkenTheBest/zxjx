package cn.iocoder.yudao.module.project.dal.dataobject.material;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectCreateOnlyDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/** 出库行的批次耗用事实；单价、金额和版本为耗用时快照，不随批次有效价覆盖。 */
@TableName("project_stock_batch_consumption")
@KeySequence("project_stock_batch_consumption_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockBatchConsumptionDO extends ProjectCreateOnlyDO {
    @TableId
    private Long id;
    private Long batchId;
    private Long stockLedgerId;
    /** 沿库存流水业务类型；领料成本来源仍为material_requisition + bizId。 */
    private String bizType;
    private Long bizId;
    private Long bizItemId;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    /** 4位数量与8位价格的完整乘积，汇总前不截为2位。 */
    private BigDecimal amount;
    private BigDecimal taxRate;
    private BigDecimal netUnitPrice;
    private BigDecimal netAmount;
    private Integer priceVersion;
}
