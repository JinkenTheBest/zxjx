package cn.iocoder.yudao.module.project.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 客户选择简表")
@Data
public class ProjectCustomerSimpleRespVO {
    private Long id;
    private String customerName;
}
