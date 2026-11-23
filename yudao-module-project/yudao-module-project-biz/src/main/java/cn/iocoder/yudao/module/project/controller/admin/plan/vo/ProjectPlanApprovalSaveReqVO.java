package cn.iocoder.yudao.module.project.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotBlank;

import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目计划审批新增/修改 Request VO")
@Data
public class ProjectPlanApprovalSaveReqVO {

    @Schema(description = "计划审批单 ID", example = "1024")
    private Long id;

    @Schema(description = "计划名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "测试项目外协加工")
    @NotBlank(message = "计划名称不能为空")
    @Size(max = 64, message = "计划名称不能超过 64 个字符")
    private String planNo;

    @Schema(description = "非采购计划必填项目 ID；采购按物料行关联项目", example = "1001")
    private Long projectId;

    @Schema(description = "来源 ID", example = "2001")
    private Long sourceId;

    @Schema(description = "计划类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "年度采购计划")
    @NotEmpty(message = "计划类型不能为空")
    @Size(max = 50, message = "计划类型不能超过 50 个字符")
    private String planType;

    @Schema(description = "采购物料明细，仅采购类型填写")
    private List<ProjectPlanPurchaseItemVO> purchaseItems;

    @Schema(description = "供应商", example = "华东维修材料有限公司")
    @Size(max = 200, message = "供应商不能超过 200 个字符")
    private String supplier;

    @Schema(description = "申请金额", example = "1200.00")
    private BigDecimal amount;

    @Schema(description = "外协申请金额税率（百分数）", example = "13")
    private BigDecimal taxRate;

    @Schema(description = "预算金额", example = "1500.00")
    private BigDecimal budget;

    @Schema(description = "预算金额税率（百分数）", example = "6")
    private BigDecimal budgetTaxRate;

    @Schema(description = "计划内容", example = "采购维修材料")
    @Size(max = 2000, message = "计划内容不能超过 2000 个字符")
    private String content;

    @Schema(description = "申请原因", example = "维修项目需要补充材料")
    @Size(max = 2000, message = "申请原因不能超过 2000 个字符")
    private String reason;

    @Schema(description = "附件地址列表")
    @Size(max = 50, message = "附件不能超过 50 个")
    private List<String> attachmentUrls;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "一期计划")
    @Size(max = 500, message = "备注不能超过 500 个字符")
    private String remark;

}
