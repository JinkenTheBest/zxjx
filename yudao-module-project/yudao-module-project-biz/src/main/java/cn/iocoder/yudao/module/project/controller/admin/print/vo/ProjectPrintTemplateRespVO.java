package cn.iocoder.yudao.module.project.controller.admin.print.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - 打印模板 Response VO")
@Data
public class ProjectPrintTemplateRespVO {

    @Schema(description = "打印模板 ID", example = "1024")
    private Long id;

    @Schema(description = "业务对象编码", example = "project")
    private String objectCode;

    @Schema(description = "模板编码", example = "project-contact")
    private String templateCode;

    @Schema(description = "模板名称", example = "工作联系单")
    private String templateName;

    @Schema(description = "单据类型", example = "contact_sheet")
    private String documentType;

    @Schema(description = "版本号", example = "3")
    private Integer version;

    @Schema(description = "是否启用", example = "true")
    private Boolean activeFlag;

    @Schema(description = "模板内容配置")
    private Map<String, Object> contentConfig;

    @Schema(description = "打印字段配置")
    private Map<String, Object> fieldConfig;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
