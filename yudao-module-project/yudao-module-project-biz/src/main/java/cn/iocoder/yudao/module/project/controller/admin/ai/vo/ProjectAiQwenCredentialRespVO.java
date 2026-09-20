package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Schema(description = "Admin - Project Qwen credential metadata Response VO")
@Data
@Accessors(chain = true)
public class ProjectAiQwenCredentialRespVO {

    @Schema(description = "Whether this tenant has a credential", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean configured;

    @Schema(description = "Qwen API key")
    private String apiKey;

    @Schema(description = "Qwen OpenAI-compatible API Host")
    private String apiHost;
    private String chatModel;
    private String embeddingModel;

    @Schema(description = "Last update time")
    private LocalDateTime updateTime;
}
