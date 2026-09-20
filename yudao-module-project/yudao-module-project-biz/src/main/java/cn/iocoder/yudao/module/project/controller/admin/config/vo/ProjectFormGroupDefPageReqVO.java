package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project form group definition page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectFormGroupDefPageReqVO extends PageParam {

    @Schema(description = "Form definition ID", example = "10")
    private Long formId;

    @Schema(description = "Group code", example = "apply")
    private String groupCode;

    @Schema(description = "Group name", example = "Apply Info")
    private String groupName;

    @Schema(description = "Whether collapsible", example = "true")
    private Boolean collapsible;

    @Schema(description = "Whether expanded by default", example = "true")
    private Boolean defaultExpand;

}
