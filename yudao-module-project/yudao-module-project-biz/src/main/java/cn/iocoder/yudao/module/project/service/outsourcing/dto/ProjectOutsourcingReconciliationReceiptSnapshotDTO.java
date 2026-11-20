package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 对账可追溯的收货单和返回行事实。 */
@Data
public class ProjectOutsourcingReconciliationReceiptSnapshotDTO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private String receiptNo;
    private String status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime confirmedAt;
    private LocalDateTime reversedAt;
    private List<Item> items;

    @Data
    public static class Item {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        @JsonSerialize(using = ToStringSerializer.class)
        private Long orderItemId;
        private String itemType;
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal quantity;
        private String unitSnapshot;
    }
}
