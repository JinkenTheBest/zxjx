package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import javax.validation.constraints.*;
import javax.validation.groups.Default;

@Schema(description = "管理后台 - 仓库新增/编辑请求")
@Data
public class ProjectWarehouseSaveReqVO {
    public interface Update extends Default {}

    @Schema(description = "仓库编号，编辑必填")
    @NotNull(message = "仓库编辑失败：仓库编号不能为空", groups = Update.class)
    @Positive(message = "仓库保存失败：仓库编号必须大于零")
    private Long id;

    @Schema(description = "仓库名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "仓库保存失败：仓库名称不能为空")
    @Size(max = 200, message = "仓库保存失败：仓库名称不能超过200个字符")
    private String name;
    /** 首次库存确认是否必须提供单价；原仓库保持必填。 */
    private Boolean initialPriceRequired;
}
