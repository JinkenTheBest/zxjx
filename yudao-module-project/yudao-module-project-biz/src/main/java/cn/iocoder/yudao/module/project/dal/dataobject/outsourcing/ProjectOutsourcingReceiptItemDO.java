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
 * Project outsourcing receipt item.
 */
@TableName("project_outsourcing_receipt_item")
@KeySequence("project_outsourcing_receipt_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReceiptItemDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long receiptId;

    private Long orderItemId;

    private String itemType;

    private Long materialId;

    private String materialCodeSnapshot;

    private String materialNameSnapshot;

    private String specModelSnapshot;

    private String unitSnapshot;

    private BigDecimal quantity;

    private String sourceWarehouseCode;

    private String sourceWarehouseName;

    private String targetWarehouseCode;

    private String targetWarehouseName;

    private Long sourceStockLedgerId;

    private Long targetStockLedgerId;

}
