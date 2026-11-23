package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - project product outbound Response VO")
@Data
public class ProjectProductOutboundRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Product outbound ID", example = "1024")
    private Long id;

    @Schema(description = "Product outbound number", example = "CK-2026-001")
    private String outboundNo;

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "Customer name")
    private String customerName;

    @Schema(description = "Outbound date")
    private LocalDate outboundDate;

    @Schema(description = "Vehicle number")
    private String vehicleNo;

    @Schema(description = "Warehouse code", example = "A01")
    private String warehouseCode;

    @Schema(description = "Warehouse name", example = "成品仓")
    private String warehouseName;

    @Schema(description = "Total outbound quantity", example = "30.0000")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal totalQty;

    @Schema(description = "Status", example = "draft")
    private String status;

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

    @Schema(description = "Outbound items")
    private List<Item> items;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

    @Data
    public static class Item {

        @Schema(description = "Item ID", example = "1024")
        private Long id;

        @Schema(description = "Product outbound ID", example = "2001")
        private Long outboundId;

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

        @Schema(description = "Unit")
        private String unit;

        @Schema(description = "Quantity", example = "2.0000")
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal qty;

        @Schema(description = "Unit price", example = "5.00")
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal unitPrice;

        @Schema(description = "Amount", example = "10.00")
        @JsonSerialize(using = ToStringSerializer.class)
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
