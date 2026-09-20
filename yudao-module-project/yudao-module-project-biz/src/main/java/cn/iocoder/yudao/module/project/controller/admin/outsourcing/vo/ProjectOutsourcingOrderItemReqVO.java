package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import java.math.BigDecimal;

@Schema(description = "Admin - project outsourcing order item Request VO")
@Data
public class ProjectOutsourcingOrderItemReqVO {

    @Positive(message = "Order item ID must be positive")
    private Long id;

    @NotBlank(message = "Item role cannot be empty")
    private String itemRole;

    @Positive(message = "Return item ID must be positive")
    private Long returnOfItemId;

    @NotNull(message = "Material ID cannot be empty")
    @Positive(message = "Material ID must be positive")
    private Long materialId;

    @NotNull(message = "Planned quantity cannot be empty")
    @DecimalMin(value = "0", inclusive = false, message = "Planned quantity must be positive")
    @Digits(integer = 14, fraction = 4, message = "Planned quantity format is invalid")
    private BigDecimal plannedQuantity;

    @NotBlank(message = "Settlement basis cannot be empty")
    private String settlementBasis;

    @NotNull(message = "Tax-included unit price cannot be empty")
    @DecimalMin(value = "0", message = "Tax-included unit price cannot be negative")
    @Digits(integer = 14, fraction = 2, message = "Tax-included unit price format is invalid")
    private BigDecimal taxIncludedUnitPrice;

    @NotNull(message = "Tax rate cannot be empty")
    @DecimalMin(value = "0", message = "Tax rate cannot be negative")
    @DecimalMax(value = "100", message = "Tax rate cannot exceed 100")
    @Digits(integer = 3, fraction = 4, message = "Tax rate format is invalid")
    private BigDecimal taxRate;

}
