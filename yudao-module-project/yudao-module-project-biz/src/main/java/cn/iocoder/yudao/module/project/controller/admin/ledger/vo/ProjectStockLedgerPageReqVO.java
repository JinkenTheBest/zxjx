package cn.iocoder.yudao.module.project.controller.admin.ledger.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

@Schema(description = "Admin - project stock ledger page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectStockLedgerPageReqVO extends PageParam {

    @Schema(description = "Ledger ID", example = "1001")
    private Long ledgerId;

    @Schema(description = "Material ID", example = "1001")
    private Long materialId;

    @Schema(description = "Project ID", example = "2001")
    private Long projectId;

    @Schema(description = "Business type", example = "material_requisition")
    private String bizType;

    @Schema(description = "Business ID", example = "3001")
    private Long bizId;

    @Schema(description = "Create time range")
    private LocalDateTime[] createTime;

}
