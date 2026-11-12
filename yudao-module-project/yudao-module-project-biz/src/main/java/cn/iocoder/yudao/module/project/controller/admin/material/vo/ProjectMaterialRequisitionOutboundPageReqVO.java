package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "本仓领料出库只读分页")
public class ProjectMaterialRequisitionOutboundPageReqVO extends PageParam {
    @NotNull(message = "领料出库查询失败：请选择仓库")
    @Positive(message = "领料出库查询失败：仓库编号必须大于零")
    private Long warehouseId;
    private String requisitionNo;
}
