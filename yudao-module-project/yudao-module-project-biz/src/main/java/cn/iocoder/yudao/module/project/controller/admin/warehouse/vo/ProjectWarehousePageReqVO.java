package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

@Schema(description = "管理后台 - 仓库分页请求")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectWarehousePageReqVO extends PageParam {
    @Schema(description = "仓库名称")
    private String name;

    @Schema(description = "可用状态：0可用，1停用")
    @Min(value = 0, message = "仓库查询失败：仓库状态不正确")
    @Max(value = 1, message = "仓库查询失败：仓库状态不正确")
    private Integer status;
}
