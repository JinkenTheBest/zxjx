package cn.iocoder.yudao.module.project.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

@Schema(description = "Mobile - Remove an order from its contract Request VO")
@Data
public class ProjectMobileContractUnbindReqVO {

    @Schema(description = "Order/project ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "订单 ID 不能为空")
    private Long projectId;

    @Schema(description = "Contract change reason", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "合同变更原因不能为空")
    private String reason;

}
