package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationReceiptSnapshotDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Admin - project outsourcing reconciliation Response VO")
@Data
public class ProjectOutsourcingReconciliationRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {
    @Schema(description = "是否为新虚拟维修单；历史单只读")
    private Boolean virtualFlow;


    private Long id;
    private String reconciliationNo;
    private Long orderId;
    private String orderNo;
    private String vendorNameSnapshot;
    private Long projectId;
    private String productNameSnapshot;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal productQtySnapshot;
    private String productUnitSnapshot;

    @Schema(description = "项目名称")
    private String projectName;
    private String status;
    private Integer activeSlot;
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
    private String requestId;
    private Long confirmedBy;
    private String confirmedByName;
    private LocalDateTime confirmedAt;
    private String reverseRequestId;
    private Long reversedBy;
    private String reversedByName;
    private LocalDateTime reversedAt;
    private String reverseReason;
    private String remark;
    private List<Charge> charges;
    private List<Loss> losses;
    private List<CancelSnapshot> cancelSnapshots;
    private List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> receiptSnapshots;
    private String orderType;
    private List<InputQuantityFact> inputQuantityFacts;
    private List<LossAllocation> lossAllocations;
    private List<StockLedger> stockLedgers;
    private List<CostLedger> costLedgers;
    private List<OperationLog> operationLogs;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
    public BigDecimal getEffectivePayableAmount() {
        return ProjectTaxMoney.effective(
                finalPayableAmount == null ? payableAmount : finalPayableAmount, finalNetPayableAmount);
    }

    @Data
    public static class Charge {
        private Long id;
        private Long reconciliationId;
        private String chargeType;
        private Long orderItemId;
        private Long lossId;
        private String settlementBasis;
        private BigDecimal quantity;
        private BigDecimal taxIncludedUnitPrice;
        @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
        private BigDecimal taxRate;
        @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
        private BigDecimal grossAmount;
        @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
        private BigDecimal netAmount;
        @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
        private BigDecimal taxAmount;
        private String remark;
    }

    @Data
    public static class Loss {
        private Long id;
        private Long reconciliationId;
        private Long orderItemId;
        private BigDecimal quantity;
        private String responsibility;
        private String reason;
        private BigDecimal unitCost;
        private BigDecimal amount;
    }

    @Data
    public static class CancelSnapshot {
        private Long id;
        private Long reconciliationId;
        private Long orderItemId;
        private BigDecimal cancelledQuantityBefore;
        private BigDecimal cancelledQuantityDelta;
    }

    @Data
    public static class InputQuantityFact {
        private Long orderItemId;
        private BigDecimal netIssuedQuantity;
        private BigDecimal netConsumedQuantity;
        private BigDecimal netUnusedReturnQuantity;
        private BigDecimal netRepairedReturnQuantity;
        private BigDecimal companyLossQuantity;
        private BigDecimal vendorLossQuantity;
    }

    @Data
    public static class LossAllocation {
        private Long id;
        private Long lossId;
        private Long sourceIssueItemId;
        private Long sourceStockLedgerId;
        private BigDecimal quantity;
        private BigDecimal unitCost;
        private BigDecimal amount;
    }

    @Data
    public static class StockLedger {
        private Long id;
        private String direction;
        private BigDecimal changeQty;
        private BigDecimal unitPrice;
        private BigDecimal amount;
        private Long reverseSourceId;
    }

    @Data
    public static class CostLedger {
        private Long id;
        private String costType;
        @JsonSerialize(using = ProjectOutsourcingDecimalSerializer.class)
        private BigDecimal amount;
        private Boolean reverseFlag;
        private Long reverseSourceId;
    }

    @Data
    public static class OperationLog {
        private Long id;
        private String actionType;
        private String actionName;
        private String reason;
        private Long operatorUserId;
        private String operatorUserName;
        private LocalDateTime operateTime;
    }

}
