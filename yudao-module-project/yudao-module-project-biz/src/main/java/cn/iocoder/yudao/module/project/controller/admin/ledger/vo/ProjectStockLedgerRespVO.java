package cn.iocoder.yudao.module.project.controller.admin.ledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Admin - project stock ledger Response VO")
@Data
public class ProjectStockLedgerRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    @Schema(description = "Stock ledger ID", example = "1024")
    private Long id;

    @Schema(description = "Material ID", example = "1001")
    private Long materialId;

    @Schema(description = "物料名称；不可见时为空")
    private String materialName;

    @Schema(description = "Project ID", example = "2001")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "Business type", example = "material_requisition")
    private String bizType;

    @Schema(description = "Business ID", example = "3001")
    private Long bizId;

    @Schema(description = "业务单号；优先流水已存单号，缺失时取可见关联单据")
    private String bizNo;

    @Schema(description = "关联业务真实描述；不可见时为空")
    private String bizDescription;

    @Schema(description = "Change quantity", example = "-2.0000")
    private BigDecimal changeQty;

    @Schema(description = "Quantity before change", example = "8.0000")
    private BigDecimal beforeQty;

    @Schema(description = "Quantity after change", example = "6.0000")
    private BigDecimal afterQty;

    @Schema(description = "变动前可用库存；历史未记录时为空")
    private BigDecimal beforeAvailableQty;

    @Schema(description = "变动后可用库存；历史未记录时为空")
    private BigDecimal afterAvailableQty;

    /** 原数量快照口径：material=物料总量，warehouse=分仓。 */
    private String quantityScope;
    private String warehouseCode;
    private String warehouseName;
    private BigDecimal totalBeforeQty;
    private BigDecimal totalAfterQty;
    private BigDecimal totalBeforeAvailableQty;
    private BigDecimal totalAfterAvailableQty;
    /** 无指定仓库操作的逐仓变动快照JSON。 */
    private String scopeChanges;


    @Schema(description = "流水实际操作人编号；历史未记录时为空")
    private String creator;

    @Schema(description = "操作人名称")
    private String operatorName;

    @Schema(description = "Unit price", example = "5.00")
    private BigDecimal unitPrice;

    @Schema(description = "Amount", example = "10.00")
    private BigDecimal amount;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer.class)
    private BigDecimal taxRate;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer.class)
    private BigDecimal netUnitPrice;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = cn.iocoder.yudao.module.project.controller.admin.purchase.vo.PurchasePriceSerializer.class)
    private BigDecimal netAmount;

    @Schema(description = "Whether this ledger reverses another ledger", example = "true")
    private Boolean reverseFlag;

    @Schema(description = "Source stock ledger ID being reversed", example = "90")
    private Long reverseSourceId;

    @Schema(description = "Create time")
    private LocalDateTime createTime;

}
