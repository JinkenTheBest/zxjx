package cn.iocoder.yudao.module.project.dal.dataobject.finance;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
@TableName("project_monthly_expense_group")
@KeySequence("project_monthly_expense_group_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectMonthlyExpenseGroupDO extends TenantBaseDO {
    @TableId private Long id;
    private String expenseMonth;
    private String expenseType;
    private BigDecimal confirmedTotalAmount;
    private Long version;
    private BigDecimal totalBasis;
    private BigDecimal projectAmount;
    private BigDecimal companyAmount;
    private Long tailProjectId;
}

