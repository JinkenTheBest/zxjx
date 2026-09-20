package cn.iocoder.yudao.module.project.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Mobile - Acceptance-backed inbound capacity Response VO")
@Data
public class ProjectMobileAcceptanceInboundCapacityRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    private Long projectId;
    private String projectName;

    @Schema(description = "Acceptance record ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long acceptanceRecordId;

    @Schema(description = "Acceptance number", requiredMode = Schema.RequiredMode.REQUIRED)
    private String acceptanceNo;

    @Schema(description = "Acceptance type")
    private String acceptanceType;

    @Schema(description = "Acceptance date")
    private LocalDate acceptanceDate;

    @Schema(description = "Acceptance status")
    private String status;

    @Schema(description = "Acceptance result")
    private String result;

    @Schema(description = "Qualified quantity", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal qualifiedQty;

    @Schema(description = "Confirmed inbound quantity", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal inboundQty;

    @Schema(description = "Remaining inbound capacity", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal availableQty;

}
