package cn.iocoder.yudao.module.project.controller.admin.stockcost.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.util.*;
import java.io.IOException;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

/** 独立调整查询合同：精确ID/十进制/日期均为字符串，未发生字段显式null。 */
public final class ProjectStockCostAdjustmentRespVO {
    private ProjectStockCostAdjustmentRespVO() {}
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Summary {
        private String id;
        private String adjustmentNo;
        private String sourceDocumentId;
        private String sourceDocumentNo;
        private String sourceItemId;
        private String purchasePlanItemId;
        private String batchId;
        private String warehouseId;
        private String warehouseCode;
        private String warehouseName;
        private String materialId;
        private String materialCode;
        private String materialName;
        private String specModel;
        private String unit;
        private String inboundQty;
        private String originalUnitPrice;
        private String targetUnitPrice;
        private String taxRate;
        private String netTargetUnitPrice;
        private String effectiveTargetUnitPrice;
        private String reason;
        private String status;
        private String statusName;
        private String checkedUnitPrice;
        private String checkedGrossUnitPrice;
        private String checkedTaxRate;
        private String checkedNetUnitPrice;
        private String checkerUserId;
        private String checkerName;
        private String checkTime;
        private String applicantUserId;
        private String applicantName;
        private String submitTime;
        private String financeUserId;
        private String financeName;
        private String financeTime;
        private String decisionReason;
        private String processDefinitionKey;
        private String processInstanceId;
        private String beforeUnitPrice;
        private String beforeGrossUnitPrice;
        private String beforeTaxRate;
        private String beforeNetUnitPrice;
        private String beforeAmount;
        private String afterAmount;
        private String differenceAmount;
        private String remainingQty;
        private String beforeRemainingAmount;
        private String afterRemainingAmount;
        private String createTime;
        private Integer checkRound;
        private Integer checkedPriceVersion;
    }
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    @EqualsAndHashCode(callSuper=true)
    public static class Detail extends Summary {
        private String requestKey;
        private String currentUnitPrice;
        private String currentGrossUnitPrice;
        private String currentTaxRate;
        private String currentNetUnitPrice;
        private String currentRemainingQty;
        private Integer currentPriceVersion;
        private boolean canUpdate;
        private boolean canSubmit;
        private TaskInfo task;
        @JsonSerialize(using=BpmDetailSerializer.class)
        private cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO approvalDetail;
        @JsonSerialize(using=BpmDetailSerializer.class)
        private List<cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO.ActivityNode> nextApprovalNodes;
        private List<Voucher> vouchers;
        private List<Impact> impacts;
        private ImpactPreview impactPreview;
        private List<Log> logs;
    }
    /** 尚未入账的动态估算，不混入已入账影响事实。 */
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class ImpactPreview {
        private String beforeInventoryAmount;
        private String afterInventoryAmount;
        private String inventoryDifferenceAmount;
        private List<Impact> impacts;
    }
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Source {
        private String sourceDocumentId;
        private String sourceDocumentNo;
        private String sourceItemId;
        private String purchasePlanItemId;
        private String batchId;
        private String warehouseId;
        private String warehouseCode;
        private String warehouseName;
        private String materialId;
        private String materialCode;
        private String materialName;
        private String specModel;
        private String unit;
        private String inboundQty;
        private String originalUnitPrice;
        private String currentUnitPrice;
        private String currentGrossUnitPrice;
        private String currentTaxRate;
        private String currentNetUnitPrice;
        private String currentRemainingQty;
        private Integer currentPriceVersion;
    }
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Voucher {
        private String id;
        private String voucherNo;
        private String voucherType;
        private String sourceDocumentId;
        private String sourceDocumentNo;
        private String sourceItemId;
        private String batchId;
        private String quantity;
        private String unitPrice;
        private String amount;
        private String grossUnitPrice;
        private String taxRate;
        private String netUnitPrice;
        private String netAmount;
        private String operatorUserId;
        private String operatorName;
        private String operateTime;
    }
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Impact {
        private List<ImpactBatch> batches;
        private String batchDetailsError;
        private String id;
        private String requisitionId;
        private String requisitionNo;
        private String ownerType;
        private String projectId;
        private String projectName;
        private String costLedgerId;
        private String sourceType;
        private String sourceId;
        private String occurDate;
        private String consumedQty;
        private String beforeCalculationAmount;
        private String afterCalculationAmount;
        private String beforeAmount;
        private String afterAmount;
        private String differenceAmount;
        private String operatorUserId;
        private String operatorName;
        private String operateTime;
    }
    /** 同一领料单内按入库批次汇总；金额保留精确乘积，合计仍按整单一次舍入。 */
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class ImpactBatch {
        private String batchId;
        private String sourceDocumentNo;
        private String materialName;
        private String warehouseName;
        private String unit;
        private String consumedQty;
        private boolean adjusted;
        private String beforeUnitPrice;
        private String afterUnitPrice;
        private String beforeCalculationAmount;
        private String afterCalculationAmount;
        private String beforeAmount;
        private String afterAmount;
        private String differenceAmount;
    }
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class Log {
        private String id;
        private String actionType;
        private String actionName;
        private String reason;
        private String operatorUserId;
        private String operatorName;
        private String operateTime;
        private Map<String,Object> beforeSnapshot;
        private Map<String,Object> afterSnapshot;
    }
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class TaskInfo {
        private String taskId;
        private String taskName;
        private String taskDefinitionKey;
        private boolean canApprove;
        private boolean canReject;
    }
    @Data @JsonInclude(JsonInclude.Include.ALWAYS)
    public static class ActionResult {
        private String status;
        private String statusName;
    }
    /** 仅新对象嵌套BPM响应将Long转字符串；状态整数及原BPM毫秒时间协议不变。 */
    public static class BpmDetailSerializer extends JsonSerializer<Object> {
        @Override public void serialize(Object value,JsonGenerator generator,SerializerProvider provider)throws IOException {
            ObjectMapper mapper=((ObjectMapper)generator.getCodec()).copy();SimpleModule module=new SimpleModule();
            module.addSerializer(Long.class,ToStringSerializer.instance);module.addSerializer(Long.TYPE,ToStringSerializer.instance);mapper.registerModule(module);
            generator.writeTree(mapper.valueToTree(value));
        }
    }
}
