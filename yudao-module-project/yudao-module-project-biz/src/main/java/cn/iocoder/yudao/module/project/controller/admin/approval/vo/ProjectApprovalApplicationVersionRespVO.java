package cn.iocoder.yudao.module.project.controller.admin.approval.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

@Schema(description = "Admin - Project approval application version Response VO")
@Data
@Accessors(chain = true)
public class ProjectApprovalApplicationVersionRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Application type: cost_apply/material_requisition", example = "cost_apply")
    private String applicationType;

    @Schema(description = "Application ID", example = "100")
    private Long applicationId;

    @Schema(description = "Root application ID", example = "90")
    private Long rootApplicationId;

    @Schema(description = "Parent application ID", example = "90")
    private Long parentApplicationId;

    @Schema(description = "Version number", example = "2")
    private Integer versionNo;

    @Schema(description = "Whether this is the latest version", example = "true")
    private Boolean latestFlag;

    @Schema(description = "Application number", example = "FY-001")
    private String applicationNo;

    @Schema(description = "Project ID", example = "20")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "Approval status", example = "processing")
    private String approvalStatus;

    @Schema(description = "BPM process instance ID", example = "process-1")
    private String processInstanceId;

    @Schema(description = "Cost amount")
    private BigDecimal amount;

    @Schema(description = "该版本含税申请金额")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal grossAmount;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netAmount;

    public String getAmountText() {
        return amount == null ? null : amount.toPlainString();
    }

}
