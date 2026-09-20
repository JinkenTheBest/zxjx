package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - Project dashboard material requisition statistics response")
@Data
@Accessors(chain = true)
public class ProjectDashboardMaterialRespVO {

    @Schema(description = "Total material requisition amount", example = "12800.50")
    private BigDecimal totalAmount;

    @Schema(description = "Total material requisition quantity", example = "320.5000")
    private BigDecimal totalQuantity;

    @Schema(description = "Confirmed requisition count", example = "12")
    private Long requisitionCount;

    @Schema(description = "Requisition item count", example = "36")
    private Long itemCount;

    @Schema(description = "Material requisition statistics grouped by project")
    private List<ProjectMaterialRespVO> projectMaterialList;

    @Schema(description = "Material requisition statistics grouped by material")
    private List<MaterialRespVO> materialList;

    @Schema(description = "Project material requisition statistics item")
    @Data
    @Accessors(chain = true)
    public static class ProjectMaterialRespVO {

        @Schema(description = "Project ID", example = "1024")
        private Long projectId;

        @Schema(description = "Project code", example = "PJ-2026-001")
        private String projectCode;

        @Schema(description = "Project name", example = "Hydraulic support overhaul")
        private String projectName;

        @Schema(description = "Material quantity", example = "80.5000")
        private BigDecimal quantity;

        @Schema(description = "Material amount", example = "3200.00")
        private BigDecimal amount;

        @Schema(description = "Confirmed requisition count", example = "4")
        private Long requisitionCount;

        @Schema(description = "Requisition item count", example = "10")
        private Long itemCount;

    }

    @Schema(description = "Material requisition statistics item")
    @Data
    @Accessors(chain = true)
    public static class MaterialRespVO {

        @Schema(description = "Material ID", example = "1000")
        private Long materialId;

        @Schema(description = "Material code", example = "MAT-001")
        private String materialCode;

        @Schema(description = "Material name", example = "Bearing")
        private String materialName;

        @Schema(description = "Specification model", example = "6205")
        private String specModel;

        @Schema(description = "Unit", example = "pcs")
        private String unit;

        @Schema(description = "Material quantity", example = "40.0000")
        private BigDecimal quantity;

        @Schema(description = "Material amount", example = "1600.00")
        private BigDecimal amount;

        @Schema(description = "Requisition item count", example = "6")
        private Long itemCount;

    }

}
