package cn.iocoder.yudao.module.project.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.groups.Default;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

@Schema(description = "管理后台 - 项目档案新增/修改 Request VO")
@Data
public class ProjectBaseSaveReqVO {

    public interface Create extends Default {
    }

    @Schema(description = "项目 ID", example = "1024")
    private Long id;

    @Schema(description = "项目编号，不传则自动生成 UUID", example = "PJ-2026-001")
    private String projectCode;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "液压支架维修项目")
    @NotEmpty(message = "项目名称不能为空")
    private String projectName;

    @Schema(description = "项目类型：维修/制作。新建时填写，编辑时可省略", example = "REPAIR", allowableValues = {"REPAIR", "PROCESS"})
    private String projectType;

    @Schema(description = "客户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "项目客户关联失败：必须选择客户")
    private Long customerId;

    @Schema(description = "产品名称", example = "液压支架")
    private String productName;

    @Schema(description = "规格型号", example = "ZY6800")
    private String specModel;

    @Schema(description = "产品数量，新建必填，编辑时可省略", example = "10.0000")
    @NotNull(message = "产品数量不能为空", groups = Create.class)
    @DecimalMin(value = "0", inclusive = false, message = "产品数量必须大于 0")
    @DecimalMax(value = "99999999999999", message = "产品数量不能超过 99,999,999,999,999")
    @Digits(integer = 14, fraction = 4, message = "产品数量最多保留 4 位小数")
    private BigDecimal productQty;

    @Schema(description = "产品单位", example = "台")
    private String productUnit;

    @Schema(description = "项目负责人用户 ID", example = "1001")
    private Long ownerUserId;

    @Schema(description = "所属部门 ID", example = "2001")
    private Long ownerDeptId;

    @Schema(description = "项目状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "opened")
    @NotEmpty(message = "项目状态不能为空")
    private String status;

    @Schema(description = "合同金额，可留空，非负且最多两位小数", example = "120000.00")
    @DecimalMin(value = "0", message = "合同金额不能小于 0")
    @Digits(integer = 16, fraction = 2, message = "合同金额最多 16 位整数且 2 位小数")
    private BigDecimal contractAmount;

    @Schema(description = "项目金额税率（百分数）", example = "13")
    private BigDecimal taxRate;

    @Schema(description = "已收金额", example = "30000.00")
    private BigDecimal receivedAmount;

    @Schema(description = "总成本", example = "65000.00")
    private BigDecimal totalCostAmount;

    @Schema(description = "利润", example = "55000.00")
    private BigDecimal profitAmount;

    @Schema(description = "利润率", example = "0.4583")
    private BigDecimal profitRate;

    @Schema(description = "项目进度", example = "35.5000")
    private BigDecimal progressPercent;

    @Schema(description = "开工日期")
    private LocalDate startDate;

    @Schema(description = "回厂日期（选填）")
    private LocalDate returnToFactoryDate;

    @Schema(description = "计划完工日期")
    private LocalDate planFinishDate;

    @Schema(description = "完工日期")
    private LocalDate finishDate;

    @Schema(description = "扩展字段")
    private Map<String, Object> customData;

    @Schema(description = "备注", example = "首版项目档案")
    private String remark;

}
