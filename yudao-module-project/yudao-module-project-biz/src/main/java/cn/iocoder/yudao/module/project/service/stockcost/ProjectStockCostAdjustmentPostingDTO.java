package cn.iocoder.yudao.module.project.service.stockcost;

import lombok.*;

/** 内部已授权流程命令；价格、数量及原因一律取持久化申请。 */
public final class ProjectStockCostAdjustmentPostingDTO {
    private ProjectStockCostAdjustmentPostingDTO() {}
    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Command {
        private Long adjustmentId;
        private Integer checkRound;
        private Integer checkedPriceVersion;
        private String processInstanceId;
        private Long operatorUserId;
    }
    public enum Result { POSTED, REPLAYED, RECHECK_REQUIRED }
}
