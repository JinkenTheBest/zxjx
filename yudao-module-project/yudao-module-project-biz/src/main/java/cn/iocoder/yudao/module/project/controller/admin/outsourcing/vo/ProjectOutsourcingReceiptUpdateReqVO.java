package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.util.List;

@Schema(description = "Admin - project outsourcing receipt update Request VO")
@Data
public class ProjectOutsourcingReceiptUpdateReqVO {

    @NotNull(message = "Receipt ID cannot be empty")
    @Positive(message = "Receipt ID must be positive")
    private Long id;

    @NotBlank(message = "Request ID cannot be empty")
    @Size(max = 100, message = "Request ID cannot exceed 100 characters")
    private String requestId;

    @NotBlank(message = "Remark cannot be empty")
    private String remark;

    @Valid
    @NotNull(message = "Receipt items cannot be empty")
    @Size(min = 1, max = 50, message = "Receipt items must contain 1 to 50 entries")
    private List<ProjectOutsourcingReceiptItemReqVO> items;

}
