package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - project product outbound create/update Request VO")
@Data
public class ProjectProductOutboundSaveReqVO {

    @Schema(description = "Product outbound ID", example = "1024")
    private Long id;

    @Schema(description = "Product outbound number", requiredMode = Schema.RequiredMode.REQUIRED, example = "CK-2026-001")
    @NotEmpty(message = "Product outbound number cannot be empty")
    private String outboundNo;

    @Schema(description = "Project ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull(message = "Project cannot be empty")
    private Long projectId;

    @Schema(description = "Customer name")
    private String customerName;

    @Schema(description = "Outbound date", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "Outbound date cannot be empty")
    private LocalDate outboundDate;

    @Schema(description = "Vehicle number")
    private String vehicleNo;

    @Schema(description = "Warehouse code", example = "A01")
    private String warehouseCode;

    @Schema(description = "Warehouse name", example = "成品仓")
    private String warehouseName;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

    @Schema(description = "Remark")
    private String remark;

    @Schema(description = "Outbound items", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "Outbound items cannot be empty")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "Item ID", example = "1024")
        private Long id;

        @Schema(description = "Material ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
        @NotNull(message = "Material cannot be empty")
        private Long materialId;

        @Schema(description = "Product name", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty(message = "Product name cannot be empty")
        private String productName;

        @Schema(description = "Spec model")
        private String specModel;

        @Schema(description = "Unit")
        private String unit;

        @Schema(description = "Quantity", requiredMode = Schema.RequiredMode.REQUIRED, example = "2.0000")
        @NotNull(message = "Quantity cannot be empty")
        private BigDecimal qty;

        @Schema(description = "Unit price", example = "5.00")
        private BigDecimal unitPrice;

        @Schema(description = "Remark")
        private String remark;

    }

}
