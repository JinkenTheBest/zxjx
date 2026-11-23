package cn.iocoder.yudao.module.project.dal.dataobject.finance;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
@TableName("project_monthly_expense")
@KeySequence("project_monthly_expense_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectMonthlyExpenseDO extends TenantBaseDO {
    @TableId private Long id;
    private Long groupId;
    private String expenseMonth;
    private String expenseType;
    private BigDecimal totalAmount;
    private BigDecimal taxRate;
    private BigDecimal netTotalAmount;
    private String status;
    private Long operatorUserId;
    private Long confirmUserId;
    private LocalDateTime confirmTime;
}

