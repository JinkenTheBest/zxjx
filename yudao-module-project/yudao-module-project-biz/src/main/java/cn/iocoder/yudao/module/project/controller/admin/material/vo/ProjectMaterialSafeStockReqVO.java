package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import java.math.BigDecimal;

@Schema(description = "项目物料安全库存设置请求")
@Data
public class ProjectMaterialSafeStockReqVO {

    @NotNull(message = "安全库存设置失败：请选择物料")
    @Positive(message = "安全库存设置失败：物料编号无效")
    private Long id;

    @Schema(description = "安全库存（非负整数）", example = "10")
    @NotNull(message = "安全库存设置失败：请输入安全库存")
    @DecimalMin(value = "0", message = "安全库存设置失败：安全库存不能为负数")
    @Digits(integer = 14, fraction = 0, message = "安全库存设置失败：请输入最多14位的非负整数")
    private BigDecimal safeStock;
}
