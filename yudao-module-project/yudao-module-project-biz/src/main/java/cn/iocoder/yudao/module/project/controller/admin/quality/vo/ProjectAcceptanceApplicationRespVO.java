package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目验收申请 Response VO")
@Data
public class ProjectAcceptanceApplicationRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    private Long id;
    private String requestId;
    private String acceptanceNo;
    private Integer roundNo;
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;
    private Long processTaskId;
    @Schema(description = "工序名称")
    private String processName;
    private String acceptanceType;
    private Long sourceAcceptanceId;
    @Schema(description = "来源验收单号")
    private String sourceAcceptanceNo;
    private Long reworkId;
    @Schema(description = "返修单号")
    private String reworkNo;
    private Long acceptanceRecordId;
    @Schema(description = "处理生成的验收单号")
    private String acceptanceRecordNo;
    private Long applicantUserId;
    @Schema(description = "申请人名称")
    private String applicantUserName;
    private LocalDateTime applyTime;
    private Long inspectorUserId;
    @Schema(description = "验收人名称")
    private String inspectorUserName;
    private LocalDateTime inspectTime;
    @Schema(description = "本轮合格品入库及关联返工的当前进度")
    private cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceProgressDTO currentProgress;
    private String status;
    private String result;
    private BigDecimal batchQty;
    private BigDecimal qualifiedQty;
    private BigDecimal unqualifiedQty;
    private String problemDesc;
    private Boolean fullRework;
    private List<String> attachmentUrls;
    private Map<String, Object> customData;
    private String remark;

}
