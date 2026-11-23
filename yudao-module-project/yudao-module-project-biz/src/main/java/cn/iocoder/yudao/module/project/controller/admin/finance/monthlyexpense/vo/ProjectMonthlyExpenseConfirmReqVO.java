package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class ProjectMonthlyExpenseConfirmReqVO {
    private Long id;
    private BigDecimal expectedTotalAmount;
    private BigDecimal expectedTaxRate;
    private String expectedAllocationVersion;
    private String requestId;
}
