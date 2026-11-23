package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "Admin - Project material Response VO")
@Data
public class ProjectMaterialRespVO {

    @Schema(description = "Material ID", example = "1024")
    private Long id;

    @Schema(description = "Material code", example = "MAT-001")
    private String materialCode;

    @Schema(description = "Material name", example = "Hydraulic oil")
    private String materialName;

    @Schema(description = "Specification model", example = "46#")
    private String specModel;

    @Schema(description = "Unit", example = "barrel")
    private String unit;

    @Schema(description = "Safe stock", example = "10.0000")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal safeStock;

    @Schema(description = "Max stock", example = "100.0000")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal maxStock;

    @Schema(description = "Current stock", example = "30.0000")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal currentStock;

    @Schema(description = "Available stock", example = "25.0000")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal availableStock;

    @Schema(description = "Reference price", example = "360.00")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal referencePrice;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer.class)
    private BigDecimal taxRate;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer.class)
    private BigDecimal netReferencePrice;

    @Schema(description = "Warning level", example = "low")
    private String warningLevel;

    @Schema(description = "Status", example = "0")
    private Integer status;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

}
