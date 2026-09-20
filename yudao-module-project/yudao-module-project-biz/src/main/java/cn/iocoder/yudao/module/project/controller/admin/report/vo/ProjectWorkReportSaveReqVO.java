package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotEmpty;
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
    @NotNull(message = "Reporter cannot be empty")
    private Long reportUserId;

    @Schema(description = "Reporter department ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "4001")
    @NotNull(message = "Reporter department cannot be empty")
    private Long reportDeptId;

    @Schema(description = "Report date", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "Report date cannot be empty")
    private LocalDate reportDate;

    @Schema(description = "Work hours", requiredMode = Schema.RequiredMode.REQUIRED, example = "4.50")
    @NotNull(message = "Work hours cannot be empty")
    @DecimalMin(value = "0.0001", message = "Work hours must be greater than 0")
    private BigDecimal workHours;

    @Schema(description = "Completed quantity", example = "2.0000")
    @DecimalMin(value = "0.0000", message = "Completed quantity cannot be negative")
    @javax.validation.constraints.Digits(integer = 14, fraction = 4,
            message = "Completed quantity supports up to 14 integer digits and 4 decimals")
    private BigDecimal completedQty;

    @Schema(description = "Process progress after this report", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "45.5000")
    @NotNull(message = "Progress cannot be empty")
    @DecimalMin(value = "0.0000", message = "Progress cannot be less than 0")
    @DecimalMax(value = "100.0000", message = "Progress cannot be greater than 100")
    private BigDecimal progressPercent;

    @Schema(description = "Report content", requiredMode = Schema.RequiredMode.REQUIRED, example = "Disassembly done")
    @NotEmpty(message = "Report content cannot be empty")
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
