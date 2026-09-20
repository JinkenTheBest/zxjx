package cn.iocoder.yudao.module.project.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - 项目状态流转 Request VO")
@Data
public class ProjectBaseStatusTransitionReqVO {

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目 ID 不能为空")
    private Long id;

    @Schema(description = "目标状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "opened")
    @NotEmpty(message = "目标状态不能为空")
    private String targetStatus;

    @Schema(description = "操作类型", example = "open")
    private String actionType;

    @Schema(description = "操作名称", example = "开单")
    private String actionName;

    @Schema(description = "操作原因", example = "客户确认开单")
    private String reason;

    @Schema(description = "备注", example = "主流程状态流转")
    private String remark;

}
