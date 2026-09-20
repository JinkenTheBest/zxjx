package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目验收新增 Request VO")
@Data
public class ProjectAcceptanceSaveReqVO {

    @Schema(description = "验收记录 ID", example = "1024")
    private Long id;

    @Schema(description = "验收单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "YS-001")
    @NotEmpty(message = "验收单号不能为空")
    private String acceptanceNo;

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "项目不能为空")
    private Long projectId;

    @Schema(description = "验收批次数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.0000")
    @NotNull(message = "验收批次数量不能为空")
    @Digits(integer = 14, fraction = 4, message = "验收批次数量最多 14 位整数和 4 位小数")
    private BigDecimal batchQty;

    @Schema(description = "验收类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "initial")
    @NotBlank(message = "验收类型不能为空")
    private String acceptanceType;

    @Schema(description = "直接来源验收记录 ID", example = "1024")
    private Long sourceAcceptanceId;

    @Schema(description = "返修记录 ID", example = "2048")
    private Long reworkId;

    @Schema(description = "验收日期", example = "2026-07-09")
    private LocalDate acceptanceDate;

    @Schema(description = "合格数量", example = "2.0000")
    @NotNull(message = "合格数量不能为空")
    @Digits(integer = 14, fraction = 4, message = "合格数量最多 14 位整数和 4 位小数")
    private BigDecimal qualifiedQty;

    @Schema(description = "不合格数量", example = "1.0000")
    @NotNull(message = "不合格数量不能为空")
    @Digits(integer = 14, fraction = 4, message = "不合格数量最多 14 位整数和 4 位小数")
    private BigDecimal unqualifiedQty;

    @Schema(description = "附件地址")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "验收记录")
    private String remark;

    @Schema(description = "不合格返修单号", example = "FX-001")
    private String reworkNo;

    @Schema(description = "不合格原因", example = "尺寸不合格")
    private String reworkReason;

    @Schema(description = "返修要求", example = "重新加工后复验")
    private String reworkRequirement;

}
