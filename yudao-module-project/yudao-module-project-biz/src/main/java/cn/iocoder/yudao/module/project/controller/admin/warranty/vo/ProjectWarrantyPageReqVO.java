package cn.iocoder.yudao.module.project.controller.admin.warranty.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目质保分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectWarrantyPageReqVO extends PageParam {

    @Schema(description = "项目 ID", example = "100")
    private Long projectId;

    @Schema(description = "签收记录 ID", example = "200")
    private Long signoffId;

    @Schema(description = "质保状态", example = "ACTIVE")
    private String warrantyStatus;

    @Schema(description = "售后状态", example = "PROCESSING")
    private String afterSaleStatus;
}
