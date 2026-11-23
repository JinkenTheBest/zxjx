package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "Admin/Mobile - Project process task Response VO")
@Data
public class ProjectProcessTaskRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Process task ID", example = "1001")
    private Long id;

    @Schema(description = "Project ID", example = "2001")
    private Long projectId;

    @Schema(description = "项目编号")
    private String projectCode;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "项目类型", allowableValues = {"REPAIR", "PROCESS"})
    private String projectType;

    @Schema(description = "Template ID", example = "3001")
    private Long templateId;

    @Schema(description = "工序模板名称")
    private String templateName;

    @Schema(description = "Template item ID", example = "4001")
    private Long templateItemId;

    @Schema(description = "Process code", example = "repair")
    private String processCode;

    @Schema(description = "Process name", example = "Repair")
    private String processName;

    @Schema(description = "Sort number", example = "1")
    private Integer sortNo;

    @Schema(description = "Weight percent", example = "40.0000")
    private BigDecimal weightPercent;

    @Schema(description = "生成时整道工序初始总工费")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal initialLaborAmount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netInitialLaborAmount;

    @Schema(description = "生成时目标产出数量")
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.fasterxml.jackson.databind.ser.std.ToStringSerializer.class)
    private BigDecimal targetQty;

    @Schema(description = "累计有效报工数量，历史数据不完整时为空")
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.fasterxml.jackson.databind.ser.std.ToStringSerializer.class)
    private BigDecimal reportedQty;

    @Schema(description = "剩余可报数量，历史数据不完整时为空")
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.fasterxml.jackson.databind.ser.std.ToStringSerializer.class)
    private BigDecimal remainingQty;

    @Schema(description = "数量汇总失败的中文原因；存在时禁止报工")
    private String quantitySummaryError;

    @Schema(description = "Owner department ID", example = "5001")
    private Long ownerDeptId;

    @Schema(description = "Owner user ID", example = "6001")
    private Long ownerUserId;

    @Schema(description = "负责人名称")
    private String ownerUserName;

    @Schema(description = "负责部门名称")
    private String ownerDeptName;

    @Schema(description = "Process status", example = "in_progress")
    private String status;

    @Schema(description = "Progress percent", example = "45.0000")
    private BigDecimal progressPercent;

    @Schema(description = "Start time")
    private LocalDateTime startTime;

    @Schema(description = "Finish time")
    private LocalDateTime finishTime;

    @Schema(description = "Planned start date", example = "2026-08-25")
    private LocalDate planStartDate;

    @Schema(description = "Planned finish date", example = "2026-08-29")
    private LocalDate planFinishDate;

    @Schema(description = "是否逾期；历史日期缺失时为空")
    private Boolean overdue;

    @Schema(description = "逾期自然日天数，完工后截至实际完成日；历史日期缺失时为空")
    private Long overdueDays;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

    @Schema(description = "Remark")
    private String remark;

    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal additionalLaborAmount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal totalLaborAmount;
}
