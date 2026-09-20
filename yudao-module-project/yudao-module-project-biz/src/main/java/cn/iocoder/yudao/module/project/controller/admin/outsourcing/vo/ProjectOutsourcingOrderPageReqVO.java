package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

@Schema(description = "Admin - project outsourcing order page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectOutsourcingOrderPageReqVO extends PageParam {

    @Size(max = 64)
    private String orderNo;
    @Positive
    private Long projectId;
    @Positive
    private Long planApprovalId;
    @Positive
    private Long vendorId;
    @Size(max = 32)
    private String orderType;
    @Size(max = 32)
    private String status;

}
