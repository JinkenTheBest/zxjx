package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingVendorSaveDTO {

    private Long id;

    private String vendorCode;

    private String name;

    private String contactName;

    private String contactPhone;

    private String taxNumber;

    private BigDecimal defaultTaxRate;

    private String remark;

}
