package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "Admin - project material requisition page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectMaterialRequisitionPageReqVO extends PageParam {

    @Schema(description = "Material requisition number", example = "LL-2026-001")
    private String requisitionNo;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Applicant user ID", example = "2001")
    private Long applicantUserId;

    @Schema(description = "Applicant department ID", example = "3001")
    private Long applicantDeptId;

    @Schema(description = "Approval status", example = "draft")
    private String approvalStatus;

    @Schema(description = "AI risk level", example = "low")
    private String aiRiskLevel;

}
