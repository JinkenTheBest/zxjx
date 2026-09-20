package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.util.List;

@Schema(description = "Admin - Project AI knowledge retrieval Request VO")
@Data
@Accessors(chain = true)
public class ProjectAiKnowledgeRetrieveReqVO {

    @Schema(description = "Knowledge query", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "What quality risks does the project have?")
    @NotBlank(message = "Knowledge query cannot be blank")
    @Size(max = 2000, message = "Knowledge query cannot exceed 2000 characters")
    private String query;

    @Schema(description = "Project IDs", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "[1001, 1002]")
    @NotEmpty(message = "Project IDs cannot be empty")
    @Size(max = 100, message = "Project IDs cannot exceed 100 items")
    private List<@NotNull(message = "Project ID cannot be null")
            @Positive(message = "Project ID must be greater than 0") Long> projectIds;

    @Schema(description = "Maximum evidence count", example = "10")
    @Min(value = 1, message = "Evidence limit must be at least 1")
    @Max(value = 50, message = "Evidence limit cannot exceed 50")
    private Integer limit;

}
