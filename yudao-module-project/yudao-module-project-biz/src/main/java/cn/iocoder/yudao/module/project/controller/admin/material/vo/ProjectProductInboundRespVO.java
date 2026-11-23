package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - project product inbound Response VO")
@Data
public class ProjectProductInboundRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Product inbound ID", example = "1024")
    private Long id;

    @Schema(description = "Product inbound number", example = "RK-2026-001")
    private String inboundNo;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "Delivery unit", example = "Workshop")
    private String deliveryUnit;

    @Schema(description = "Inbound date")
    private LocalDate inboundDate;

    @Schema(description = "Warehouse code", example = "A01")
    private String warehouseCode;

    @Schema(description = "Warehouse name", example = "成品仓")
    private String warehouseName;

    @Schema(description = "Status", example = "draft")
    private String status;

    @Schema(description = "批次记录状态：NOT_CONFIRMED未确认、NO_BATCH_RECORD暂无批次记录、RECORDED已记录")
    private String batchStatus;

    @Schema(description = "确认人 ID")
    private Long confirmUserId;

    @Schema(description = "确认人姓名")
    private String confirmUserName;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

    @Schema(description = "Remark")
    private String remark;

    @Schema(description = "Inbound items")
    private List<Item> items;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

    @Data
    public static class Item {

        @Schema(description = "Item ID", example = "1024")
        private Long id;

        @Schema(description = "Product inbound ID", example = "2001")
        private Long inboundId;

        @Schema(description = "Acceptance record ID", example = "3001")
        private Long acceptanceRecordId;

        @Schema(description = "验收单号")
        private String acceptanceNo;

        @Schema(description = "Material ID", example = "3001")
        private Long materialId;

        private Long warehouseId;

        private String warehouseCode;

        private String warehouseName;

        @Schema(description = "物料名称")
        private String materialName;

        @Schema(description = "Product name")
        private String productName;

        @Schema(description = "Spec model")
        private String specModel;

        @Schema(description = "本行实际入库批次编号，字符串防止精度丢失")
        private String batchId;

        @Schema(description = "入库批次确认时规格快照")
        private String batchSpecModel;

        @Schema(description = "批次原始单价，完整精度字符串")
        private String originalUnitPrice;

        @Schema(description = "批次当前有效单价，完整精度字符串")
        private String effectiveUnitPrice;

        @Schema(description = "批次当前价格版本")
        private Integer priceVersion;

        @Schema(description = "Unit")
        private String unit;

        @Schema(description = "Quantity", example = "2.0000")
        private BigDecimal qty;

        @Schema(description = "Unit price", example = "5.00")
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal unitPrice;

        @Schema(description = "Amount", example = "10.00")
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal amount;

        @Schema(description = "税率，百分数")
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal taxRate;

        @Schema(description = "税后单价")
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal netUnitPrice;

        @Schema(description = "税后明细金额")
        @JsonSerialize(using = PurchasePriceSerializer.class)
        private BigDecimal netAmount;

        @Schema(description = "Remark")
        private String remark;

    }

}
