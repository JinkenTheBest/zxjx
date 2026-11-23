package cn.iocoder.yudao.module.project.service.stockcost;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 输入仅包含用户可编辑事实；数量、批次、轮次、阶段和实际操作人由服务端确定。 */
public final class ProjectStockCostAdjustmentCommandDTO {
    private ProjectStockCostAdjustmentCommandDTO() {}
    @Data public static class SaveDraft {
        private Long id;
        private String requestKey;
        private Long sourceDocumentId;
        private Long sourceItemId;
        private Long warehouseId;
        private BigDecimal targetUnitPrice;
        private BigDecimal taxRate;
        private String reason;
    }
    @Data public static class Submit {
        private Long adjustmentId;
        private Map<String,List<Long>> startUserSelectAssignees;
    }
    @Data public static class TaskAction {
        private Long adjustmentId;
        private String taskId;
        private String reason;
        private String signPicUrl;
        private List<String> attachments;
        private Map<String,List<Long>> nextAssignees;
    }
}
