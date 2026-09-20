package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目返修分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectReworkPageReqVO extends PageParam {

    @Schema(description = "返修单号", example = "FX-001")
    private String reworkNo;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "来源验收记录 ID", example = "200")
    private Long acceptanceId;

    @Schema(description = "返修状态", example = "pending_rectification")
    private String status;

    @Schema(description = "返修轮次", example = "1")
    private Integer roundNo;

}
