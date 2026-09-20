package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Admin - project outsourcing vendor Response VO")
@Data
public class ProjectOutsourcingVendorRespVO {

    private Long id;
    private String vendorCode;
    private String vendorName;
    private String status;
    private String contactName;
    private String contactPhone;
    private String taxNumber;
    private BigDecimal defaultTaxRate;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

}
