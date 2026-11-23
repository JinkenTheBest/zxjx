package cn.iocoder.yudao.module.project.dal.dataobject.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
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
 * Project outsourcing order item.
 */
@TableName("project_outsourcing_order_item")
@KeySequence("project_outsourcing_order_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingOrderItemDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long orderId;

    private String itemRole;

    private Long returnOfItemId;

    private Long materialId;

    private String materialCodeSnapshot;

    private String materialNameSnapshot;

    private String specModelSnapshot;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String unitSnapshot;

    private BigDecimal plannedQuantity;

    private BigDecimal cancelledQuantity;

    private String settlementBasis;

    private BigDecimal settlementQuantity;

    private BigDecimal taxIncludedUnitPrice;

    private BigDecimal taxRate;

    private BigDecimal netUnitPrice;

    private String remark;

}
