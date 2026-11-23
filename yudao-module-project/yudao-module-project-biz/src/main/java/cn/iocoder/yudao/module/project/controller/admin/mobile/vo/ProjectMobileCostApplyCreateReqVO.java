package cn.iocoder.yudao.module.project.controller.admin.mobile.vo;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

@Schema(description = "Mobile - project cost application create Request VO")
@Data
public class ProjectMobileCostApplyCreateReqVO {

    @Schema(description = "Cost application number", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "FY-2026-001")
    @NotEmpty(message = "Cost application number cannot be empty")
    private String applyNo;

    @Schema(description = "Project ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull(message = "Project cannot be empty")
    @Positive(message = "Project must be positive")
    private Long projectId;

    @Schema(description = "Cost type", requiredMode = Schema.RequiredMode.REQUIRED, example = "transport")
    @NotEmpty(message = "Cost type cannot be empty")
    private String costType;

    @Schema(description = "Cost amount", requiredMode = Schema.RequiredMode.REQUIRED, example = "1200.00")
    @NotNull(message = "Cost amount cannot be empty")
    @DecimalMin(value = "0.01", message = "Cost amount must be greater than 0.00")
    @Digits(integer = 16, fraction = 2, message = "Cost amount supports up to 16 integer digits and 2 decimals")
    @JsonDeserialize(using = ProjectMobileFixedDecimalDeserializer.class)
    private BigDecimal amount;

    @Schema(description = "费用税率（百分数）", example = "13")
    @JsonDeserialize(using = ProjectMobileFixedDecimalDeserializer.class)
    private BigDecimal taxRate;

    @Schema(description = "Occurrence date", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "Occurrence date cannot be empty")
    private LocalDate occurDate;

    @Schema(description = "Cost description", example = "Site transport")
    private String description;

    @Schema(description = "AI risk level", example = "low")
    private String aiRiskLevel;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

}
