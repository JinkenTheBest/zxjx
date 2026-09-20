package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

@Schema(description = "Admin - Project AI task page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectAiTaskPageReqVO extends PageParam {

    @Schema(description = "Business object type", example = "project")
    private String bizType;

    @Schema(description = "Business object ID", example = "1001")
    private Long bizId;

    @Schema(description = "Trigger type", example = "manual")
    private String triggerType;

    @Schema(description = "Task status", example = "success")
    private String status;

    @Schema(description = "Create time range")
    private LocalDateTime[] createTime;

}
