package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;

@Schema(description = "Admin - Project AI inventory analysis Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiAnalyzeInventoryReqVO {

    @Schema(description = "Material ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "5001")
    @NotNull(message = "Material ID cannot be null")
    private Long materialId;

}
