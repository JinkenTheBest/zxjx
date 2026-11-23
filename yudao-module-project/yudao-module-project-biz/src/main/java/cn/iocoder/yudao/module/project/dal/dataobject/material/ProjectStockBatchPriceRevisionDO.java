package cn.iocoder.yudao.module.project.dal.dataobject.material;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectCreateOnlyDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/** 批次价格版本与真实成本调整单的关联事实；本模型不执行调价。 */
@TableName("project_stock_batch_price_revision")
@KeySequence("project_stock_batch_price_revision_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockBatchPriceRevisionDO extends ProjectCreateOnlyDO {
    @TableId
    private Long id;
    private Long batchId;
    /** 修订版本从1开始。 */
    private Integer version;
    private Long costAdjustmentId;
    private BigDecimal beforeUnitPrice;
    private BigDecimal beforeGrossUnitPrice;
    private BigDecimal beforeTaxRate;
    private BigDecimal beforeNetUnitPrice;
    private BigDecimal afterUnitPrice;
    private BigDecimal afterGrossUnitPrice;
    private BigDecimal afterTaxRate;
    private BigDecimal afterNetUnitPrice;
    private String reason;
}
