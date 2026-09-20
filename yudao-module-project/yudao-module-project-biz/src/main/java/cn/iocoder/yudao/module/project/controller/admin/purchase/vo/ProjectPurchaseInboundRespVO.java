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
    private Long planApprovalId;
    private String planNo;
    private LocalDate inboundDate;
    private BigDecimal totalQty;
    private String status;
    private Long confirmUserId;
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
    private String materialName;
    private String unit;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private BigDecimal amount;
    }
}
