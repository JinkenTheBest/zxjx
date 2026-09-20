package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import java.math.BigDecimal;

@Schema(description = "Admin - project outsourcing reconciliation loss Request VO")
@Data
public class ProjectOutsourcingReconciliationLossReqVO {

    @NotNull(message = "Order item ID cannot be empty")
    @Positive(message = "Order item ID must be positive")
    private Long orderItemId;

    @NotNull(message = "Loss quantity cannot be empty")
    @DecimalMin(value = "0", inclusive = false, message = "Loss quantity must be positive")
    @Digits(integer = 14, fraction = 4, message = "Loss quantity format is invalid")
    private BigDecimal quantity;

    @NotBlank(message = "Responsibility cannot be empty")
    private String responsibility;

    @NotBlank(message = "Reason cannot be empty")
    private String reason;

    @JsonIgnore
    @AssertTrue(message = "Reason cannot exceed 500 code points")
    public boolean isReasonCodePointLengthValid() {
        return ProjectOutsourcingTextValidation.hasAtMostTrimmedCodePoints(reason, 500);
    }

}
