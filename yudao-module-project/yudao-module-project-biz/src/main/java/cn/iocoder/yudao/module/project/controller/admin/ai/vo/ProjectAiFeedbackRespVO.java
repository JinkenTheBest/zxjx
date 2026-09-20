package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Schema(description = "Admin - Project AI feedback Response VO")
@Data
@Accessors(chain = true)
public class ProjectAiFeedbackRespVO {

    @Schema(description = "Feedback ID", example = "30")
    private Long id;

    @Schema(description = "AI result ID", example = "20")
    private Long resultId;

    @Schema(description = "AI task ID", example = "10")
    private Long taskId;

    @Schema(description = "Business type", example = "project")
    private String bizType;

    @Schema(description = "Business ID", example = "1001")
    private Long bizId;

    @Schema(description = "Feedback type", example = "adopt")
    private String feedbackType;

    @Schema(description = "Feedback content")
    private String feedbackContent;

    @Schema(description = "Feedback user ID", example = "99")
    private Long feedbackUserId;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

}
