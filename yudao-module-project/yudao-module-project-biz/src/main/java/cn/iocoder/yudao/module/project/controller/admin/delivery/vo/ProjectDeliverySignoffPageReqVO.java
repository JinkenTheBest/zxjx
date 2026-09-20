package cn.iocoder.yudao.module.project.controller.admin.delivery.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 客户签收分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectDeliverySignoffPageReqVO extends PageParam {

    @Schema(description = "签收单号", example = "QS-001")
    private String signoffNo;

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "出库/送货单 ID", example = "200")
    private Long outboundId;

    @Schema(description = "签收状态", example = "signed")
    private String status;

}
