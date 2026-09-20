package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project form field definition page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectFormFieldDefPageReqVO extends PageParam {

    @Schema(description = "Form definition ID", example = "10")
    private Long formId;

    @Schema(description = "Form group definition ID", example = "30")
    private Long groupId;

    @Schema(description = "Field code", example = "amount")
    private String fieldCode;

    @Schema(description = "Component type", example = "money-input")
    private String componentType;

    @Schema(description = "Whether required", example = "true")
    private Boolean required;

    @Schema(description = "Whether readonly", example = "false")
    private Boolean readonly;

    @Schema(description = "Whether hidden", example = "false")
    private Boolean hidden;

}
