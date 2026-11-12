package cn.iocoder.yudao.module.project.controller.admin.labor.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.*;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectRepairLaborPageReqVO extends PageParam {
    @NotNull(message = "维修普通工费查询失败：项目不能为空")
    @Positive(message = "维修普通工费查询失败：项目编号必须大于零")
    private Long projectId;
}
