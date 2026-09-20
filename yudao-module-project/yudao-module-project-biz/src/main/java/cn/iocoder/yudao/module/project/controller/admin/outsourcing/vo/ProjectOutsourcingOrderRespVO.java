package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Admin - project outsourcing order Response VO")
@Data
public class ProjectOutsourcingOrderRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {

    private Long id;
    private String orderNo;
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;
    private Long planApprovalId;
    private String planApprovalNo;
    private Long vendorId;
    private String vendorCodeSnapshot;
    private String vendorNameSnapshot;
    private String orderType;
    private String currency;
    private LocalDate plannedStartDate;
    private LocalDate plannedEndDate;
    private String status;
    private Long releasedBy;
    private String releasedByName;
    private LocalDateTime releasedAt;
    private LocalDateTime reconciliationTime;
    private String cancelReason;
    private String remark;
    private List<Item> items;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    @Data
    public static class Item {
        private Long id;
        private Long orderId;
        private String itemRole;
        private Long returnOfItemId;
        private Long materialId;
        private String materialCodeSnapshot;
        private String materialNameSnapshot;
        private String specModelSnapshot;
        private String unitSnapshot;
        private BigDecimal plannedQuantity;
        private BigDecimal cancelledQuantity;
        private String settlementBasis;
        private BigDecimal settlementQuantity;
        private BigDecimal taxIncludedUnitPrice;
        private BigDecimal taxRate;
        private String remark;
    }

}
