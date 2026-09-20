package cn.iocoder.yudao.module.project.controller.admin.technical.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalDrawingFile;

import javax.validation.Valid;
import java.util.List;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.Map;

@Schema(description = "管理后台 - 项目技术准备新增/修改 Request VO")
@Data
public class ProjectTechnicalPrepareSaveReqVO {

    @Schema(description = "技术准备 ID", example = "1024")
    private Long id;

    @Schema(description = "技术准备单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "JS-001")
    @NotEmpty(message = "技术准备单号不能为空")
    @Size(max = 64, message = "技术准备单号不能超过 64 个字符")
    private String prepareNo;

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "项目不能为空")
    private Long projectId;

    @Schema(description = "技术负责人", example = "1024")
    private Long technicalOwnerUserId;

    @Schema(description = "图纸地址", example = "https://example.com/drawing.pdf")
    @Size(max = 500, message = "图纸地址不能超过 500 个字符")
    private String drawingUrl;

    @Schema(description = "图纸文件列表；空数组表示移除全部图纸，未传则保留旧数据")
    @Valid
    private List<@NotNull(message = "图纸文件不能为空") ProjectTechnicalDrawingFile> drawingFiles;

    @Schema(description = "图纸说明", example = "总装图及关键尺寸说明")
    @Size(max = 500, message = "图纸说明不能超过 500 个字符")
    private String drawingDescription;

    @Schema(description = "工艺要求", example = "按图纸工艺执行")
    @Size(max = 2000, message = "工艺要求不能超过 2000 个字符")
    private String processRequirement;

    @Schema(description = "技术要求", example = "技术交底完成")
    @Size(max = 2000, message = "技术要求不能超过 2000 个字符")
    private String technicalRequirement;

    @Schema(description = "安全要求", example = "断电挂牌")
    @Size(max = 2000, message = "安全要求不能超过 2000 个字符")
    private String safetyRequirement;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "技术准备")
    @Size(max = 500, message = "备注不能超过 500 个字符")
    private String remark;

}
