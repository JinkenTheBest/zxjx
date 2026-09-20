package cn.iocoder.yudao.module.project.controller.admin.ledger.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "Admin - project cost ledger page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectCostLedgerPageReqVO extends PageParam {

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Source type", example = "cost_apply")
    private String sourceType;

    @Schema(description = "Source ID", example = "2001")
    private Long sourceId;

    @Schema(description = "Cost type", example = "transport")
    private String costType;

    @Schema(description = "Occurrence date range")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] occurDate;

}
