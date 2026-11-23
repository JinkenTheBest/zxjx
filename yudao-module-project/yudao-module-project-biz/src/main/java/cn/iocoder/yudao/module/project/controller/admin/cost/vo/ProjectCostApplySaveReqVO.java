package cn.iocoder.yudao.module.project.controller.admin.cost.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

@Schema(description = "管理后台 - 项目费用申请新增/修改 Request VO")
@Data
public class ProjectCostApplySaveReqVO {

    @Schema(description = "费用申请 ID", example = "1024")
    private Long id;

    @Schema(description = "申请单号", example = "FY-2026-001")
    private String applyNo;

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull(message = "项目不能为空")
    private Long projectId;

    @Schema(description = "计划审批单 ID", example = "1002")
    private Long planApprovalId;

    @Schema(description = "申请人用户 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "2001")
    @NotNull(message = "申请人不能为空")
    private Long applicantUserId;

    @Schema(description = "申请部门 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "3001")
    @NotNull(message = "申请部门不能为空")
    private Long applicantDeptId;

    @Schema(description = "费用类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "transport")
    @NotEmpty(message = "费用类型不能为空")
    private String costType;

    @Schema(description = "费用金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "1200.00")
    @NotNull(message = "费用金额不能为空")
    @DecimalMin(value = "0.01", message = "费用金额必须为正数")
    @Digits(integer = 16, fraction = 2, message = "费用金额最多16位整数且最多2位小数")
    private BigDecimal amount;

    @Schema(description = "费用税率（百分数）", example = "13")
    private BigDecimal taxRate;

    @Schema(description = "发生日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "发生日期不能为空")
    private LocalDate occurDate;

    @Schema(description = "费用说明", example = "项目运输费")
    private String description;

    @Schema(description = "AI 风险等级", example = "low")
    private String aiRiskLevel;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

}
