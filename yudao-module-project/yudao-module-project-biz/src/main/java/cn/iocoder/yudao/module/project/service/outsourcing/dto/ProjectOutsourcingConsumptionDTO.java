package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingConsumptionDTO {

    private Long issueItemId;

    private Long orderItemId;

    @NotNull
    @DecimalMin(value = "0.0001")
    @Digits(integer = 14, fraction = 4)
    private BigDecimal quantity;

}
