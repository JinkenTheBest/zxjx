package cn.iocoder.yudao.module.project.controller.admin.approval.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

@Schema(description = "Admin - Project approval application version Response VO")
@Data
@Accessors(chain = true)
public class ProjectApprovalApplicationVersionRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Application type: cost_apply/material_requisition", example = "cost_apply")
    private String applicationType;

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

    @Schema(description = "Approval status", example = "processing")
    private String approvalStatus;

    @Schema(description = "BPM process instance ID", example = "process-1")
    private String processInstanceId;

    @Schema(description = "Cost amount")
    private BigDecimal amount;

}
