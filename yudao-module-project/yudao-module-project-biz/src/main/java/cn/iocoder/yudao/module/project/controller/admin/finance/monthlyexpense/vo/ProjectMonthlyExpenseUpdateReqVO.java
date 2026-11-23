package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo;

import lombok.Data;
import java.math.BigDecimal;
@Data
public class ProjectMonthlyExpenseUpdateReqVO {
    private Long id;
    private BigDecimal totalAmount;
    private BigDecimal expectedTotalAmount;
    private BigDecimal taxRate;
    private BigDecimal expectedTaxRate;
    private String expectedAllocationVersion;
    private String requestId;
}

