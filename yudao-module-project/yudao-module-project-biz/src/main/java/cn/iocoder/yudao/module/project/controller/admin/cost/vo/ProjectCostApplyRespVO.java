package cn.iocoder.yudao.module.project.controller.admin.cost.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.annotation.JsonIgnore;
import cn.iocoder.yudao.module.project.enums.ProjectApplicationActionEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

@Schema(description = "管理后台 - 项目费用申请 Response VO")
@Data
public class ProjectCostApplyRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @JsonIgnore
    private String creator;

    @Schema(description = "当前登录人可执行动作")
    private Set<ProjectApplicationActionEnum> availableActions;

    @Schema(description = "费用申请 ID", example = "1024")
    private Long id;

    @Schema(description = "版本链根申请单 ID", example = "1000")
    private Long rootApplyId;

    @Schema(description = "上一版本申请单 ID", example = "1001")
    private Long parentApplyId;

    @Schema(description = "版本号", example = "2")
    private Integer versionNo;

    @Schema(description = "是否最新版本", example = "true")
    private Boolean latestFlag;

    @Schema(description = "申请单号", example = "FY-2026-001")
    private String applyNo;

    @Schema(description = "项目 ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "计划审批单 ID", example = "1002")
    private Long planApprovalId;

    @Schema(description = "计划审批单号")
    private String planApprovalNo;

    @Schema(description = "申请人用户 ID", example = "2001")
    private Long applicantUserId;

    @Schema(description = "申请人名称")
    private String applicantUserName;

    @Schema(description = "申请部门 ID", example = "3001")
    private Long applicantDeptId;

    @Schema(description = "申请部门名称")
    private String applicantDeptName;

    @Schema(description = "费用类型", example = "transport")
    private String costType;

    @Schema(description = "含税费用金额", example = "1200.00")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal amount;

    @Schema(description = "费用税率（百分数）", example = "13")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;

    @Schema(description = "税后费用金额")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netAmount;

    @Schema(description = "有效费用金额")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    public BigDecimal getEffectiveAmount() {
        return ProjectTaxMoney.effective(amount, netAmount);
    }

    @Schema(description = "发生日期")
    private LocalDate occurDate;

    @Schema(description = "费用说明", example = "项目运输费")
    private String description;

    @Schema(description = "流程实例 ID", example = "process-1")
    private String processInstanceId;

    @Schema(description = "审批状态", example = "draft")
    private String approvalStatus;

    @Schema(description = "AI 风险等级", example = "low")
    private String aiRiskLevel;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
