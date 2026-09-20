package cn.iocoder.yudao.module.project.dal.dataobject.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;

/**
 * Project outsourcing output cost allocation.
 */
@TableName("project_outsourcing_output_cost_allocation")
@KeySequence("project_outsourcing_output_cost_allocation_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingOutputCostAllocationDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long outputReceiptItemId;

    private Long consumptionAllocationId;

    private BigDecimal allocatedInputQuantity;

    private BigDecimal allocatedInputCost;

    private BigDecimal outputQuantity;

    private BigDecimal serviceGrossAmount;

    private BigDecimal serviceNetAmount;

    private BigDecimal serviceTaxAmount;

    private BigDecimal outputUnitCost;

    private BigDecimal roundingRemainder;

}
