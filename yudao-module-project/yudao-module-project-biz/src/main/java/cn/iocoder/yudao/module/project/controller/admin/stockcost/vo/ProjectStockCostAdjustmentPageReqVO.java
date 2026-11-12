package cn.iocoder.yudao.module.project.controller.admin.stockcost.vo;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
@Data @EqualsAndHashCode(callSuper=true)
public class ProjectStockCostAdjustmentPageReqVO extends PageParam {
    private String adjustmentNo;
    private String sourceDocumentNo;
    private String warehouseId;
    private String batchId;
    private String materialName;
    private String status;
}
