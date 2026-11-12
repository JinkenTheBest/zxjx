package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.Map;
@Data
public class ProjectMonthlyExpenseHistoryRespVO {
    private String id;
    private String actionType;
    private String actionName;
    private String recordId;
    private String operatorName;
    private LocalDateTime operateTime;
    private String reason;
    private Map<String,Object> beforeSnapshot;
    private Map<String,Object> afterSnapshot;
}

