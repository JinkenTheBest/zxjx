package cn.iocoder.yudao.module.project.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "Mobile - Order acceptance capacity Response VO")
@Data
public class ProjectMobileAcceptanceCapacityRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Order/project ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "Order product quantity", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal productQty;

    @Schema(description = "Effective initial acceptance batch quantity", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal acceptedQty;

    @Schema(description = "Remaining initial acceptance capacity", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal remainingQty;

    @Schema(description = "Order acceptance progress", requiredMode = Schema.RequiredMode.REQUIRED)
    private String acceptanceStatus;

}
