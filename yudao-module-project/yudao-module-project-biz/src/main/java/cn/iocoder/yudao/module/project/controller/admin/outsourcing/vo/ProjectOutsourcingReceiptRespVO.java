package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Admin - project outsourcing receipt Response VO")
@Data
public class ProjectOutsourcingReceiptRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {
    @Schema(description = "是否为新虚拟维修单；历史单只读")
    private Boolean virtualFlow;


    private Long id;
    private String receiptNo;
    private Long orderId;
    private Long projectId;
    private String productNameSnapshot;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal productQtySnapshot;
    private String productUnitSnapshot;

    @Schema(description = "项目名称")
    private String projectName;
    private String orderNo;
    private Long planApprovalId;
    private String planApprovalNo;
    private Long vendorId;
    private String vendorCodeSnapshot;
    private String vendorNameSnapshot;
    private String orderType;
    private String currency;
    private String status;
    private String requestId;
    private Long confirmedBy;
    private String confirmedByName;
    private LocalDateTime confirmedAt;
    private String confirmReason;
    private String reverseRequestId;
    private Long reversedBy;
    private String reversedByName;
    private LocalDateTime reversedAt;
    private String reverseReason;
    private String remark;
    private List<Item> items;
    private List<ConsumptionMapping> consumptionMappings;
    private List<OutputCostAllocation> outputCostAllocations;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    @Data
    public static class Item {
        private Long id;
        private Long receiptId;
        private Long orderItemId;
        private String itemType;
        private Long materialId;
        private String materialCodeSnapshot;
        private String materialNameSnapshot;
        private String specModelSnapshot;
        private String unitSnapshot;
        private BigDecimal quantity;
        private String sourceWarehouseCode;
        private String sourceWarehouseName;
        private String targetWarehouseCode;
        private String targetWarehouseName;
        private Long sourceStockLedgerId;
        private Long targetStockLedgerId;
    }

    @Data
    public static class ConsumptionMapping {
        private Long id;
        private Long receiptId;
        private Long outputReceiptItemId;
        private Integer sortNo;
        private Long sourceIssueItemId;
        private Long sourceOrderItemId;
        private BigDecimal quantity;
    }

    @Data
    public static class OutputCostAllocation {
        private Long id;
        private Long outputReceiptItemId;
        private Long consumptionAllocationId;
        private BigDecimal allocatedInputQuantity;
        private BigDecimal allocatedInputCost;
        private BigDecimal outputQuantity;
        private BigDecimal serviceGrossAmount;
        private BigDecimal serviceNetAmount;
        private BigDecimal serviceTaxAmount;
        private BigDecimal outputUnitCost;
        private BigDecimal roundingRemainder;
    }

}
