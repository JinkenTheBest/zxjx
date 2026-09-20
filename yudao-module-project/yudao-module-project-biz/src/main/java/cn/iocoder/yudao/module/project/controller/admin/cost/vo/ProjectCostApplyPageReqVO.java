package cn.iocoder.yudao.module.project.controller.admin.cost.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目费用申请分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectCostApplyPageReqVO extends PageParam {

    @Schema(description = "申请单号", example = "FY-2026-001")
    private String applyNo;

    @Schema(description = "项目 ID", example = "1001")
    private Long projectId;

    @Schema(description = "申请人用户 ID", example = "2001")
    private Long applicantUserId;

    @Schema(description = "申请部门 ID", example = "3001")
    private Long applicantDeptId;

    @Schema(description = "费用类型", example = "transport")
    private String costType;

    @Schema(description = "审批状态", example = "draft")
    private String approvalStatus;

    @Schema(description = "AI 风险等级", example = "low")
    private String aiRiskLevel;

}
