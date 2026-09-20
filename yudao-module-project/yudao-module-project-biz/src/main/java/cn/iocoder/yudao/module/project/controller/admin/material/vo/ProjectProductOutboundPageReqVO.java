package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "Admin - project product outbound page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectProductOutboundPageReqVO extends PageParam {

    @Schema(description = "Product outbound number", example = "CK-2026-001")
    private String outboundNo;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Customer name")
    private String customerName;

    @Schema(description = "Status", example = "draft")
    private String status;

}
