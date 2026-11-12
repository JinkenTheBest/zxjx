package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.module.project.enums.ProjectApplicationActionEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Schema(description = "管理后台 - 项目领料申请 Response VO")
@Data
public class ProjectMaterialRequisitionRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @JsonIgnore
    private String creator;

    @Schema(description = "当前登录人可执行动作")
    private Set<ProjectApplicationActionEnum> availableActions;

    @Schema(description = "领料申请 ID", example = "1024")
    private Long id;

    @Schema(description = "版本链根申请单 ID", example = "1000")
    private Long rootApplyId;

    @Schema(description = "上一版本申请单 ID", example = "1001")
    private Long parentApplyId;

    @Schema(description = "版本号", example = "2")
    private Integer versionNo;

    @Schema(description = "是否最新版本", example = "true")
    private Boolean latestFlag;

    @Schema(description = "领料申请单号", example = "LL-2026-001")
    private String requisitionNo;

    @Schema(description = "项目 ID", example = "1001")
    private Long projectId;

    @Schema(description = "成本归属：PROJECT项目、COMPANY公司")
    private String ownerType;
    @Schema(description = "原领料单的出库摘要")
    private ProjectMaterialRequisitionOutboundRespVO.Summary outboundSummary;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "该版本实际物料明细条数")
    private Integer itemCount;

    @Schema(description = "计划审批单 ID", example = "1002")
    private Long planApprovalId;

    @Schema(description = "计划审批单号")
    private String planApprovalNo;

    @Schema(description = "申请人用户 ID", example = "2001")
    private Long applicantUserId;

    @Schema(description = "申请人名称")
    private String applicantUserName;

    @Schema(description = "申请部门 ID", example = "3001")
    private Long applicantDeptId;

    @Schema(description = "申请部门名称")
    private String applicantDeptName;

    @Schema(description = "领料原因", example = "维修使用")
    private String reason;

    @Schema(description = "流程实例 ID", example = "process-1")
    private String processInstanceId;

    @Schema(description = "审批状态", example = "draft")
    private String approvalStatus;

    @Schema(description = "AI 风险等级", example = "low")
    private String aiRiskLevel;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "申请明细")
    private List<Item> items;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "管理后台 - 项目领料申请明细 Response VO")
    @Data
    public static class Item {

        @Schema(description = "明细 ID", example = "1024")
        private Long id;

        @Schema(description = "领料申请 ID", example = "2001")
        private Long requisitionId;

        @Schema(description = "物料 ID", example = "3001")
        private Long materialId;

        private Long warehouseId;

        private String warehouseCode;

        private String warehouseName;

        @Schema(description = "物料名称")
        private String materialName;

        @Schema(description = "物料单位")
        private String unit;

        @Schema(description = "物料规格型号")
        private String specModel;

        @Schema(description = "数量", example = "2.0000")
        private BigDecimal qty;

        @Schema(description = "单价", example = "5.00")
        private BigDecimal unitPrice;

        @Schema(description = "金额", example = "10.00")
        private BigDecimal amount;

        @Schema(description = "备注", example = "液压油")
        private String remark;

    }

}
