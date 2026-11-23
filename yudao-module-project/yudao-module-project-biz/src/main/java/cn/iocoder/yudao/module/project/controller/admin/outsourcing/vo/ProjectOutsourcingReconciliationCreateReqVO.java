package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - project outsourcing reconciliation create Request VO")
@Data
public class ProjectOutsourcingReconciliationCreateReqVO {

    @NotBlank(message = "Reconciliation number cannot be empty")
    @Size(max = 64, message = "Reconciliation number cannot exceed 64 characters")
    private String reconciliationNo;

    @NotNull(message = "Order ID cannot be empty")
    @Positive(message = "Order ID must be positive")
    private Long orderId;

    @NotBlank(message = "Request ID cannot be empty")
    @Size(max = 100, message = "Request ID cannot exceed 100 characters")
    private String requestId;

    @NotBlank(message = "Remark cannot be empty")
    private String remark;

    @Valid
    @Size(min = 1, max = 50, message = "Losses must contain 1 to 50 entries")
    private List<ProjectOutsourcingReconciliationLossReqVO> losses;

    @Digits(integer = 16, fraction = 2, message = "Adjustment amount format is invalid")
    private BigDecimal adjustmentAmount;

    private String adjustmentReason;

    @Digits(integer = 16, fraction = 2, message = "外协对账：最终含税应付最多两位小数，整数最多16位")
    private BigDecimal finalPayableAmount;

    private BigDecimal finalTaxRate;

    @JsonIgnore
    @AssertTrue(message = "Remark cannot exceed 500 code points")
    public boolean isRemarkCodePointLengthValid() {
        return ProjectOutsourcingTextValidation.hasAtMostTrimmedCodePoints(remark, 500);
    }

    @JsonIgnore
    @AssertTrue(message = "Adjustment reason cannot exceed 500 code points")
    public boolean isAdjustmentReasonCodePointLengthValid() {
        return ProjectOutsourcingTextValidation.hasAtMostTrimmedCodePoints(adjustmentReason, 500);
    }

}
