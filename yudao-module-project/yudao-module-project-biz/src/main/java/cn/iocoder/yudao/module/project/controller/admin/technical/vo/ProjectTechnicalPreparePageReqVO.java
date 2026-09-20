package cn.iocoder.yudao.module.project.controller.admin.technical.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目技术准备分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectTechnicalPreparePageReqVO extends PageParam {

    @Schema(description = "技术准备单号", example = "JS-001")
    private String prepareNo;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "技术准备状态", example = "pending")
    private String status;

}
