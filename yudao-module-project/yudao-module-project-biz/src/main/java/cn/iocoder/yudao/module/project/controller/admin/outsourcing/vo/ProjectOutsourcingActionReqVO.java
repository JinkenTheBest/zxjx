package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Schema(description = "Admin - project outsourcing action Request VO")
@Data
public class ProjectOutsourcingActionReqVO {

    @NotBlank(message = "Request ID cannot be empty")
    @Size(max = 100, message = "Request ID cannot exceed 100 characters")
    private String requestId;

    @NotBlank(message = "Reason cannot be empty")
    private String reason;

    @JsonIgnore
    @AssertTrue(message = "Reason cannot exceed 500 code points")
    public boolean isReasonCodePointLengthValid() {
        return ProjectOutsourcingTextValidation.hasAtMostTrimmedCodePoints(reason, 500);
    }

}
