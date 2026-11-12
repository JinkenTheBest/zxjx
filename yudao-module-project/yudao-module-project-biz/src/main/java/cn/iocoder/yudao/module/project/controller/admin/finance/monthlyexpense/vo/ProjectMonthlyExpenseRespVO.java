package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo;

import lombok.Data;
import java.time.LocalDateTime;
@Data
public class ProjectMonthlyExpenseRespVO {
    private String id;
    private String groupId;
    private String expenseMonth;
    private String expenseType;
    private String totalAmount;
    private String status;
    private String creatorName;
    private LocalDateTime createTime;
    private String confirmUserName;
    private LocalDateTime confirmTime;
    private String monthlyTotalAmount;
    private String allocationVersion;
}

