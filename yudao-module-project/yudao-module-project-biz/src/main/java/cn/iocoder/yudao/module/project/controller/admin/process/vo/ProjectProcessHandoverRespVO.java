package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Admin/Mobile - Project process handover review Response VO")
@Data
public class ProjectProcessHandoverRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Handover review ID", example = "1024")
    private Long id;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "Previous process task ID", example = "2001")
    private Long previousTaskId;

    @Schema(description = "上道工序名称")
    private String previousTaskName;

    @Schema(description = "Next process task ID", example = "2002")
    private Long nextTaskId;

    @Schema(description = "下道工序名称")
    private String nextTaskName;

    @Schema(description = "Review round", example = "1")
    private Integer reviewRound;

    @Schema(description = "Review status", example = "pending")
    private String status;

    @Schema(description = "Submitter user ID", example = "3001")
    private Long submittedBy;

    @Schema(description = "提交人名称")
    private String submittedByName;

    @Schema(description = "Submission time")
    private LocalDateTime submittedAt;

    @Schema(description = "Reviewer user ID snapshot", example = "3002")
    private Long reviewerUserId;

    @Schema(description = "审核人名称（按记录的审核人编号查询）")
    private String reviewerUserName;

    @Schema(description = "Review time")
    private LocalDateTime reviewedAt;

    @Schema(description = "Rejection reason")
    private String rejectReason;

    @Schema(description = "Handover attachment URL list")
    private List<String> attachmentUrls;

    @Schema(description = "Submitter remark")
    private String remark;

    @Schema(description = "Reviewer remark")
    private String reviewRemark;

    @Schema(description = "Creation time")
    private LocalDateTime createTime;

}
