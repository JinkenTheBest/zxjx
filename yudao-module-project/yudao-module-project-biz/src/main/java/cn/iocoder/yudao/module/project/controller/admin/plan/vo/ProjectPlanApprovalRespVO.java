package cn.iocoder.yudao.module.project.controller.admin.plan.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.enums.ProjectApplicationActionEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Schema(description = "管理后台 - 项目计划审批 Response VO")
@Data
public class ProjectPlanApprovalRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @JsonIgnore
    private String creator;

    @Schema(description = "当前登录人可执行动作")
    private Set<ProjectApplicationActionEnum> availableActions;

    @Schema(description = "计划审批单 ID", example = "1024")
    private Long id;

    @Schema(description = "计划审批单号", example = "JH-2026-001")
    private String planNo;

    @Schema(description = "项目 ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "来源 ID", example = "2001")
    private Long sourceId;

    @Schema(description = "计划类型", example = "年度采购计划")
    private String planType;

    @Schema(description = "采购物料明细，仅采购类型填写")
    private List<ProjectPlanPurchaseItemVO> purchaseItems;

    @Schema(description = "采购归属摘要，由采购明细计算")
    private String purchaseOwnershipLabel;

    @Schema(description = "供应商", example = "华东维修材料有限公司")
    private String supplier;

    @Schema(description = "申请金额", example = "1200.00")
    private BigDecimal amount;

    @Schema(description = "外协申请金额税率（百分数）", example = "13")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;

    @Schema(description = "外协申请税后金额")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netAmount;

    @Schema(description = "预算金额", example = "1500.00")
    private BigDecimal budget;

    @Schema(description = "预算金额税率（百分数）", example = "6")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal budgetTaxRate;

    @Schema(description = "税后预算金额")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netBudget;

    @Schema(description = "审批状态", example = "draft")
    private String status;

    @Schema(description = "流程实例 ID", example = "process-1")
    private String processInstanceId;

    @Schema(description = "申请人用户 ID", example = "2001")
    private Long applicantUserId;

    @Schema(description = "申请人名称")
    private String applicantUserName;

    @Schema(description = "申请部门 ID", example = "3001")
    private Long applicantDeptId;

    @Schema(description = "申请部门名称")
    private String applicantDeptName;

    @Schema(description = "提交时间")
    private LocalDateTime submitTime;

    @Schema(description = "审批通过时间")
    private LocalDateTime approveTime;

    @Schema(description = "计划内容", example = "领用维修材料")
    private String content;

    @Schema(description = "申请原因", example = "维修项目需要补充材料")
    private String reason;

    @Schema(description = "附件地址列表")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "一期计划")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "保留原精度的申请金额文本", example = "1200.00", accessMode = Schema.AccessMode.READ_ONLY)
    public String getAmountText() {
        return amount == null ? null : amount.toPlainString();
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "保留原精度的预算金额文本", example = "1500.00", accessMode = Schema.AccessMode.READ_ONLY)
    public String getBudgetText() {
        return budget == null ? null : budget.toPlainString();
    }

    @JsonSerialize(using = PurchasePriceSerializer.class)
    public BigDecimal getEffectiveAmount() {
        return ProjectTaxMoney.effective(amount, netAmount);
    }

    @JsonSerialize(using = PurchasePriceSerializer.class)
    public BigDecimal getEffectiveBudget() {
        if ("outsourcing".equals(planType) || "外协".equals(planType)) {
            return budget;
        }
        return ProjectTaxMoney.effective(budget, netBudget);
    }
}
