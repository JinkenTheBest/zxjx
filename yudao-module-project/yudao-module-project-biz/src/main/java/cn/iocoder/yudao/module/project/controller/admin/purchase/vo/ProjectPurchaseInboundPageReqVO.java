package cn.iocoder.yudao.module.project.controller.admin.purchase.vo;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.Pattern;
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectPurchaseInboundPageReqVO extends PageParam {
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "采购入库查询：仓库编号必须为正整数")
    @DecimalMax(value = "9223372036854775807", message = "采购入库查询：仓库编号超出有效范围")
    private String warehouseId;
    private String inboundNo;
    private Long projectId;
    private Long planApprovalId;
    private String status;
}
