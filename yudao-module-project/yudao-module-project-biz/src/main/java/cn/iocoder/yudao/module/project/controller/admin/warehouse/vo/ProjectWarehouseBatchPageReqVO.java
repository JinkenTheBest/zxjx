package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - 本仓物料批次分页 Request VO")
@Data
public class ProjectWarehouseBatchPageReqVO {

    @Schema(description = "仓库编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private String warehouseId;

    @Schema(description = "物料编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private String materialId;

    @NotNull(message = "仓库批次查询失败：请提供页码")
    @Min(value = 1, message = "仓库批次查询失败：页码必须大于零")
    private Integer pageNo = 1;

    @NotNull(message = "仓库批次查询失败：请提供每页条数")
    @Min(value = 1, message = "仓库批次查询失败：每页条数须为1至200")
    @Max(value = 200, message = "仓库批次查询失败：每页条数须为1至200")
    private Integer pageSize = 10;
}
