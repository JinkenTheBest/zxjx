package cn.iocoder.yudao.module.project.controller.admin.receipt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "Admin - project receipt record Response VO")
@Data
public class ProjectReceiptRecordRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Receipt record ID", example = "1024")
    private Long id;

    @Schema(description = "Receipt number", example = "SK-2026-001")
    private String receiptNo;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "项目业务编号")
    private String projectCode;

    @Schema(description = "Receipt amount", example = "20000.00")
    private BigDecimal receiptAmount;

    @Schema(description = "Receipt date")
    private LocalDate receiptDate;

    @Schema(description = "Payer name", example = "Customer A")
    private String payerName;

    @Schema(description = "BPM process instance ID", example = "process-1")
    private String processInstanceId;

    @Schema(description = "Approval status", example = "draft")
    private String approvalStatus;

    @Schema(description = "Remark", example = "First receipt")
    private String remark;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

}
