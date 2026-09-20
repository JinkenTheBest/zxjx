package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 项目验收申请处理 Request VO")
@Data
public class ProjectAcceptanceApplicationProcessReqVO {

    @NotNull(message = "验收申请不能为空")
    private Long id;

    @NotNull(message = "验收数量不能为空")
    @DecimalMin(value = "0.0001", message = "验收数量必须大于零")
    @Digits(integer = 14, fraction = 4, message = "验收数量最多 14 位整数和 4 位小数")
    private BigDecimal batchQty;

    @NotNull(message = "合格数量不能为空")
    @Digits(integer = 14, fraction = 4, message = "合格数量最多 14 位整数和 4 位小数")
    private BigDecimal qualifiedQty;

    @NotNull(message = "不合格数量不能为空")
    @Digits(integer = 14, fraction = 4, message = "不合格数量最多 14 位整数和 4 位小数")
    private BigDecimal unqualifiedQty;

    @Size(max = 1000, message = "问题描述不能超过 1000 个字符")
    private String problemDesc;

    @Size(max = 1000, message = "返修要求不能超过 1000 个字符")
    private String reworkRequirement;

    private Boolean fullRework;
    private List<String> attachmentUrls;
    private Map<String, Object> customData;

    @Size(max = 500, message = "备注不能超过 500 个字符")
    private String remark;

}
