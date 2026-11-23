package cn.iocoder.yudao.module.project.dal.dataobject.labor;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@TableName("project_repair_labor")
@KeySequence("project_repair_labor_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectRepairLaborDO extends TenantBaseDO {
    @TableId
    private Long id;
    private Long projectId;
    private Long ownerDeptId;
    private Long ownerUserId;
    private BigDecimal amount;
    private BigDecimal taxRate;
    private BigDecimal netAmount;
    private LocalDate feeDate;
    private Long operatorUserId;
    private String requestId;
}
