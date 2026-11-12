package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo;

import lombok.Data;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
@Data
public class ProjectMonthlyExpenseDetailRespVO {
    private ProjectMonthlyExpenseRespVO record;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private MonthlyResult monthly;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private Preview preview;

    @Data
    public static class Preview {
        private String recordAmount;
        private String confirmedAmount;
        private String totalAmount;
        private String totalBasis;
        private String projectAmount;
        private String companyAmount;
        private List<Allocation> allocations;
    }

    @Data
    public static class MonthlyResult {
        private String groupId;
        private String expenseMonth;
        private String expenseType;
        private String version;
        private String confirmedTotalAmount;
        private String totalBasis;
        private String projectAmount;
        private String companyAmount;
        private String allocatedTotal;
        private String tailProjectId;
        private String tailProjectCode;
        private List<Allocation> allocations;
    }

    @Data
    public static class Allocation {
        private String projectId;
        private String projectCode;
        private String projectName;
        private String basis;
        private String ratio;
        private String unroundedAmount;
        private String roundedAmount;
        private String tailAdjustment;
        private String amount;
    }
}

