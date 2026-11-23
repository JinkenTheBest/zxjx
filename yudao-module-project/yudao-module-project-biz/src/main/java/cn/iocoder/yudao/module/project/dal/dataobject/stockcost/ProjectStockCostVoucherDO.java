package cn.iocoder.yudao.module.project.dal.dataobject.stockcost;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectCreateOnlyDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 红蓝计价事实：数量为带符号计价数量，不产生实物收发。 */
@TableName("project_stock_cost_voucher")
@KeySequence("project_stock_cost_voucher_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockCostVoucherDO extends ProjectCreateOnlyDO {
    @TableId
    private Long id;
    private Long adjustmentId;
    private String voucherNo;
    private String voucherType;
    private Long sourceDocumentId;
    private String sourceDocumentNo;
    private Long sourceItemId;
    private Long batchId;
    /** RED为负、BLUE为正；仅计价数量。 */
    private BigDecimal quantity;
    /** RED允许原有效价为0，BLUE必须大于0。 */
    private BigDecimal unitPrice;
    /** 带符号完整乘积quantity×unitPrice。 */
    private BigDecimal amount;
    private BigDecimal grossUnitPrice;
    private BigDecimal taxRate;
    private BigDecimal netUnitPrice;
    private BigDecimal netAmount;
    private Long operatorUserId;
    private LocalDateTime operateTime;
}
