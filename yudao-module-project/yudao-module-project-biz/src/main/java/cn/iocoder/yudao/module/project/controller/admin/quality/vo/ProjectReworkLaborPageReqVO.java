package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectReworkLaborPageReqVO extends PageParam {
    @NotNull(message = "返工工费查询失败：返工编号不能为空")
    @Positive(message = "返工工费查询失败：返工编号必须大于零")
    private Long id;
}
