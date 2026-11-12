package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.*;

@Schema(description = "管理后台 - 仓库启停请求")
@Data
public class ProjectWarehouseStatusReqVO {
    @NotNull(message = "仓库启停失败：仓库编号不能为空")
    @Positive(message = "仓库启停失败：仓库编号必须大于零")
    private Long id;

    @NotNull(message = "仓库启停失败：目标状态不能为空")
    @Min(value = 0, message = "仓库启停失败：目标状态必须为可用或停用")
    @Max(value = 1, message = "仓库启停失败：目标状态必须为可用或停用")
    @Digits(integer = 1, fraction = 0, message = "仓库启停失败：目标状态必须为整数0或1")
    private Number status;
}
