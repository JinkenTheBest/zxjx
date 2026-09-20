package cn.iocoder.yudao.module.project.controller.admin.receipt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

@Schema(description = "Admin - project receipt record create/update Request VO")
@Data
public class ProjectReceiptRecordSaveReqVO {

    @Schema(description = "Receipt record ID", example = "1024")
    private Long id;

    @Schema(description = "Receipt number", requiredMode = Schema.RequiredMode.REQUIRED, example = "SK-2026-001")
    @NotBlank(message = "回款单号不能为空")
    @Size(max = 64, message = "回款单号不能超过64字")
    private String receiptNo;

    @Schema(description = "Project ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull(message = "请选择项目")
    private Long projectId;

    @Schema(description = "Receipt amount", requiredMode = Schema.RequiredMode.REQUIRED, example = "20000.00")
    @NotNull(message = "回款金额不能为空")
    @DecimalMin(value = "0", inclusive = false, message = "回款金额必须大于零")
    @Digits(integer = 16, fraction = 2, message = "回款金额最多16位整数、2位小数")
    private BigDecimal receiptAmount;

    @Schema(description = "Receipt date", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择回款日期")
    private LocalDate receiptDate;

    @Schema(description = "Payer name", example = "Customer A")
    @Size(max = 200, message = "付款方不能超过200字")
    private String payerName;

    @Schema(description = "Remark", example = "First receipt")
    @Size(max = 500, message = "备注不能超过500字")
    private String remark;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

}
