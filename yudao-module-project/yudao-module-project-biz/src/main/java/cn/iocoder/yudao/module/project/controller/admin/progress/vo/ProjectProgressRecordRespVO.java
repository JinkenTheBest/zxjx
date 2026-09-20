package cn.iocoder.yudao.module.project.controller.admin.progress.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - project progress record Response VO")
@Data
public class ProjectProgressRecordRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Progress record ID", example = "1024")
    private Long id;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "Report date")
    private LocalDate reportDate;

    @Schema(description = "Project progress percent", example = "35.5000")
    private BigDecimal progressPercent;

    @Schema(description = "Project status", example = "in_progress")
    private String projectStatus;

    @Schema(description = "Progress content", example = "Progress update")
    private String content;

    @Schema(description = "Problem description")
    private String problemDesc;

    @Schema(description = "Handle measure")
    private String handleMeasure;

    @Schema(description = "Next plan")
    private String nextPlan;

    @Schema(description = "Attachment URLs")
    private List<String> attachmentUrls;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

}
