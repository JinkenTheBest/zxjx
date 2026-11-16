package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

@Schema(description = "管理后台 - 本仓库存分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectWarehouseStockPageReqVO extends PageParam {
    @NotNull(message = "仓库库存查询失败：请选择具体仓库")
    @Positive(message = "仓库库存查询失败：仓库编号必须大于零")
    private Long warehouseId;

    @Schema(description = "物料名称或编码关键词")
    @Size(max = 128, message = "仓库库存查询失败：物料搜索关键词不能超过128个字符")
    private String keyword;

    @Schema(description = "领料选料时按可实际耗用的批次与可用余额取较小值")
    private boolean requisition;
}
