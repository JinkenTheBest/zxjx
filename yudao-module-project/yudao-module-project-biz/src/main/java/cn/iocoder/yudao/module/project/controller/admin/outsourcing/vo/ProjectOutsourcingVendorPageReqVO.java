package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import javax.validation.constraints.Size;

@Schema(description = "Admin - project outsourcing vendor page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectOutsourcingVendorPageReqVO extends PageParam {

    @Size(max = 64)
    private String vendorCode;

    @Size(max = 200)
    private String name;

    @Size(max = 32)
    private String status;

}
