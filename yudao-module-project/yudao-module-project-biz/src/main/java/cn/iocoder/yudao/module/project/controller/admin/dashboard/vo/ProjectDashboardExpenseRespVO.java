package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - Project dashboard expense statistics response")
@Data
@Accessors(chain = true)
public class ProjectDashboardExpenseRespVO {

    @Schema(description = "项目有效成本金额合计（含冲销），排除采购入库及虚拟外协损耗", example = "12800.50")
    private BigDecimal totalAmount;

    @Schema(description = "Confirmed expense application count", example = "12")
    private Long applyCount;

    @Schema(description = "Expense statistics grouped by project")
    private List<ProjectExpenseRespVO> projectExpenseList;

    @Schema(description = "Expense statistics grouped by cost type")
    private List<CostTypeExpenseRespVO> costTypeExpenseList;

    @Schema(description = "Project expense statistics item")
    @Data
    @Accessors(chain = true)
    public static class ProjectExpenseRespVO {

        @Schema(description = "Project ID", example = "1024")
        private Long projectId;

        @Schema(description = "Project code", example = "PJ-2026-001")
        private String projectCode;

        @Schema(description = "Project name", example = "Hydraulic support overhaul")
        private String projectName;

        @Schema(description = "Expense amount", example = "3200.00")
        private BigDecimal amount;

        @Schema(description = "Confirmed expense application count", example = "4")
        private Long applyCount;

    }

    @Schema(description = "Cost type expense statistics item")
    @Data
    @Accessors(chain = true)
    public static class CostTypeExpenseRespVO {

        @Schema(description = "Cost type", example = "labor")
        private String costType;

        @Schema(description = "Expense amount", example = "3200.00")
        private BigDecimal amount;

        @Schema(description = "Confirmed expense application count", example = "4")
        private Long applyCount;

    }

}
