package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.Valid;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReconciliationCreateDTO {

    @NotBlank
    @Size(max = 64)
    private String reconciliationNo;
    @NotNull
    private Long orderId;
    @NotBlank
    @Size(max = 100)
    private String requestId;
    @NotBlank
    private String remark;
    @Valid
    private List<ProjectOutsourcingReconciliationLossDTO> losses;
    @Digits(integer = 16, fraction = 2)
    private BigDecimal adjustmentAmount;
    private String adjustmentReason;

    @Digits(integer = 16, fraction = 2)
    private BigDecimal finalPayableAmount;

    private BigDecimal finalTaxRate;

    @JsonIgnore
    @AssertTrue
    public boolean isRemarkCodePointLengthValid() {
        return remark == null || remark.codePointCount(0, remark.length()) <= 500;
    }

    @JsonIgnore
    @AssertTrue
    public boolean isAdjustmentReasonCodePointLengthValid() {
        return adjustmentReason == null
                || adjustmentReason.codePointCount(0, adjustmentReason.length()) <= 500;
    }

}
