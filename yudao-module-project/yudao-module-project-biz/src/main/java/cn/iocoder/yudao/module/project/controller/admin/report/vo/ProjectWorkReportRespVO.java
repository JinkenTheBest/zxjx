package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin/Mobile - Project work report Response VO")
@Data
public class ProjectWorkReportRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Work report ID", example = "1024")
    private Long id;

    @Schema(description = "Idempotency request ID", example = "report-request-1")
    private String requestId;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "项目编号")
    private String projectCode;

    @Schema(description = "Project process task ID", example = "2001")
    private Long processTaskId;

    @Schema(description = "工序名称")
    private String processName;

    @Schema(description = "Reporter user ID", example = "3001")
    private Long reportUserId;

    @Schema(description = "报工人名称")
    private String reportUserName;

    @Schema(description = "Reporter department ID", example = "4001")
    private Long reportDeptId;

    @Schema(description = "报工部门名称")
    private String reportDeptName;

    @Schema(description = "Report date")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate reportDate;

    @Schema(description = "Work hours", example = "4.5000")
    private BigDecimal workHours;

    @Schema(description = "Completed quantity", example = "2.0000")
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.fasterxml.jackson.databind.ser.std.ToStringSerializer.class)
    private BigDecimal completedQty;

    @Schema(description = "Process progress after this report", example = "45.0000")
    private BigDecimal progressPercent;

    @Schema(description = "工序当前状态")
    private String processStatus;

    @Schema(description = "工序当前进度，不是本条报工的历史进度快照")
    private BigDecimal currentProgressPercent;

    @Schema(description = "Report content", example = "Repair done")
    private String reportContent;

    @Schema(description = "Problem description", example = "Waiting for spare parts")
    private String problemDesc;

    @Schema(description = "Next plan", example = "Continue assembly")
    private String nextPlan;

    @Schema(description = "Field photo URL list")
    private List<String> attachmentUrls;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

    @Schema(description = "Report status", example = "normal")
    private String status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
