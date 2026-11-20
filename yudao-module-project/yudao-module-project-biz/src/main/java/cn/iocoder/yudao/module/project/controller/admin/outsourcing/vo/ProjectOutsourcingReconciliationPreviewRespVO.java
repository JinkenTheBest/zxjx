package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "已保存外协对账草稿的费用预览，未入账，正式确认时重新计算")
@Data
public class ProjectOutsourcingReconciliationPreviewRespVO {
    private Long reconciliationId;
    private BigDecimal serviceGrossAmount;
    private BigDecimal serviceNetAmount;
    private BigDecimal serviceTaxAmount;
    private BigDecimal companyLossCost;
    private BigDecimal vendorLossDeduction;
    private BigDecimal adjustmentAmount;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal payableAmount;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal finalPayableAmount;
    private List<ProjectOutsourcingReconciliationRespVO.Charge> charges;
}
