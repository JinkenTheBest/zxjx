package cn.iocoder.yudao.module.project.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - 订单转移合同 Request VO")
@Data
public class ProjectContractTransferReqVO {

    @Schema(description = "订单/项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "订单 ID 不能为空")
    private Long projectId;

    @Schema(description = "目标合同 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "目标合同 ID 不能为空")
    private Long targetContractId;

    @Schema(description = "转移原因", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "合同变更原因不能为空")
    private String reason;

}
