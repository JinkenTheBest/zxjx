package cn.iocoder.yudao.module.project.controller.admin.technical.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalDrawingFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目技术准备 Response VO")
@Data
public class ProjectTechnicalPrepareRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "技术准备 ID", example = "1024")
    private Long id;

    @Schema(description = "技术准备单号", example = "JS-001")
    private String prepareNo;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "项目编号")
    private String projectCode;
    @Schema(description = "项目类型")
    private String projectType;
    @Schema(description = "客户名称")
    private String customerName;
    @Schema(description = "项目数量")
    private java.math.BigDecimal productQty;

    @Schema(description = "技术负责人", example = "1024")
    private Long technicalOwnerUserId;

    @Schema(description = "技术负责人姓名")
    private String technicalOwnerUserName;

    @Schema(description = "技术准备状态", example = "pending")
    private String status;

    @Schema(description = "图纸地址")
    private String drawingUrl;

    @Schema(description = "图纸文件列表及原始文件名")
    private List<ProjectTechnicalDrawingFile> drawingFiles;

    @Schema(description = "图纸说明")
    private String drawingDescription;

    @Schema(description = "工艺要求")
    private String processRequirement;

    @Schema(description = "技术要求")
    private String technicalRequirement;

    @Schema(description = "安全要求")
    private String safetyRequirement;

    @Schema(description = "确认人")
    private Long confirmUserId;

    @Schema(description = "确认人姓名")
    private String confirmUserName;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "当前确认操作日志中的真实确认意见")
    private String confirmReason;

    @Schema(description = "退回原因")
    private String returnReason;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注")
    private String remark;

}
