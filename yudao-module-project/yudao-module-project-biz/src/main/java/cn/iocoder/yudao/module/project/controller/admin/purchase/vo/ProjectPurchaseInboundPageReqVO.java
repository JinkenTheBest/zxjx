package cn.iocoder.yudao.module.project.controller.admin.purchase.vo;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectPurchaseInboundPageReqVO extends PageParam {
    private String inboundNo;
    private Long projectId;
    private Long planApprovalId;
    private String status;
}
