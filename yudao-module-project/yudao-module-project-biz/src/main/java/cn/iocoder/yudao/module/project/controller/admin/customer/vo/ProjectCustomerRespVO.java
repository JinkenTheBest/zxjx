package cn.iocoder.yudao.module.project.controller.admin.customer.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 客户基本资料响应")
@Data
public class ProjectCustomerRespVO {
    private Long id;
    private String customerName;
    private LocalDate customerDate;
    private LocalDateTime createTime;
    private Long projectCount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal totalCostAmount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal profitAmount;
}
