package cn.iocoder.yudao.module.project.dal.dataobject.warehouse;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;

@TableName("project_warehouse")
@KeySequence("project_warehouse_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectWarehouseDO extends TenantBaseDO {
    @TableId
    private Long id;
    private String code;
    private String name;
    /** 首次库存确认是否必须提供单价；原仓库保持必填。 */
    private Boolean initialPriceRequired;
    private Integer status;
}
