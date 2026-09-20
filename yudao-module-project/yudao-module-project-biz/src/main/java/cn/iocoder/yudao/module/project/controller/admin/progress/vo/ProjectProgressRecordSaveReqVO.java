package cn.iocoder.yudao.module.project.controller.admin.progress.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目进度记录新增 Request VO")
@Data
public class ProjectProgressRecordSaveReqVO {

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目 ID 不能为空")
    private Long projectId;

    @Schema(description = "填报日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "填报日期不能为空")
    private LocalDate reportDate;

    @Schema(description = "项目进度", requiredMode = Schema.RequiredMode.REQUIRED, example = "35.5000")
    @NotNull(message = "项目进度不能为空")
    @DecimalMin(value = "0.0000", message = "Progress cannot be less than 0")
    @DecimalMax(value = "100.0000", message = "Progress cannot be greater than 100")
    private BigDecimal progressPercent;

    @Schema(description = "项目状态", example = "in_progress")
    private String projectStatus;

    @Schema(description = "进度内容", example = "拆解完成，准备装配")
    private String content;

    @Schema(description = "问题说明", example = "无")
    private String problemDesc;

    @Schema(description = "处理措施", example = "按计划推进")
    private String handleMeasure;

    @Schema(description = "下一步计划", example = "装配")
    private String nextPlan;

    @Schema(description = "附件 URL 列表")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

}
