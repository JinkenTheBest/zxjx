package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project business object definition page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectObjectDefPageReqVO extends PageParam {

    @Schema(description = "Business object code", example = "cost_apply")
    private String objectCode;

    @Schema(description = "Business object name", example = "Cost Apply")
    private String objectName;

    @Schema(description = "Physical table name", example = "project_cost_apply")
    private String tableName;

    @Schema(description = "Object type", example = "1")
    private Integer objectType;

    @Schema(description = "Whether process is enabled", example = "true")
    private Boolean enableProcess;

    @Schema(description = "Status", example = "0")
    private Integer status;

}
