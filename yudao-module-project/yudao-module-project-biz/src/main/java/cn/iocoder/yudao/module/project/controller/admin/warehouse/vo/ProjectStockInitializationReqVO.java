package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.*;
import java.math.BigDecimal;

@Data
@Schema(description = "管理后台 - 首次库存初始化确认")
public class ProjectStockInitializationReqVO {
    @NotNull(message = "库存初始化失败：请选择具体仓库")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "库存初始化失败：请选择具体仓库")
    @DecimalMax(value = "9223372036854775807", message = "库存初始化失败：请选择具体仓库")
    private String warehouseId;

    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "库存初始化失败：请选择具体物料")
    @DecimalMax(value = "9223372036854775807", message = "库存初始化失败：请选择具体物料")
    private String materialId;

    @Size(max = 200, message = "库存初始化失败：名称不能超过200个字符")
    private String materialName;
    @Size(max = 200, message = "库存初始化失败：规格不能超过200个字符")
    private String specModel;
    @Size(max = 32, message = "库存初始化失败：单位不能超过32个字符")
    private String unit;

    @NotNull(message = "库存初始化失败：初始数量不能为空")
    @DecimalMin(value = "0", message = "库存初始化失败：初始数量不能小于零")
    @DecimalMax(value = "99999999999999.9999", message = "库存初始化失败：初始数量最多14位整数和4位小数")
    @Digits(integer = 14, fraction = 4, message = "库存初始化失败：初始数量最多14位整数和4位小数")
    private BigDecimal quantity;

    @DecimalMin(value = "0", inclusive = false, message = "库存初始化失败：初始单价必须大于零")
    @DecimalMax(value = "9999999999999999.99999999", message = "库存初始化失败：初始单价最多16位整数和8位小数")
    @Digits(integer = 16, fraction = 8, message = "库存初始化失败：初始单价最多16位整数和8位小数")
    private BigDecimal unitPrice;
    private BigDecimal taxRate;

    @AssertTrue(message = "库存初始化失败：请填写名称，旧物料编号与名称不能同时提交")
    public boolean isMaterialIdentityValid() {
        return materialId != null && materialName == null
                || materialId == null && materialName != null && !materialName.trim().isEmpty();
    }
}
