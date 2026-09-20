package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - Project dashboard inventory warning list response")
@Data
@Accessors(chain = true)
public class ProjectDashboardWarningListRespVO {

    @Schema(description = "Total inventory warning count", example = "12")
    private Long totalWarningCount;

    @Schema(description = "High warning count", example = "3")
    private Long highWarningCount;

    @Schema(description = "Medium warning count", example = "5")
    private Long mediumWarningCount;

    @Schema(description = "Low warning count", example = "4")
    private Long lowWarningCount;

    @Schema(description = "Warning-level distribution")
    private List<WarningDistributionRespVO> warningDistributionList;

    @Schema(description = "Inventory warning material list")
    private List<WarningMaterialRespVO> warningList;

    @Schema(description = "Warning-level distribution item")
    @Data
    @Accessors(chain = true)
    public static class WarningDistributionRespVO {

        @Schema(description = "Warning level", example = "high")
        private String warningLevel;

        @Schema(description = "Warning count", example = "3")
        private Long count;

    }

    @Schema(description = "Inventory warning material item")
    @Data
    @Accessors(chain = true)
    public static class WarningMaterialRespVO {

        @Schema(description = "Material ID", example = "1001")
        private Long materialId;

        @Schema(description = "Material code", example = "MAT-001")
        private String materialCode;

        @Schema(description = "Material name", example = "Bearing")
        private String materialName;

        @Schema(description = "Spec model", example = "6205")
        private String specModel;

        @Schema(description = "Unit", example = "pcs")
        private String unit;

        @Schema(description = "Warning level", example = "high")
        private String warningLevel;

        @Schema(description = "Warning reason", example = "available_stock_below_safe_stock")
        private String warningReason;

        @Schema(description = "Safe stock", example = "10.0000")
        private BigDecimal safeStock;

        @Schema(description = "Current stock", example = "5.0000")
        private BigDecimal currentStock;

        @Schema(description = "Available stock", example = "3.0000")
        private BigDecimal availableStock;

        @Schema(description = "Safe stock minus available stock", example = "7.0000")
        private BigDecimal stockGap;

    }

}
