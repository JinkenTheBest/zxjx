package cn.iocoder.yudao.module.project.dal.dataobject.material;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectCreateOnlyDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;

/**
 * Project stock ledger.
 */
@TableName("project_stock_ledger")
@KeySequence("project_stock_ledger_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockLedgerDO extends ProjectCreateOnlyDO {

    @TableId
    private Long id;

    private Long materialId;

    private Long projectId;

    private String bizType;

    private String bizNo;

    private Long bizId;

    private Long bizItemId;

    private String direction;

    private String warehouseCode;

    private String warehouseName;

    private BigDecimal changeQty;

    private BigDecimal beforeQty;

    private BigDecimal afterQty;

    private BigDecimal beforeAvailableQty;

    private BigDecimal afterAvailableQty;

    /** 原数量快照口径：material=物料总量，warehouse=分仓。 */
    private String quantityScope;
    private BigDecimal totalBeforeQty;
    private BigDecimal totalAfterQty;
    private BigDecimal totalBeforeAvailableQty;
    private BigDecimal totalAfterAvailableQty;
    /** 无指定仓库操作的逐仓变动快照JSON。 */
    private String scopeChanges;


    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private BigDecimal unitPrice;

    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;
    private BigDecimal taxRate;
    private BigDecimal netUnitPrice;
    private BigDecimal netAmount;

    private String idempotencyKey;

    private Boolean reverseFlag;

    private Long reverseSourceId;

}
