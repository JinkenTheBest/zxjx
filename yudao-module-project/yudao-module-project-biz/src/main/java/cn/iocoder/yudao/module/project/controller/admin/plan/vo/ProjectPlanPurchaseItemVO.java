package cn.iocoder.yudao.module.project.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;

@Data
@Schema(description = "采购计划物料明细；名称和单位以物料档案为准")
public class ProjectPlanPurchaseItemVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {
    @Schema(description = "明细 ID，仅响应使用")
    private Long id;
    private Long materialId;
    @Schema(description = "采购归属，PROJECT 或 COMPANY")
    private String ownerType;
    private Long projectId;
    private String projectName;
    private String materialName;
    @Schema(description = "物料档案规格型号，只读回显")
    private String specModel;
    private String unit;
    private BigDecimal qty;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer.class)
    private BigDecimal unitPrice;
}
