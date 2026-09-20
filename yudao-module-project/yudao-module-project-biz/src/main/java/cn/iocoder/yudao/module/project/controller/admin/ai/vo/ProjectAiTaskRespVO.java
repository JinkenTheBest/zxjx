package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Schema(description = "Admin - Project AI task Response VO")
@Data
@Accessors(chain = true)
public class ProjectAiTaskRespVO {

    @Schema(description = "Task ID", example = "1")
    private Long id;

    @Schema(description = "Task number", example = "AI-project-1001-manual")
    private String taskNo;

    @Schema(description = "Business object type", example = "project")
    private String bizType;

    @Schema(description = "Business object ID", example = "1001")
    private Long bizId;

    @Schema(description = "Trigger type", example = "manual")
    private String triggerType;

    @Schema(description = "Task status", example = "pending")
    private String status;

    @Schema(description = "Error message")
    private String errorMessage;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

}
