package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 仓库只读导航目录")
@Data
public class ProjectWarehouseNavigationRespVO {
    private Long id;
    private String code;
    private String name;
    private Integer status;
}
