package cn.iocoder.yudao.module.project.controller.admin.operationlog.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目操作日志 Response VO")
@Data
public class ProjectOperationLogRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    private Long id;
    private String objectCode;
    private Long bizId;
    @Schema(description = "日志快照中的业务单号，无法解析时为空")
    private String bizNo;
    @Schema(description = "日志快照中的业务描述，无法解析时为空")
    private String bizDescription;
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;
    private String actionType;
    private String actionName;
    private String reason;
    private Long operatorUserId;
    @Schema(description = "操作人名称")
    private String operatorUserName;
    private Long operatorDeptId;
    @Schema(description = "操作部门名称")
    private String operatorDeptName;
    private LocalDateTime operateTime;
    private String remark;
}
