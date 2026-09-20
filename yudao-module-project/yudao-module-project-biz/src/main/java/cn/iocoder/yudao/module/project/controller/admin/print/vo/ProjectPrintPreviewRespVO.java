package cn.iocoder.yudao.module.project.controller.admin.print.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 项目打印预览 Response VO")
@Data
public class ProjectPrintPreviewRespVO {

    @Schema(description = "模板 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long templateId;

    @Schema(description = "模板编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "project-contact")
    private String templateCode;

    @Schema(description = "文档类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "contact_sheet")
    private String documentType;

    @Schema(description = "模板版本", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer version;

    @Schema(description = "业务对象编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "project")
    private String objectCode;

    @Schema(description = "业务记录 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    private Long bizId;

    @Schema(description = "已解析字段")
    private Map<String, Object> fields;

    @Schema(description = "字段标签")
    private Map<String, String> labels;

}
