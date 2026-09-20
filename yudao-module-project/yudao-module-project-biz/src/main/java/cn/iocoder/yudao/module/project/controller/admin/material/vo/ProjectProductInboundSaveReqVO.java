package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "Admin - project product inbound create/update Request VO")
@Data
public class ProjectProductInboundSaveReqVO {

    @Schema(description = "Product inbound ID", example = "1024")
    private Long id;

    @Schema(description = "Product inbound number", requiredMode = Schema.RequiredMode.REQUIRED, example = "RK-2026-001")
    @NotEmpty(message = "Product inbound number cannot be empty")
    private String inboundNo;

    @Schema(description = "Project ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull(message = "Project cannot be empty")
    private Long projectId;

    @Schema(description = "Delivery unit", example = "Workshop")
    private String deliveryUnit;

    @Schema(description = "Inbound date", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "Inbound date cannot be empty")
    private LocalDate inboundDate;

    @Schema(description = "Warehouse code", example = "A01")
    private String warehouseCode;

    @Schema(description = "Warehouse name", example = "成品仓")
    private String warehouseName;

    @Schema(description = "Custom field data")
    private Map<String, Object> customData;

    @Schema(description = "Remark")
    private String remark;

    @Schema(description = "Inbound items", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "Inbound items cannot be empty")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "Item ID", example = "1024")
        private Long id;

        @Schema(description = "Acceptance record ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "2001")
        @NotNull(message = "验收批次不能为空")
        private Long acceptanceRecordId;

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
        @DecimalMin(value = "0", inclusive = false, message = "成品入库数量必须大于零")
        @Digits(integer = 14, fraction = 4, message = "成品入库数量最多 14 位整数和 4 位小数")
        private BigDecimal qty;

        @Schema(description = "Unit price", example = "5.00")
        private BigDecimal unitPrice;

        @Schema(description = "Remark")
        private String remark;

    }

}
