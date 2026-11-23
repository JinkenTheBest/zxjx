package cn.iocoder.yudao.module.project.dal.dataobject.labor;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 不可变的返工工费原始上报；有效金额与日期读取关联成本流水。 */
@TableName("project_rework_labor")
@KeySequence("project_rework_labor_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectReworkLaborDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long reworkId;
    private BigDecimal amount;
    private BigDecimal taxRate;
    private BigDecimal netAmount;
    private LocalDate feeDate;
    private Long operatorUserId;
    private String requestId;
    private String remark;
}
