package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 工序模板分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectProcessTemplatePageReqVO extends PageParam {

    @Schema(description = "工序模板编码", example = "GX-MAIN")
    private String templateCode;

    @Schema(description = "工序模板名称", example = "维修主流程")
    private String templateName;

    @Schema(description = "是否启用", example = "true")
    private Boolean enabled;

}
