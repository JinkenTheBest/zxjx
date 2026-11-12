package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - Project work report create/update Request VO")
@Data
public class ProjectWorkReportSaveReqVO {

    @Schema(description = "Work report ID", example = "1024")
    private Long id;

    @Schema(description = "Idempotency request ID", example = "report-request-1")
    @Size(max = 100, message = "Request ID cannot exceed 100 characters")
    private String requestId;

    @Schema(description = "Project process task ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "2001")
    @NotNull(message = "Process task cannot be empty")
    private Long processTaskId;

    @Schema(description = "Reporter user ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "3001")
    private Long reportUserId;

    @Schema(description = "Reporter department ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "4001")
    private Long reportDeptId;

    @Schema(description = "Report date", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "Report date cannot be empty")
    private LocalDate reportDate;

    @Schema(description = "历史兼容字段，服务端忽略客户端工时")
    private BigDecimal workHours;

    @Schema(description = "本次完成数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "2.0000")
    @NotNull(message = "数量报工失败：本次数量不能为空")
    @DecimalMin(value = "0", inclusive = false, message = "数量报工失败：本次数量必须大于0")
    @javax.validation.constraints.Digits(integer = 14, fraction = 4,
            message = "数量报工失败：本次数量最多14位整数和4位小数")
    private BigDecimal completedQty;

    @Schema(description = "历史兼容字段，服务端按数量计算进度")
    private BigDecimal progressPercent;

    @Schema(description = "选填工作内容", example = "Disassembly done")
    private String reportContent;

    @Schema(description = "Problem description", example = "Waiting for spare parts")
    private String problemDesc;

    @Schema(description = "Next plan", example = "Continue assembly")
    private String nextPlan;

    @Schema(description = "Field photo URL list")
    private List<String> attachmentUrls;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

}
