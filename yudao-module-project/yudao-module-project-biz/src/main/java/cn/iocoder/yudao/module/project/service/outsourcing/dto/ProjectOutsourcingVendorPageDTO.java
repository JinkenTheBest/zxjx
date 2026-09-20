package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectOutsourcingVendorPageDTO extends PageParam {

    private String vendorCode;

    private String name;

    private String status;

}
