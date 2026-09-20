package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project list view definition page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectListViewDefPageReqVO extends PageParam {

    @Schema(description = "Business object code", example = "cost_apply")
    private String objectCode;

    @Schema(description = "List view code", example = "cost_apply_list")
    private String viewCode;

    @Schema(description = "List view name", example = "Cost Apply")
    private String viewName;

    @Schema(description = "List view scene", example = "list")
    private String scene;

    @Schema(description = "Owner type: 0 system, 1 role, 2 user", example = "0")
    private Integer ownerType;

    @Schema(description = "Whether default view", example = "false")
    private Boolean defaultFlag;

}
