package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;

@Schema(description = "Admin - Project list column definition page Request VO")
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectListColumnDefPageReqVO extends PageParam {

    @Schema(description = "List view definition ID", example = "10")
    private Long viewId;

    @Schema(description = "Field code", example = "amount")
    private String fieldCode;

    @Schema(description = "Column title", example = "Amount")
    private String title;

    @Schema(description = "Fixed side: left/right", example = "left")
    private String fixed;

    @Schema(description = "Column alignment", example = "center")
    private String align;

    @Schema(description = "Whether visible", example = "true")
    private Boolean visible;

    @Schema(description = "Whether sortable", example = "false")
    private Boolean sortable;

    @Schema(description = "Whether summary column", example = "false")
    private Boolean summary;

}
