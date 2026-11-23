package cn.iocoder.yudao.module.project.controller.admin.dispatch.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - 项目派工历史 Response VO")
@Data
public class ProjectDispatchHistoryRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "派工历史 ID", example = "1024")
    private Long id;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "项目工序 ID", example = "200")
    private Long processTaskId;

    @Schema(description = "工序名称")
    private String processName;

    @Schema(description = "派工动作", example = "dispatch")
    private String actionType;

    private Long fromOwnerDeptId;

    private Long fromOwnerUserId;

    private Long toOwnerDeptId;

    private Long toOwnerUserId;

    @Schema(description = "转移时工序进度", example = "35.5000")
    private BigDecimal transferProgress;

    @Schema(description = "原负责部门名称")
    private String fromOwnerDeptName;

    @Schema(description = "原负责人名称")
    private String fromOwnerUserName;

    @Schema(description = "新负责部门名称")
    private String toOwnerDeptName;

    @Schema(description = "新负责人名称")
    private String toOwnerUserName;

    @Schema(description = "原因")
    private String reason;

    @Schema(description = "操作人")
    private Long operatorUserId;

    @Schema(description = "操作人名称")
    private String operatorUserName;

    @Schema(description = "操作时间")
    private LocalDateTime operateTime;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "变更前工序快照")
    private Map<String, Object> beforeSnapshot;

    @Schema(description = "变更后工序快照")
    private Map<String, Object> afterSnapshot;

    @Schema(description = "备注")
    private String remark;

    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal additionalLaborAmount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal grossAdditionalLaborAmount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netAdditionalLaborAmount;
    private java.time.LocalDate feeDate;
    private java.time.LocalDate occurDate;
    private String laborMonth;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal totalLaborAmount;
}
