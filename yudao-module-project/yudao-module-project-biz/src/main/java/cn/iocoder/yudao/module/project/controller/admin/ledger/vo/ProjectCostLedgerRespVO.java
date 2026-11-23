package cn.iocoder.yudao.module.project.controller.admin.ledger.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "Admin - project cost ledger Response VO")
@Data
public class ProjectCostLedgerRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Cost ledger ID", example = "1024")
    private Long id;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "项目编号")
    private String projectCode;

    @Schema(description = "Source type", example = "cost_apply")
    private String sourceType;

    @Schema(description = "Source ID", example = "2001")
    private Long sourceId;

    @Schema(description = "来源头单ID")
    private Long sourceDocumentId;

    @Schema(description = "费用归属人员ID")
    private Long personId;

    @Schema(description = "来源业务单号；无单号或不可见时为空")
    private String sourceNo;

    @Schema(description = "来源业务真实描述；不可见时为空")
    private String sourceDescription;

    @Schema(description = "Cost type", example = "transport")
    private String costType;

    @Schema(description = "有效成本金额", example = "1200.00000000")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal amount;

    @Schema(description = "Labor work hours", example = "4.5000")
    private BigDecimal workHours;

    @Schema(description = "Occurrence date")
    private LocalDate occurDate;

    @Schema(description = "Remark", example = "repair freight")
    private String remark;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

}
