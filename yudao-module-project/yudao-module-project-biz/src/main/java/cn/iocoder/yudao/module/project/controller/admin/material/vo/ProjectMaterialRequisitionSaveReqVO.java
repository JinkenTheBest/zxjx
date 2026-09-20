package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Null;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - project material requisition create/update Request VO")
@Data
public class ProjectMaterialRequisitionSaveReqVO {

    @Schema(description = "Material requisition ID", example = "1024")
    private Long id;

    @Schema(description = "Material requisition number", requiredMode = Schema.RequiredMode.REQUIRED, example = "LL-2026-001")
    @NotEmpty(message = "Material requisition number cannot be empty")
    private String requisitionNo;

    @Schema(description = "Project ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull(message = "Project cannot be empty")
    private Long projectId;

    @Schema(description = "Plan approval ID", example = "1002")
    private Long planApprovalId;

    @Schema(description = "Applicant user ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "2001")
    @NotNull(message = "Applicant cannot be empty")
    private Long applicantUserId;

    @Schema(description = "Applicant department ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "3001")
    @NotNull(message = "Applicant department cannot be empty")
    private Long applicantDeptId;

    @Schema(description = "Requisition reason", example = "Repair use")
    private String reason;

    @Schema(description = "AI 风险等级由系统维护，请勿提交")
    @Null(message = "AI 风险等级由系统评估，不允许手动设置")
    private String aiRiskLevel;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

    @Schema(description = "Requisition items", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "Requisition items cannot be empty")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "Requisition item ID", example = "1024")
        private Long id;

        @Schema(description = "Material ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
        @NotNull(message = "Material cannot be empty")
        private Long materialId;

        @Schema(description = "Quantity", requiredMode = Schema.RequiredMode.REQUIRED, example = "2.0000")
        @NotNull(message = "Quantity cannot be empty")
        private BigDecimal qty;

        @Schema(description = "Unit price", example = "5.00")
        private BigDecimal unitPrice;

        @Schema(description = "Remark", example = "Hydraulic oil")
        private String remark;

    }

}
