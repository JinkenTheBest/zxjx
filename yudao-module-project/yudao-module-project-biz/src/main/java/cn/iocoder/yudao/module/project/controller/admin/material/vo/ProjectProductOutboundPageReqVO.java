package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.Pattern;

@Schema(description = "Admin - project product outbound page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectProductOutboundPageReqVO extends PageParam {

    @Schema(description = "当前仓库ID，未传时沿原权限查询", example = "9007199254740993")
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "成品出库查询：仓库编号必须为正整数")
    @DecimalMax(value = "9223372036854775807", message = "成品出库查询：仓库编号超出有效范围")
    private String warehouseId;

    @Schema(description = "Product outbound number", example = "CK-2026-001")
    private String outboundNo;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Customer name")
    private String customerName;

    @Schema(description = "Status", example = "draft")
    private String status;

}
