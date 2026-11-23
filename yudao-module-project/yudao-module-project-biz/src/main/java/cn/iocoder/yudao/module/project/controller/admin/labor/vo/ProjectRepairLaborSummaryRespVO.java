package cn.iocoder.yudao.module.project.controller.admin.labor.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProjectRepairLaborSummaryRespVO {
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal totalAmount;
    private Boolean locked;
    private String lockReason;
}
