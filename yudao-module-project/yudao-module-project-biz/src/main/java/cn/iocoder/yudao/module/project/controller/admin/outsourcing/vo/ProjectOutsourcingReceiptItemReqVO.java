package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - project outsourcing receipt item Request VO")
@Data
public class ProjectOutsourcingReceiptItemReqVO {

    @NotNull(message = "Order item ID cannot be empty")
    @Positive(message = "Order item ID must be positive")
    private Long orderItemId;

    @NotBlank(message = "Item type cannot be empty")
    @Size(max = 32, message = "Item type cannot exceed 32 characters")
    private String itemType;

    @NotNull(message = "Quantity cannot be empty")
    @DecimalMin(value = "0", inclusive = false, message = "Quantity must be positive")
    @Digits(integer = 14, fraction = 4, message = "Quantity format is invalid")
    private BigDecimal quantity;

    @Size(max = 64, message = "Target warehouse code cannot exceed 64 characters")
    private String targetWarehouseCode;

    @Valid
    @Size(min = 1, max = 50, message = "Consumptions must contain 1 to 50 entries")
    private List<ProjectOutsourcingConsumptionReqVO> consumptions;

}
