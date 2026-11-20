package cn.iocoder.yudao.module.project.controller.admin.warehouse.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;

@Schema(description = "管理后台 - 所选仓库物料库存 Response VO")
@Data
public class ProjectWarehouseStockRespVO {
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private Long materialId;
    private String materialCode;
    private String materialName;
    private String specModel;
    private String unit;
    private BigDecimal currentStock;
    private BigDecimal availableStock;
    @Schema(description = "物料通用安全库存", example = "10.0000")
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal safeStock;
}
