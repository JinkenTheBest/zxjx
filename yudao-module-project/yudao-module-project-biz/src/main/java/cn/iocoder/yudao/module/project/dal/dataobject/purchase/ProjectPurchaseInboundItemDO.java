package cn.iocoder.yudao.module.project.dal.dataobject.purchase;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@TableName("project_purchase_inbound_item")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectPurchaseInboundItemDO extends TenantBaseDO {
    @TableId
    private Long id;
    private Long inboundId;
    private Long planItemId;
    private Long materialId;

    private Long warehouseId;

    private String warehouseCode;

    private String warehouseName;
    private String materialName;
    private String specModel;
    private String unit;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private BigDecimal amount;
}
