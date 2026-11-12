package cn.iocoder.yudao.module.project.controller.admin.approval.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Admin - Project approval task Response VO")
@Data
@Accessors(chain = true)
public class ProjectApprovalTaskRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "BPM task ID", example = "1024")
    private String taskId;

    @Schema(description = "BPM task name", example = "Leader approval")
    private String taskName;

    @Schema(description = "BPM process instance ID", example = "process-1")
    private String processInstanceId;

    @Schema(description = "BPM task definition key", example = "approve")
    private String taskDefinitionKey;

    @Schema(description = "Task status", example = "1")
    private Integer status;

    @Schema(description = "Approval reason", example = "Approved")
    private String reason;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

    @Schema(description = "End time")
    private LocalDateTime endTime;

    @Schema(description = "Duration in milliseconds", example = "1800000")
    private Long durationInMillis;

    @Schema(description = "Application type: cost_apply/material_requisition/plan_approval", example = "cost_apply")
    private String applicationType;

    @Schema(description = "计划子类型，沿用原申请的planType，采购为purchase或采购")
    private String planType;

    @Schema(description = "Application ID", example = "100")
    private Long applicationId;

    @Schema(description = "Root application ID", example = "90")
    private Long rootApplicationId;

    @Schema(description = "Parent application ID", example = "90")
    private Long parentApplicationId;

    @Schema(description = "Version number", example = "2")
    private Integer versionNo;

    @Schema(description = "Whether this is the latest version", example = "true")
    private Boolean latestFlag;

    @Schema(description = "Application number", example = "FY-001")
    private String applicationNo;

    @Schema(description = "Project ID", example = "20")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "Applicant user ID", example = "30")
    private Long applicantUserId;

    @Schema(description = "申请人名称")
    private String applicantUserName;

    @Schema(description = "Applicant department ID", example = "40")
    private Long applicantDeptId;

    @Schema(description = "申请部门名称")
    private String applicantDeptName;

    @Schema(description = "Approval status", example = "processing")
    private String approvalStatus;

    @Schema(description = "AI risk level", example = "medium")
    private String aiRiskLevel;

    @Schema(description = "Cost amount")
    private BigDecimal amount;

}
