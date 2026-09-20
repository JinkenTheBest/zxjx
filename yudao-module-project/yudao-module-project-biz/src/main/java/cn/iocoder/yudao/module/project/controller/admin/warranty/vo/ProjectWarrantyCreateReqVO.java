package cn.iocoder.yudao.module.project.controller.admin.warranty.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - 质保记录新增 Request VO")
@Data
public class ProjectWarrantyCreateReqVO {

    @Schema(description = "客户签收记录 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    @NotNull(message = "签收记录不能为空")
    private Long signoffId;
}
