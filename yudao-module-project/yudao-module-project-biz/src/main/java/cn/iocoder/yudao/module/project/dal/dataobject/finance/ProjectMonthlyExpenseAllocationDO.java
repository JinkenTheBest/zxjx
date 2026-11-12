package cn.iocoder.yudao.module.project.dal.dataobject.finance;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 同月份类型、项目保持稳定来源ID；退出分摊保留零值当前事实。 */
@TableName("project_monthly_expense_allocation")
@KeySequence("project_monthly_expense_allocation_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectMonthlyExpenseAllocationDO extends TenantBaseDO {
    @TableId private Long id;
    private Long groupId;
    private Long projectId;
    private Long ledgerId;
    private String projectCode;
    private String projectName;
    private BigDecimal basis;
    private String ratio;
    private String unroundedAmount;
    private BigDecimal roundedAmount;
    private BigDecimal tailAdjustment;
    private BigDecimal amount;
    private Long version;
}