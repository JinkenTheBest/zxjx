package cn.iocoder.yudao.module.project.controller.admin.print.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 打印模板分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectPrintTemplatePageReqVO extends PageParam {

    @Schema(description = "业务对象编码", example = "project")
    private String objectCode;

    @Schema(description = "模板编码", example = "project-contact")
    private String templateCode;

    @Schema(description = "模板名称", example = "工作联系单")
    private String templateName;

    @Schema(description = "单据类型", example = "contact_sheet")
    private String documentType;

    @Schema(description = "是否启用", example = "true")
    private Boolean activeFlag;

}
