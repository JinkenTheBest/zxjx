package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "Admin - project product inbound page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectProductInboundPageReqVO extends PageParam {

    @Schema(description = "Product inbound number", example = "RK-2026-001")
    private String inboundNo;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Delivery unit", example = "Workshop")
    private String deliveryUnit;

    @Schema(description = "Status", example = "draft")
    private String status;

}
