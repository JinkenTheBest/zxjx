package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;
import org.springframework.format.annotation.DateTimeFormat;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "Admin - Project report query request")
@Data
@Accessors(chain = true)
public class ProjectReportQueryReqVO {

    @Schema(description = "Report code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project-rank")
    @NotBlank(message = "Report code cannot be blank")
    @Size(max = 64, message = "Report code cannot exceed 64 characters")
    private String reportCode;

    @Schema(description = "项目筛选，按项目汇总前过滤，仅用于费用分析和支出分类")
    @javax.validation.constraints.Positive(message = "报表项目筛选：请选择有效项目")
    private Long projectId;

    @Schema(description = "Report filters")
    @Valid
    private List<FilterReqVO> filters;

    @Schema(description = "Report group fields")
    private List<String> groupBy;

    @Schema(description = "Report sorts")
    @Valid
    private List<SortReqVO> sorts;

    @Schema(description = "Optional report cutoff date", example = "2026-07-25")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate asOfDate;

    @Schema(description = "开始月份（含），与结束月份同时填写", example = "2026-10")
    private String startMonth;

    @Schema(description = "结束月份（含）", example = "2026-11")
    private String endMonth;

    @Schema(description = "Whether to trigger AI analysis. Use /project/ai/analyze/report for now.")
    private Boolean aiAnalyze;

    @Schema(description = "Report filter")
    @Data
    @Accessors(chain = true)
    public static class FilterReqVO {

        @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "project_code")
        @NotBlank(message = "Filter field code cannot be blank")
        @Size(max = 64, message = "Filter field code cannot exceed 64 characters")
        private String fieldCode;

        @Schema(description = "Operator", requiredMode = Schema.RequiredMode.REQUIRED, example = "contains")
        @NotBlank(message = "Filter operator cannot be blank")
        @Size(max = 20, message = "Filter operator cannot exceed 20 characters")
        private String operator;

        @Schema(description = "Filter value")
        private Object value;

    }

    @Schema(description = "Report sort")
    @Data
    @Accessors(chain = true)
    public static class SortReqVO {

        @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "metric_value")
        @NotBlank(message = "Sort field code cannot be blank")
        @Size(max = 64, message = "Sort field code cannot exceed 64 characters")
        private String fieldCode;

        @Schema(description = "Sort order", requiredMode = Schema.RequiredMode.REQUIRED, example = "desc")
        @NotBlank(message = "Sort order cannot be blank")
        @Size(max = 10, message = "Sort order cannot exceed 10 characters")
        private String order;

    }

}
