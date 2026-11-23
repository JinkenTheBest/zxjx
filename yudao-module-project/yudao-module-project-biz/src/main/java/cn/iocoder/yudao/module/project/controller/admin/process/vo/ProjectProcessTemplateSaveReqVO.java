package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 工序模板新增/修改 Request VO")
@Data
public class ProjectProcessTemplateSaveReqVO {

    @Schema(description = "工序模板 ID", example = "1024")
    private Long id;

    @Schema(description = "工序模板编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "GX-MAIN")
    @NotEmpty(message = "工序模板编码不能为空")
    private String templateCode;

    @Schema(description = "工序模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "维修主流程")
    @NotEmpty(message = "工序模板名称不能为空")
    private String templateName;

    @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "启用状态不能为空")
    private Boolean enabled;

    @Schema(description = "备注", example = "默认维修流程")
    private String remark;

    @Valid
    @NotEmpty(message = "工序模板明细不能为空")
    private List<Item> items;

    @Schema(description = "管理后台 - 工序模板明细 Request VO")
    @Data
    public static class Item {

        @Schema(description = "工序编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "disassemble")
        @NotEmpty(message = "工序编码不能为空")
        private String processCode;

        @Schema(description = "工序名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "拆解")
        @NotEmpty(message = "工序名称不能为空")
        private String processName;

        @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull(message = "排序不能为空")
        private Integer sortNo;

        @Schema(description = "进度权重", requiredMode = Schema.RequiredMode.REQUIRED, example = "40.0000")
        @NotNull(message = "进度权重不能为空")
        @DecimalMin(value = "0.0000", message = "Process weight cannot be less than 0")
        @DecimalMax(value = "100.0000", message = "Process weight cannot be greater than 100")
        private BigDecimal weightPercent;

        /** 整道工序固定总费用，不是单价。 */
        private BigDecimal initialLaborAmount;
        private BigDecimal taxRate;
        private BigDecimal targetQty;
        @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        private java.time.LocalDate planStartDate;
        @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        private java.time.LocalDate planFinishDate;

        @Schema(description = "默认负责部门 ID", example = "200")
        private Long defaultOwnerDeptId;

        @Schema(description = "默认主负责人 ID", example = "300")
        private Long defaultOwnerUserId;

        @Schema(description = "备注", example = "首道工序")
        private String remark;

    }

}
