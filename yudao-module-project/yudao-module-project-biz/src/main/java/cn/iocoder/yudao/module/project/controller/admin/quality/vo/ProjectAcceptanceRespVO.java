package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目验收 Response VO")
@Data
public class ProjectAcceptanceRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "验收记录 ID", example = "1024")
    private Long id;

    @Schema(description = "验收单号", example = "YS-001")
    private String acceptanceNo;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "工序任务 ID", example = "200")
    private Long processTaskId;

    @Schema(description = "工序名称")
    private String processName;

    @Schema(description = "验收批次数量", example = "10.0000")
    private BigDecimal batchQty;

    @Schema(description = "验收类型", example = "initial")
    private String acceptanceType;

    @Schema(description = "直接来源验收记录 ID", example = "1024")
    private Long sourceAcceptanceId;

    @Schema(description = "直接来源验收单号")
    private String sourceAcceptanceNo;

    @Schema(description = "返修记录 ID", example = "2048")
    private Long reworkId;

    @Schema(description = "返修单号")
    private String reworkNo;

    @Schema(description = "验收状态", example = "qualified")
    private String status;

    @Schema(description = "验收结果", example = "qualified")
    private String result;

    @Schema(description = "验收日期", example = "2026-07-09")
    private LocalDate acceptanceDate;

    @Schema(description = "验收人 ID", example = "30")
    private Long inspectorUserId;

    @Schema(description = "验收人名称")
    private String inspectorUserName;

    @Schema(description = "合格数量", example = "2.0000")
    private BigDecimal qualifiedQty;

    @Schema(description = "不合格数量", example = "1.0000")
    private BigDecimal unqualifiedQty;

    @Schema(description = "附件地址")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "验收记录")
    private String remark;

}
