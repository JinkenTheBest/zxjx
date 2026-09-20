package cn.iocoder.yudao.module.project.controller.admin.ai.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

@Schema(description = "Admin - Project AI analysis result page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectAiResultPageReqVO extends PageParam {

    @Schema(description = "Task ID", example = "10")
    private Long taskId;

    @Schema(description = "Business object type", example = "project")
    private String bizType;

    @Schema(description = "Business object ID", example = "1001")
    private Long bizId;

    @Schema(description = "Risk level", example = "high")
    private String riskLevel;

    @Schema(description = "Create time range")
    private LocalDateTime[] createTime;

}
