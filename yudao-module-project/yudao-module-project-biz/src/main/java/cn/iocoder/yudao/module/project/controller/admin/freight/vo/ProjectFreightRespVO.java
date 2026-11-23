package cn.iocoder.yudao.module.project.controller.admin.freight.vo;
import lombok.Data;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
@Data
public class ProjectFreightRespVO {
    private Long id;
    private LocalDate occurDate;
    private String direction;
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal totalAmount;
    private String effectiveTotalAmount;
    private List<String> attachmentUrls;
    private Long operatorUserId;
    private String operatorName;
    private LocalDateTime createTime;
    private List<Allocation> allocations;
    @Data
    public static class Allocation {
        private Long id;
        private Long projectId;
        private String projectCode;
        private String projectName;
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal allocatedAmount;
        private String taxRate;
        @JsonInclude(JsonInclude.Include.ALWAYS)
        private String netAllocatedAmount;
        private String effectiveAllocatedAmount;
    }
}
