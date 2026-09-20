package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectOutsourcingOrderPageDTO extends PageParam {

    private String orderNo;

    private Long projectId;

    private Long planApprovalId;

    private Long vendorId;

    private String orderType;

    private String status;

}
