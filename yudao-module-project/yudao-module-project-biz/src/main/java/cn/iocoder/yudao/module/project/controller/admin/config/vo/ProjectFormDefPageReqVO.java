package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project form definition page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectFormDefPageReqVO extends PageParam {

    @Schema(description = "Business object code", example = "cost_apply")
    private String objectCode;

    @Schema(description = "Form code", example = "cost_apply_create")
    private String formCode;

    @Schema(description = "Form name", example = "Cost Apply")
    private String formName;

    @Schema(description = "Form scene", example = "create")
    private String scene;

    @Schema(description = "Whether active", example = "true")
    private Boolean activeFlag;

}
