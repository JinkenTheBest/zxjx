package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - Project dashboard profit rank response")
@Data
@Accessors(chain = true)
public class ProjectDashboardProfitRankRespVO {

    @Schema(description = "Project profit rank list")
    private List<ProfitRankItemRespVO> rankList;

    @Schema(description = "Project profit rank item")
    @Data
    @Accessors(chain = true)
    public static class ProfitRankItemRespVO {

        @Schema(description = "Project ID", example = "1024")
        private Long projectId;

        @Schema(description = "Project code", example = "PJ-2026-001")
        private String projectCode;

        @Schema(description = "Project name", example = "Hydraulic support overhaul")
        private String projectName;

        @Schema(description = "Contract amount", example = "1200000.00")
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal contractAmount;

        @Schema(description = "Total project cost amount", example = "650000.00")
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal totalCostAmount;

        @Schema(description = "Project profit amount", example = "550000.00")
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal profitAmount;

        @Schema(description = "Project gross margin (profit / project amount)", example = "0.4583", nullable = true)
        private BigDecimal profitRate;

    }

}
