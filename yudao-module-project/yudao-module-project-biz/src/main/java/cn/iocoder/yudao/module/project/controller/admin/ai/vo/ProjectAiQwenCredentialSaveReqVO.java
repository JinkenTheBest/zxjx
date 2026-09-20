package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Schema(description = "Admin - Save the current tenant Qwen connection")
@JsonIgnoreProperties(ignoreUnknown = false)
@Data
public class ProjectAiQwenCredentialSaveReqVO {

    @Schema(description = "Qwen API key", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "apiKey must not be blank")
    @Size(max = 2048, message = "apiKey must not exceed 2048 characters")
    private String apiKey;

    @Schema(description = "Qwen OpenAI-compatible API Host", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "apiHost must not be blank")
    @Size(max = 512, message = "apiHost must not exceed 512 characters")
    private String apiHost;

    @NotBlank(message = "请输入对话模型")
    @Size(max = 128, message = "对话模型名称不能超过 128 个字符")
    private String chatModel;

    @NotBlank(message = "请输入向量模型")
    @Size(max = 128, message = "向量模型名称不能超过 128 个字符")
    private String embeddingModel;

}
