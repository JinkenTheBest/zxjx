package cn.iocoder.yudao.module.project.dal.dataobject.finance;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("project_monthly_expense_command")
@KeySequence("project_monthly_expense_command_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectMonthlyExpenseCommandDO extends TenantBaseDO {
    @TableId private Long id;
    private Long groupId;
    private Long recordId;
    private String actionType;
    private String requestId;
    private Long operatorUserId;
    private String requestPayload;
    private Long resultId;
    private Long auditId;
}

