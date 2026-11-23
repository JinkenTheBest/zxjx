package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo;

import lombok.Data;
import java.math.BigDecimal;
@Data
public class ProjectMonthlyExpenseCreateReqVO {
    private String expenseMonth;
    private String expenseType;
    private BigDecimal totalAmount;
    private BigDecimal taxRate;
    private String requestId;
}

