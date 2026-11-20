package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 外协对账所需的授权订单摘要和收货明细。 */
@Data
public class ProjectOutsourcingReconciliationContextDTO {

    private Order order;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> receipts;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Order implements ProjectNamedResponse {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String orderNo;
        @JsonSerialize(using = ToStringSerializer.class)
        private Long projectId;
        private String projectName;
        private String status;
        private String vendorNameSnapshot;
        private String productNameSnapshot;
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal productQtySnapshot;
        private String productUnitSnapshot;
        private LocalDate plannedStartDate;
        private LocalDate plannedEndDate;
    }
}
