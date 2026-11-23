package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "管理后台 - 项目物料新增/修改 Request VO")
@Data
public class ProjectMaterialSaveReqVO {

    @Schema(description = "物料 ID", example = "1024")
    private Long id;

    @Schema(description = "物料编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "MAT-001")
    @NotEmpty(message = "物料编码不能为空")
    private String materialCode;

    @Schema(description = "物料名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "液压油")
    @NotEmpty(message = "物料名称不能为空")
    private String materialName;

    @Schema(description = "规格型号", example = "46#")
    private String specModel;

    @Schema(description = "计量单位", requiredMode = Schema.RequiredMode.REQUIRED, example = "桶")
    @NotEmpty(message = "计量单位不能为空")
    private String unit;

    @Schema(description = "安全库存（新设值为非负整数）", example = "10")
    private BigDecimal safeStock;

    @Schema(description = "最大库存", example = "100.0000")
    private BigDecimal maxStock;

    @Schema(description = "当前库存", example = "30.0000")
    private BigDecimal currentStock;

    @Schema(description = "可用库存", example = "25.0000")
    private BigDecimal availableStock;

    @Schema(description = "参考单价", example = "360.00")
    private BigDecimal referencePrice;
    private BigDecimal taxRate;

    @Schema(description = "预警等级", example = "low")
    private String warningLevel;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    private Integer status;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

}
