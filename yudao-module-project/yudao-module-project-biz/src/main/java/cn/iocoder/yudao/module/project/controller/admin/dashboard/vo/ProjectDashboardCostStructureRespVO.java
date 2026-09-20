package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - Project dashboard cost structure response")
@Data
@Accessors(chain = true)
public class ProjectDashboardCostStructureRespVO {

    @Schema(description = "Total ledger cost amount", example = "12800.50")
    private BigDecimal totalCostAmount;

    @Schema(description = "Cost ledger count", example = "12")
    private Long ledgerCount;

    @Schema(description = "Cost structure grouped by cost type")
    private List<CostStructureItemRespVO> costTypeStructureList;

    @Schema(description = "Cost structure grouped by source type")
    private List<CostStructureItemRespVO> sourceTypeStructureList;

    @Schema(description = "Cost structure item")
    @Data
    @Accessors(chain = true)
    public static class CostStructureItemRespVO {

        @Schema(description = "Structure type", example = "material")
        private String structureType;

        @Schema(description = "Cost amount", example = "3200.00")
        private BigDecimal amount;

        @Schema(description = "Recorded labor hours; null when no hours are recorded", example = "12.5")
        private BigDecimal workHours;

        @Schema(description = "Cost ledger count", example = "4")
        private Long ledgerCount;

    }

}
