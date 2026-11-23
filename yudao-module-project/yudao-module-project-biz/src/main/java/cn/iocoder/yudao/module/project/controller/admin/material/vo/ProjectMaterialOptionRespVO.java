package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "物料选择项及参考单价，不包含库存和自定义数据")
@Data
public class ProjectMaterialOptionRespVO {

    @Schema(description = "物料 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    @Schema(description = "物料编码")
    private String materialCode;

    @Schema(description = "物料名称")
    private String materialName;

    @Schema(description = "规格型号")
    private String specModel;

    @Schema(description = "单位")
    private String unit;

    @Schema(description = "物料参考单价")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal referencePrice;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer.class)
    private BigDecimal taxRate;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer.class)
    private BigDecimal netReferencePrice;

}
