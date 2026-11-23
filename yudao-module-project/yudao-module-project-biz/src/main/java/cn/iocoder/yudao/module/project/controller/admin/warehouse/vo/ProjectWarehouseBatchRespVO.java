package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** 仓库只读批次契约。编号与精确数值均显式使用字符串，避免浏览器舍入。 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class ProjectWarehouseBatchRespVO {
    private String batchId;
    private String warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private String materialId;
    private String materialCode;
    private String materialName;
    private String specModel;
    private String unit;
    private String sourceType;
    private String sourceTypeName;
    private String sourceId;
    private String sourceDocumentId;
    private String sourceDocumentNo;
    private String sourceBusinessDate;
    private String inboundTime;
    private String inboundQty;
    private String consumedQty;
    private String remainingQty;
    private String originalUnitPrice;
    private String originalTaxRate;
    private String originalNetUnitPrice;
    private String effectiveUnitPrice;
    private String effectiveGrossUnitPrice;
    private String effectiveTaxRate;
    private String effectiveNetUnitPrice;
    private String effectiveAdjustmentId;
    private String effectiveRemainingAmount;
    private Integer priceVersion;
    private String operatorUserId;
    private String operatorName;
    private String operateTime;

    @Data
    @EqualsAndHashCode(callSuper = true)
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Detail extends ProjectWarehouseBatchRespVO {
        private String currentStock;
        private String availableStock;
        private String stockLedgerId;
        private String purchasePlanItemId;
        private List<Consumption> consumptions;
        private List<PriceRevision> priceRevisions;
    }

    @Data
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Consumption {
        private String consumptionId;
        private String stockLedgerId;
        private String bizType;
        private String bizTypeName;
        private String bizId;
        private String bizItemId;
        private String sourceDocumentNo;
        private String outboundDate;
        private String outboundTime;
        private String qty;
        private String unitPrice;
        private String amount;
        private String taxRate;
        private String netUnitPrice;
        private String netAmount;
        private Integer priceVersion;
        private String operatorUserId;
        private String operatorName;
        private String operateTime;
        private Reversal reversal;
    }

    @Data
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Reversal {
        private String stockLedgerId;
        private String reverseSourceId;
        private String qty;
        private String unitPrice;
        private String amount;
        private String taxRate;
        private String netUnitPrice;
        private String netAmount;
        private String operatorUserId;
        private String operatorName;
        private String operateTime;
    }

    @Data
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class PriceRevision {
        private String revisionId;
        private Integer version;
        private String costAdjustmentId;
        private String beforeUnitPrice;
        private String afterUnitPrice;
        private String beforeGrossUnitPrice;
        private String beforeTaxRate;
        private String beforeNetUnitPrice;
        private String afterGrossUnitPrice;
        private String afterTaxRate;
        private String afterNetUnitPrice;
        private String reason;
        private String operatorUserId;
        private String operatorName;
        private String operateTime;
    }
}
