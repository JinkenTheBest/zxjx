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
    private Long projectId;
    private String projectName;
    private String materialName;
    private String unit;
    private BigDecimal qty;
    private BigDecimal unitPrice;
}
