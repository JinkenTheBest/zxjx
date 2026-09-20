package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project field permission page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectFieldPermissionPageReqVO extends PageParam {

    @Schema(description = "Business object code", example = "cost_apply")
    private String objectCode;

    @Schema(description = "Field code", example = "amount")
    private String fieldCode;

    @Schema(description = "Scene", example = "approve")
    private String scene;

    @Schema(description = "Role ID", example = "200")
    private Long roleId;

    @Schema(description = "User ID", example = "99")
    private Long userId;

    @Schema(description = "Whether visible", example = "true")
    private Boolean visible;

    @Schema(description = "Whether editable", example = "false")
    private Boolean editable;

}
