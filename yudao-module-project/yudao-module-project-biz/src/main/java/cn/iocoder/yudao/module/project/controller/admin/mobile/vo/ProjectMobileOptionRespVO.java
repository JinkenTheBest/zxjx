package cn.iocoder.yudao.module.project.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "移动端 - 项目选择项 Response VO")
@Data
public class ProjectMobileOptionRespVO {

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "PJ-2026-001")
    private String projectCode;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "液压支架维修项目")
    private String projectName;

    @Schema(description = "项目类型", allowableValues = {"REPAIR", "PROCESS"})
    private String projectType;

}
