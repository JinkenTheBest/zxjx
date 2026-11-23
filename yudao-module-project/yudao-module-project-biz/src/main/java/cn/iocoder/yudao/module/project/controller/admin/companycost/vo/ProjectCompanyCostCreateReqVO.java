package cn.iocoder.yudao.module.project.controller.admin.companycost.vo;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class ProjectCompanyCostCreateReqVO {
    private String requestId;
    private LocalDate occurDate;
    private String costType;
    private BigDecimal amount;
    private BigDecimal taxRate;
    private String purpose;
    private String remark;
}
