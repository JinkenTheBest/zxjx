package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.math.BigDecimal;

@Schema(description = "Admin - project outsourcing issue item Request VO")
@Data
public class ProjectOutsourcingIssueItemReqVO {

    @NotNull(message = "Order item ID cannot be empty")
    @Positive(message = "Order item ID must be positive")
    private Long orderItemId;

    @NotNull(message = "Quantity cannot be empty")
    @DecimalMin(value = "0", inclusive = false, message = "Quantity must be positive")
    @Digits(integer = 14, fraction = 4, message = "Quantity format is invalid")
    private BigDecimal quantity;

    @Size(max = 64, message = "Source warehouse code cannot exceed 64 characters")
    private String sourceWarehouseCode;

}
