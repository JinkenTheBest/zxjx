package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;

@Schema(description = "Admin - Project AI material requisition analysis Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiAnalyzeRequisitionReqVO {

    @Schema(description = "Material requisition ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "3001")
    @NotNull(message = "Material requisition ID cannot be null")
    private Long requisitionId;

}
