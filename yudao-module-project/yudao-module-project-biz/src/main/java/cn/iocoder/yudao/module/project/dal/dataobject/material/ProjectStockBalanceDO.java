package cn.iocoder.yudao.module.project.dal.dataobject.material;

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
 * Project stock balance.
 */
@TableName("project_stock_balance")
@KeySequence("project_stock_balance_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockBalanceDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long materialId;

    private Long projectId;

    private String warehouseCode;

    private String warehouseName;

    private BigDecimal currentQty;

    private BigDecimal availableQty;

    private BigDecimal lockedQty;

    private String unit;

    private Integer version;

    private String remark;

}
