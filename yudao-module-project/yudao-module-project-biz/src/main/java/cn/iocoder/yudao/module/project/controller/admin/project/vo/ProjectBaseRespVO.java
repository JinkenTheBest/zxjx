package cn.iocoder.yudao.module.project.controller.admin.project.vo;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - 项目档案 Response VO")
@Data
public class ProjectBaseRespVO {

    @Schema(description = "项目 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "PJ-2026-001")
    private String projectCode;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "液压支架维修项目")
    private String projectName;

    @Schema(description = "项目类型：维修/制作", example = "REPAIR")
    private String projectType;

    @Schema(description = "客户名称", example = "山西某煤矿")
    private String customerName;

    private Long customerId;

    @Schema(description = "产品名称", example = "液压支架")
    private String productName;

    @Schema(description = "规格型号", example = "ZY6800")
    private String specModel;

    @Schema(description = "产品数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.0000")
    private BigDecimal productQty;

    @Schema(description = "已生成工序，项目数量冻结")
    private Boolean processQuantityLocked;

    @Schema(description = "产品单位", example = "台")
    private String productUnit;

    @Schema(description = "归集合同 ID", example = "3001")
    private Long contractId;

    @Schema(description = "归集合同单号")
    private String contractNo;

    @Schema(description = "项目负责人用户 ID", example = "1001")
    private Long ownerUserId;

    @Schema(description = "项目负责人姓名")
    private String ownerUserName;

    @Schema(description = "所属部门 ID", example = "2001")
    private Long ownerDeptId;

    @Schema(description = "所属部门名称")
    private String ownerDeptName;

    @Schema(description = "项目状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "draft")
    private String status;

    @Schema(description = "合同金额", example = "120000.00")
    private BigDecimal contractAmount;

    @Schema(description = "项目金额税率（百分数）", example = "13")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;

    @Schema(description = "项目税后金额", example = "1000.00000000")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netAmount;

    public String getContractAmountText() {
        return contractAmount == null ? null : contractAmount.toPlainString();
    }

    @JsonSerialize(using = PurchasePriceSerializer.class)
    public BigDecimal getEffectiveContractAmount() {
        return ProjectTaxMoney.effective(contractAmount, netAmount);
    }

    @Schema(description = "总成本", example = "65000.00")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal totalCostAmount;

    @Schema(description = "利润", example = "55000.00")
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal profitAmount;

    @Schema(description = "利润率", example = "0.4583")
    private BigDecimal profitRate;

    @Schema(description = "项目进度", example = "35.5000")
    private BigDecimal progressPercent;

    @Schema(description = "有效验收合格数量", example = "8.0000")
    private BigDecimal acceptedQualifiedQty;

    @Schema(description = "验收合格进度", example = "80.0000")
    private BigDecimal acceptanceProgressPercent;

    @Schema(description = "累计工时", example = "128.50")
    private BigDecimal totalWorkHours;

    @Schema(description = "开工日期")
    private LocalDate startDate;

    @Schema(description = "回厂日期")
    private LocalDate returnToFactoryDate;

    @Schema(description = "计划完工日期")
    private LocalDate planFinishDate;

    @Schema(description = "完工日期")
    private LocalDate finishDate;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "最新 AI 分析结果")
    private ProjectAiResultRespVO aiResult;

    @Schema(description = "备注", example = "首版项目档案")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
