package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目验收分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectAcceptancePageReqVO extends PageParam {

    @Schema(description = "验收单号", example = "YS-001")
    private String acceptanceNo;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "工序任务 ID", example = "200")
    private Long processTaskId;

    @Schema(description = "验收状态", example = "qualified")
    private String status;

    @Schema(description = "验收结果", example = "qualified")
    private String result;

}
