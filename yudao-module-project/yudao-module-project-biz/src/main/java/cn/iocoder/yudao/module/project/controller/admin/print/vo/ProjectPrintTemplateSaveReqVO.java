package cn.iocoder.yudao.module.project.controller.admin.print.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 打印模板新增/修改 Request VO")
@Data
public class ProjectPrintTemplateSaveReqVO {

    @Schema(description = "打印模板 ID", example = "1024")
    private Long id;

    @Schema(description = "业务对象编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "project")
    @NotEmpty(message = "业务对象编码不能为空")
    private String objectCode;

    @Schema(description = "模板编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "project-contact")
    @NotEmpty(message = "模板编码不能为空")
    private String templateCode;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "工作联系单")
    @NotEmpty(message = "模板名称不能为空")
    private String templateName;

    @Schema(description = "单据类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "contact_sheet")
    @NotEmpty(message = "单据类型不能为空")
    private String documentType;

    @Schema(description = "模板内容配置")
    private Map<String, Object> contentConfig;

    @Schema(description = "打印字段", requiredMode = Schema.RequiredMode.REQUIRED)
    @Valid
    @NotEmpty(message = "打印字段不能为空")
    private List<Field> fields;

    @Schema(description = "备注", example = "项目工作联系单")
    private String remark;

    @Schema(description = "管理后台 - 打印模板字段 Request VO")
    @Data
    public static class Field {

        @Schema(description = "字段编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "projectNo")
        @NotEmpty(message = "字段编码不能为空")
        private String fieldCode;

        @Schema(description = "字段标签", requiredMode = Schema.RequiredMode.REQUIRED, example = "项目编号")
        @NotEmpty(message = "字段标签不能为空")
        private String label;

    }

}
