package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/** 已授权原领料单的只读出库事实；ID、精确十进制及ISO日期显式使用字符串。 */
@Data
@Schema(description = "领料出库只读结果")
public class ProjectMaterialRequisitionOutboundRespVO {
    private String requisitionId;
    private String requisitionNo;
    private String ownerType;
    private String projectId;
    private String projectName;
    private Summary summary;
    private List<Warehouse> warehouses = new ArrayList<>();

    @Data
    public static class Summary {
        @Schema(description = "NOT_POSTED未出库、POSTED已出库、LEGACY_NO_FIFO历史无批次")
        private String resultStatus;
        private String outboundTime;
        private String costDate;
        @Schema(description = "整张原单原耗用合计后两位金额")
        private String originalBookingAmount;
        @Schema(description = "整张原单持久化当前有效成本")
        private String effectiveAmount;
    }

    @Data
    public static class Warehouse {
        private String warehouseId;
        private String warehouseCode;
        private String warehouseName;
        private String originalAmount;
        private String effectiveAmount;
        private List<Item> items = new ArrayList<>();
    }

    @Data
    public static class Item {
        private String requisitionItemId;
        private String materialId;
        private String materialCode;
        private String materialName;
        private String specModel;
        private String unit;
        private String qty;
        private List<Allocation> allocations = new ArrayList<>();
    }

    @Data
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Allocation {
        private String batchId;
        private String stockLedgerId;
        private String qty;
        private String consumedUnitPrice;
        private String consumedAmount;
        private String taxRate;
        private String netUnitPrice;
        private String netAmount;
        private Integer consumedPriceVersion;
        private String effectiveUnitPrice;
        private String effectiveAmount;
        private Integer effectivePriceVersion;
        private String inboundTime;
        private String sourceType;
        @Schema(description = "真实来源入库单号；首次库存初始化为null")
        private String sourceDocumentNo;
        private List<PriceRevision> priceRevisions = new ArrayList<>();
    }

    /** 已保存的批次价格版本，不推算尚未保存的历史数量或调整金额。 */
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
