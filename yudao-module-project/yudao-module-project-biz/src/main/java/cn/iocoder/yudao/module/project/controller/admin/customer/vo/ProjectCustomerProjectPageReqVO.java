package cn.iocoder.yudao.module.project.controller.admin.customer.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectCustomerProjectPageReqVO extends PageParam {
    @NotNull(message = "客户项目查询失败：客户编号不能为空")
    @Positive(message = "客户项目查询失败：客户编号必须大于零")
    private Long customerId;
}
