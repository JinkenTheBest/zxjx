package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.Valid;
import javax.validation.constraints.DecimalMin;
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
public class ProjectOutsourcingReceiptItemDTO {

    @NotNull
    private Long orderItemId;

    @NotBlank
    @Size(max = 32)
    private String itemType;

    @NotNull
    @DecimalMin(value = "0.0001")
    @Digits(integer = 14, fraction = 4)
    private BigDecimal quantity;

    @Size(max = 64)
    private String targetWarehouseCode;

    @Valid
    private List<ProjectOutsourcingConsumptionDTO> consumptions;

}
