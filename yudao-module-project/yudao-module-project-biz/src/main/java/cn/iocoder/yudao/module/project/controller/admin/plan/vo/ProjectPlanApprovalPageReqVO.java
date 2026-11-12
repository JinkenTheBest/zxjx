package cn.iocoder.yudao.module.project.controller.admin.plan.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目计划审批分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectPlanApprovalPageReqVO extends PageParam {

    @Schema(description = "计划审批单号", example = "JH-2026-001")
    private String planNo;

    @Schema(description = "项目 ID", example = "1001")
    private Long projectId;

    @Schema(description = "计划类型", example = "年度采购计划")
    private String planType;

    @Schema(description = "仅查询采购；false仅普通计划，未传保持原查询")
    private Boolean purchaseOnly;

    @Schema(description = "采购入库来源专用：排除所有物料均已有效入库的审批，未传保持普通列表口径")
    private Boolean excludeFullyInbound;

    @Schema(description = "审批状态", example = "draft")
    private String status;

    @Schema(description = "申请人用户 ID", example = "2001")
    private Long applicantUserId;

    @Schema(description = "申请部门 ID", example = "3001")
    private Long applicantDeptId;

}
