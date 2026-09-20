package cn.iocoder.yudao.module.project.controller.admin.receipt.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "Admin - project receipt record page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectReceiptRecordPageReqVO extends PageParam {

    @Schema(description = "Receipt number", example = "SK-2026-001")
    private String receiptNo;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Receipt date range")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate[] receiptDate;

    @Schema(description = "Payer name", example = "Customer A")
    private String payerName;

    @Schema(description = "Approval status", example = "draft")
    private String approvalStatus;

}
