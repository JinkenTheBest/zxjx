package cn.iocoder.yudao.module.project.controller.admin.purchase.vo;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import java.util.List;
@Data
public class ProjectPurchaseInboundRespVO {
    private Long id;
    private String projectName;
    private LocalDateTime createTime;
    private String inboundNo;
    private Long projectId;
    private String ownerType;
    private Long planApprovalId;
    private String planNo;
    private LocalDate inboundDate;
    private BigDecimal totalQty;
    private String status;
    private String batchStatus;
    /** 是否核验了采购来源关联，仅采购入库详情返回。 */
    private Boolean purchaseSourceVerified;
    private Long confirmUserId;
    private String confirmUserName;
    private LocalDateTime confirmTime;
    private Long reverseUserId;
    private LocalDateTime reverseTime;
    private String reverseReason;
    private String remark;

    private List<Item> items;
    @Data
    public static class Item {
        private Long id;
    private Long inboundId;
    private Long planItemId;
    private Long materialId;

    private Long warehouseId;

    private String warehouseCode;

    private String warehouseName;
    private String materialName;
    private String unit;
    private BigDecimal qty;
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = PurchasePriceSerializer.class)
    private BigDecimal unitPrice;
    private BigDecimal amount;
    /** 当前物料档案规格，与采购选单回填同来源。 */
    private String specModel;
    private String batchId;
    /** 实际批次确认时保存的规格，不以当前档案覆盖。 */
    private String batchSpecModel;
    private String originalUnitPrice;
    private String effectiveUnitPrice;
    private Integer priceVersion;
    }
}
