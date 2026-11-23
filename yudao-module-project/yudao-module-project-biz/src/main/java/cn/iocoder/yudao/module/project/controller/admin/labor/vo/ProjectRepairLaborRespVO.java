package cn.iocoder.yudao.module.project.controller.admin.labor.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class ProjectRepairLaborRespVO {
    private Long id;
    private Long projectId;
    private Long ownerDeptId;
    private String ownerDeptName;
    private Long ownerUserId;
    private String ownerUserName;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal amount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netAmount;
    private LocalDate feeDate;
    private Long operatorUserId;
    private String operatorName;
    private LocalDateTime createTime;
}
