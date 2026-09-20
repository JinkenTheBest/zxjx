package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectOutsourcingReceiptPageDTO extends PageParam {

    private String receiptNo;

    private Long orderId;

    private Long projectId;

    private String status;

}
