package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "Admin/Mobile - Project process handover page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectProcessHandoverPageReqVO extends PageParam {

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Review status", example = "pending")
    private String status;

}
