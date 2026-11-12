package cn.iocoder.yudao.module.project.dal.dataobject.stockcost;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectCreateOnlyDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 调整影响审计：不加入有效成本合计，原发生日期不变。 */
@TableName("project_stock_cost_impact")
@KeySequence("project_stock_cost_impact_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockCostImpactDO extends ProjectCreateOnlyDO {
    @TableId
    private Long id;
    private Long adjustmentId;
    private Long requisitionId;
    private String requisitionNo;
    private String ownerType;
    private Long projectId;
    private Long costLedgerId;
    private String sourceType;
    private Long sourceId;
    private LocalDate occurDate;
    /** 该原领料耗用本次调整批次的数量。 */
    private BigDecimal consumedQty;
    /** 原领料整单完整计算金额，包含其它批次。 */
    private BigDecimal beforeCalculationAmount;
    /** 调整后原领料整单完整计算金额，包含其它批次。 */
    private BigDecimal afterCalculationAmount;
    private BigDecimal beforeAmount;
    private BigDecimal afterAmount;
    private BigDecimal differenceAmount;
    private Long operatorUserId;
    private LocalDateTime operateTime;
}
