package cn.iocoder.yudao.module.project.service.material;

import lombok.*;
import java.math.BigDecimal;
import java.util.List;

/** 由可信审批/出库入口提供来源与实际操作人；最终价格只能来自批次。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStockFifoReqDTO {
    private String bizType;
    private Long bizId;
    private String bizNo;
    /** 实际领用成本归属，0表示公司。 */
    private Long projectId;
    private Long operatorUserId;
    private List<Line> lines;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Line {
        private Long bizItemId;
        private Long warehouseId;
        private Long materialId;
        private BigDecimal qty;
    }
}
