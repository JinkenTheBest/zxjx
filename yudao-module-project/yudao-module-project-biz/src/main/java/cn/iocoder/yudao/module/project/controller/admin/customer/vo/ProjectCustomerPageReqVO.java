package cn.iocoder.yudao.module.project.controller.admin.customer.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Schema(description = "管理后台 - 客户分页请求")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectCustomerPageReqVO extends PageParam {
    @Schema(description = "客户名称，模糊查询")
    private String customerName;
}
