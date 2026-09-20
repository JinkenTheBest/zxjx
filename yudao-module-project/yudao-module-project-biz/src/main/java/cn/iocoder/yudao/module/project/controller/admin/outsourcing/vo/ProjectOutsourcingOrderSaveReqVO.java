package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Admin - project outsourcing order create/update Request VO")
@Data
public class ProjectOutsourcingOrderSaveReqVO {

    @Positive(message = "Order ID must be positive")
    private Long id;

    @NotBlank(message = "Order number cannot be empty")
    @Size(max = 64, message = "Order number cannot exceed 64 characters")
    private String orderNo;

    @NotNull(message = "Project ID cannot be empty")
    @Positive(message = "Project ID must be positive")
    private Long projectId;

    @NotNull(message = "Plan approval ID cannot be empty")
    @Positive(message = "Plan approval ID must be positive")
    private Long planApprovalId;

    @NotNull(message = "Vendor ID cannot be empty")
    @Positive(message = "Vendor ID must be positive")
    private Long vendorId;

    @NotBlank(message = "Order type cannot be empty")
    private String orderType;

    private LocalDate plannedStartDate;
    private LocalDate plannedEndDate;
    private String remark;

    @Valid
    @Size(min = 1, max = 50, message = "Order items must contain 1 to 50 entries")
    @NotNull(message = "Order items cannot be empty")
    private List<ProjectOutsourcingOrderItemReqVO> items;

}
