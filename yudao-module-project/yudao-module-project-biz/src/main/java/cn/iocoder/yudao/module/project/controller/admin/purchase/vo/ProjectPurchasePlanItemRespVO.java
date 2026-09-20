package cn.iocoder.yudao.module.project.controller.admin.purchase.vo;
import lombok.Data;
import java.math.BigDecimal;
@Data
public class ProjectPurchasePlanItemRespVO {
    private Long id;
    private Long planItemId;
    private Long projectId;
    private String projectName;
    private Long materialId;
    private String materialName;
    private String unit;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private BigDecimal receivedQty;
    private BigDecimal remainingQty;
}
