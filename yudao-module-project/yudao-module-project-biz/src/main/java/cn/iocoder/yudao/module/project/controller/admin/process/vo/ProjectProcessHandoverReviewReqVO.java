package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Schema(description = "Admin - Project process handover review Request VO")
@Data
public class ProjectProcessHandoverReviewReqVO {

    @Schema(description = "Handover review ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "Handover review cannot be empty")
    private Long id;

    @Schema(description = "Approval remark", example = "Approved")
    @Size(max = 500, message = "Review remark cannot exceed 500 characters")
    private String remark;

    @Schema(description = "Rejection reason; required when rejecting", example = "Dimensions do not match")
    @Size(max = 500, message = "Reject reason cannot exceed 500 characters")
    private String reason;

}
