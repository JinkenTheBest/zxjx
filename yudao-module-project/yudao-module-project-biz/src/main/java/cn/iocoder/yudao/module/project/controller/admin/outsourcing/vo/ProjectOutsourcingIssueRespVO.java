package cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Admin - project outsourcing issue Response VO")
@Data
public class ProjectOutsourcingIssueRespVO implements cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse {
    @Schema(description = "是否为新虚拟维修单；历史单只读")
    private Boolean virtualFlow;


    private Long id;
    private String issueNo;
    private Long orderId;
    private String orderNo;
    private Long projectId;
    private String productNameSnapshot;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal productQtySnapshot;
    private String productUnitSnapshot;

    @Schema(description = "项目名称")
    private String projectName;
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
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    @Data
    public static class Item {
        private Long id;
        private Long issueId;
        private Long orderItemId;
        private Long materialId;
        private String materialCodeSnapshot;
        private String materialNameSnapshot;
        private String specModelSnapshot;
        private String unitSnapshot;
        private BigDecimal quantity;
        private BigDecimal inventoryUnitCost;
        private String sourceWarehouseCode;
        private String sourceWarehouseName;
        private String targetWarehouseCode;
        private String targetWarehouseName;
        private Long sourceStockLedgerId;
        private Long targetStockLedgerId;
        private BigDecimal plannedQuantity;
        private BigDecimal cancelledQuantity;
        private BigDecimal confirmedNetQuantity;
        private BigDecimal remainingIssueQuantity;

        public String getQuantityText() {
            return quantity == null ? null : quantity.toPlainString();
        }
    }

}
