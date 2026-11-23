package cn.iocoder.yudao.module.project.dal.dataobject.freight;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
import java.math.BigDecimal;
@TableName("project_freight_allocation")
@KeySequence("project_freight_allocation_seq")
@Data @EqualsAndHashCode(callSuper = true) @Builder @NoArgsConstructor @AllArgsConstructor
public class ProjectFreightAllocationDO extends TenantBaseDO {
    @TableId private Long id;
    private Long freightId;
    private Long projectId;
    private BigDecimal allocatedAmount;
    private BigDecimal taxRate;
    private BigDecimal netAllocatedAmount;
}
