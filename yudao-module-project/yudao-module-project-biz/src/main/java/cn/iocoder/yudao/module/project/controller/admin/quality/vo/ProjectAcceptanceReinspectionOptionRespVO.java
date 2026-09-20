package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 验收申请复验候选项 Response VO")
@Data
public class ProjectAcceptanceReinspectionOptionRespVO implements ProjectNamedResponse {

    @Schema(description = "返修记录 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long reworkId;

    @Schema(description = "返工数量，来自来源验收的不合格数量")
    private java.math.BigDecimal reworkQty;

    @Schema(description = "返修单号", requiredMode = Schema.RequiredMode.REQUIRED)
    private String reworkNo;

    @Schema(description = "来源验收记录 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long sourceAcceptanceId;

    @Schema(description = "来源验收单号")
    private String sourceAcceptanceNo;

    @Schema(description = "来源验收类型")
    private String sourceAcceptanceType;

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "返修展示名称")
    private String displayName;

}
