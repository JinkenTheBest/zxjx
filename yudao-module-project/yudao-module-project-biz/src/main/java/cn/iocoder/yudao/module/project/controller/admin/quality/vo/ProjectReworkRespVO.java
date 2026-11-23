package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目返修 Response VO")
@Data
public class ProjectReworkRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "返修记录 ID", example = "1024")
    private Long id;

    @Schema(description = "返修单号", example = "FX-001")
    private String reworkNo;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "来源验收记录 ID", example = "200")
    private Long acceptanceId;

    @Schema(description = "来源验收单号")
    private String acceptanceNo;

    @Schema(description = "来源验收类型")
    private String sourceAcceptanceType;

    @Schema(description = "返修展示名称")
    private String displayName;

    @Schema(description = "返修轮次", example = "1")
    private Integer roundNo;

    @Schema(description = "返工数量（来源验收不合格数量）")
    private BigDecimal reworkQty;

    @Schema(description = "返修状态", example = "pending_rectification")
    private String status;

    @Schema(description = "返修原因", example = "尺寸不合格")
    private String reason;

    @Schema(description = "返修要求", example = "重新加工后复验")
    private String requirement;

    @Schema(description = "开始时间")
    private LocalDateTime startTime;

    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "复验记录 ID", example = "300")
    private Long verifyAcceptanceId;

    @Schema(description = "复验单号")
    private String verifyAcceptanceNo;

    @Schema(description = "本轮已有待检验或处理中的复验申请")
    private boolean pendingReinspection;

    @Schema(description = "本轮待检验的复验申请 ID，仅验收申请查询权限可见")
    private Long pendingReinspectionApplicationId;

    @Schema(description = "本轮待检验的复验申请单号")
    private String pendingReinspectionApplicationNo;

    @Schema(description = "本轮复验申请状态", example = "submitted")
    private String pendingReinspectionApplicationStatus;

    @Schema(description = "返修成本金额", example = "88.50")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal costAmount;

    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal originalCostAmount;

    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;

    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netCostAmount;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate feeDate;

    @Schema(description = "附件地址")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "返修记录")
    private String remark;

}
