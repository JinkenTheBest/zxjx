package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 仓库档案响应")
@Data
public class ProjectWarehouseRespVO {
    private Long id;
    private String code;
    private String name;
    /** 首次库存确认是否必须提供单价；原仓库保持必填。 */
    private Boolean initialPriceRequired;
    private Integer status;
    private LocalDateTime createTime;
}
