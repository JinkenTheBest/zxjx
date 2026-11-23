package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;

@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(description = "管理后台 - 首次库存初始化确认结果，编号与十进制值保持精确字符串")
public class ProjectStockInitializationRespVO {
    private String initializationId;
    private String warehouseId;
    private String materialId;
    private String batchId;
    private String stockLedgerId;
    private String quantity;
    private String unitPrice;
    private String amount;
    private String taxRate;
    private String netUnitPrice;
    private String netAmount;
    private String operatorUserId;
    private LocalDateTime operateTime;
}
