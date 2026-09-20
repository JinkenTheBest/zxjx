package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReconciliationLossDTO {

    @NotNull
    private Long orderItemId;

    @NotNull
    @DecimalMin(value = "0", inclusive = false)
    @Digits(integer = 14, fraction = 4)
    private BigDecimal quantity;

    @NotBlank
    private String responsibility;

    @NotBlank
    private String reason;

    @JsonIgnore
    @AssertTrue
    public boolean isReasonCodePointLengthValid() {
        return reason == null || reason.codePointCount(0, reason.length()) <= 500;
    }

}
