package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import java.time.LocalDateTime;
@Data
public class ProjectMonthlyExpenseRespVO {
    private String id;
    private String groupId;
    private String expenseMonth;
    private String expenseType;
    private String totalAmount;
    private String taxRate;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private String netTotalAmount;
    private String effectiveTotalAmount;
    private String status;
    private String creatorName;
    private LocalDateTime createTime;
    private String confirmUserName;
    private LocalDateTime confirmTime;
    private String monthlyTotalAmount;
    private String allocationVersion;
}

