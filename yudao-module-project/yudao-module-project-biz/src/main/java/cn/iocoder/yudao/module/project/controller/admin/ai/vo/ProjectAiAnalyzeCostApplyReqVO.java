package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;

@Schema(description = "Admin - Project AI cost application analysis Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiAnalyzeCostApplyReqVO {

    @Schema(description = "Cost application ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "2001")
    @NotNull(message = "Cost application ID cannot be null")
    private Long costApplyId;

}
