package cn.iocoder.yudao.module.project.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - 合同归集订单 Request VO")
@Data
public class ProjectContractBindReqVO {

    @Schema(description = "合同 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "合同 ID 不能为空")
    private Long contractId;

    @Schema(description = "订单/项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "订单 ID 不能为空")
    private Long projectId;

}
