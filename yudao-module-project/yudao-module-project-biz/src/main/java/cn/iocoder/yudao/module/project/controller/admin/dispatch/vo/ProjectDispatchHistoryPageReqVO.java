package cn.iocoder.yudao.module.project.controller.admin.dispatch.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目派工历史分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectDispatchHistoryPageReqVO extends PageParam {

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "项目工序 ID", example = "200")
    private Long processTaskId;

    @Schema(description = "派工动作", example = "dispatch")
    private String actionType;

}
