package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

@Schema(description = "Admin - Project AI dashboard source page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public class ProjectAiDashboardSourcePageReqVO extends PageParam {

    @Schema(description = "Snapshot run ID", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "9007199254740993")
    @NotNull(message = "运行编号不能为空")
    @Positive(message = "运行编号必须为正数")
    private Long runId;

    @Schema(description = "Fixed dashboard section key", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project-summary")
    @NotNull(message = "分析区块不能为空")
    @Pattern(regexp = "project-summary|cost-risk|inventory-warning|expense-anomaly|management-advice",
            message = "分析区块不在允许范围内")
    private String sectionKey;

    @Schema(description = "Finding ID returned by the dashboard", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project_progress:0")
    @NotBlank(message = "分析结论不能为空")
    @Size(max = 128, message = "分析结论编号长度不能超过128个字符")
    private String findingId;

}
