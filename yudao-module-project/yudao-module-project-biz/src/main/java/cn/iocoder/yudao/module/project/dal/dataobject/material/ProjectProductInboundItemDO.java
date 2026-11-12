package cn.iocoder.yudao.module.project.dal.dataobject.material;

import cn.iocoder.yudao.module.project.dal.dataobject.ProjectTenantDO;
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
 * Project product inbound item.
 */
@TableName("project_product_inbound_item")
@KeySequence("project_product_inbound_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectProductInboundItemDO extends ProjectTenantDO {

    @TableId
    private Long id;

    private Long inboundId;

    private Long acceptanceRecordId;

    private Long materialId;

    private Long warehouseId;

    private String warehouseCode;

    private String warehouseName;

    private String productName;

    private String specModel;

    private String unit;

    private BigDecimal qty;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private String remark;

}
