package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project AI dashboard run Response VO")
@Data
@Accessors(chain = true)
public class ProjectAiDashboardRunRespVO {

    @Schema(description = "Snapshot run ID", example = "9007199254740993")
    private String runId;

    @Schema(description = "Run status", example = "running")
    private String status;

    @Schema(description = "Fixed, sanitized failure marker")
    private String errorMessage;

    @Schema(description = "Dashboard snapshot when the run has a result")
    private ProjectAiDashboardRespVO dashboard;

}
