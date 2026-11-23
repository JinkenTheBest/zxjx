package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

@Schema(description = "Admin - project outsourcing vendor create/update Request VO")
@Data
public class ProjectOutsourcingVendorSaveReqVO {

    @Positive(message = "Vendor ID must be positive")
    private Long id;

    @NotBlank(message = "Vendor code cannot be empty")
    @Size(max = 64, message = "Vendor code cannot exceed 64 characters")
    private String vendorCode;

    @NotBlank(message = "Vendor name cannot be empty")
    @Size(max = 200, message = "Vendor name cannot exceed 200 characters")
    private String name;

    @Size(max = 100, message = "Contact name cannot exceed 100 characters")
    private String contactName;

    @Size(max = 64, message = "Contact phone cannot exceed 64 characters")
    private String contactPhone;

    @Size(max = 64, message = "Tax number cannot exceed 64 characters")
    private String taxNumber;

    private String remark;

}
