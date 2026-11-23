package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class ProjectReworkLaborRespVO {
    private Long id;
    private Long reworkId;
    private Long projectId;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal costAmount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal originalCostAmount;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal taxRate;
    @JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal netCostAmount;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate feeDate;
    private String laborMonth;
    private String remark;
    private LocalDateTime createTime;
    private String creatorName;
}
