package cn.iocoder.yudao.module.project.controller.admin.freight.vo;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 运费提交；跨行精确校验由领域策略完成。 */
@Data
public class ProjectFreightCreateReqVO {
    private String requestId;
    private LocalDate occurDate;
    private String direction;
    private BigDecimal totalAmount;
    private List<String> attachmentUrls;
    private List<Allocation> allocations;
    @Data
    public static class Allocation {
        private Long projectId;
        private BigDecimal allocatedAmount;
        private BigDecimal taxRate;
    }
}

