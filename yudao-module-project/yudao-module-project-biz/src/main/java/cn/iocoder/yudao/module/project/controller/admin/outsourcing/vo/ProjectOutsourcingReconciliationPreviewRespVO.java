package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "已保存外协对账草稿的费用预览，未入账，正式确认时重新计算")
@Data
public class ProjectOutsourcingReconciliationPreviewRespVO {
    private Long reconciliationId;
    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    private BigDecimal serviceGrossAmount;
    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    private BigDecimal serviceNetAmount;
    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    private BigDecimal serviceTaxAmount;
    private BigDecimal companyLossCost;
    private BigDecimal vendorLossDeduction;
    private BigDecimal adjustmentAmount;
    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    private BigDecimal payableAmount;
    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    private BigDecimal finalPayableAmount;
    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    private BigDecimal finalTaxRate;
    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    private BigDecimal finalNetPayableAmount;
    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    private BigDecimal effectivePayableAmount;
    private List<ProjectOutsourcingReconciliationRespVO.Charge> charges;
}
