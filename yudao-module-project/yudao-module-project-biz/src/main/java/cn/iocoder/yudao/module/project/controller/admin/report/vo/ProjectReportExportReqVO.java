package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;
import org.springframework.format.annotation.DateTimeFormat;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "Admin - Project report export request")
@Data
@Accessors(chain = true)
public class ProjectReportExportReqVO {

    @Schema(description = "Report code", example = "expense")
    @NotBlank(message = "Report code cannot be blank")
    private String reportCode;

    @Schema(description = "Optional report cutoff date; used by monthly cutoff reports", example = "2026-07-25")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate asOfDate;

    @Schema(description = "Report filters")
    @Valid
    private List<ProjectReportQueryReqVO.FilterReqVO> filters;

    @Schema(description = "Report group fields")
    private List<String> groupBy;

    @Schema(description = "Report sorts")
    @Valid
    private List<ProjectReportQueryReqVO.SortReqVO> sorts;

    public ProjectReportQueryReqVO toQueryRequest() {
        return new ProjectReportQueryReqVO()
                .setReportCode(reportCode)
                .setFilters(filters)
                .setGroupBy(groupBy)
                .setSorts(sorts)
                .setAsOfDate(asOfDate);
    }

}
