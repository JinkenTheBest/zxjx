package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;
import java.util.Map;

@Schema(description = "Admin - Project report query response")
@Data
@Accessors(chain = true)
public class ProjectReportQueryRespVO {

    @Schema(description = "Report code", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "project-rank")
    private String reportCode;

    @Schema(description = "Report name", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Project Rank")
    private String reportName;

    @Schema(description = "Configured visible columns")
    private List<ColumnRespVO> columns;

    @Schema(description = "Projected report rows")
    private List<Map<String, Object>> rows;

    @Schema(description = "Row count after filtering")
    private Long total;

    @Schema(description = "What this report answers")
    private String description;

    @Schema(description = "Business total label", example = "个项目")
    private String totalLabel;

    @Schema(description = "Report summary cards")
    private List<SummaryCardRespVO> summaryCards;

    @Schema(description = "Independent result sections by business granularity")
    private List<SectionRespVO> sections;

    @Schema(description = "Report query column")
    @Data
    @Accessors(chain = true)
    public static class ColumnRespVO {

        @Schema(description = "Field code", requiredMode = Schema.RequiredMode.REQUIRED, example = "project_code")
        private String fieldCode;

        @Schema(description = "Column title", requiredMode = Schema.RequiredMode.REQUIRED, example = "Project Code")
        private String title;

        @Schema(description = "Column width")
        private Integer width;

        @Schema(description = "Fixed column position")
        private String fixed;

        @Schema(description = "Alignment")
        private String align;

        @Schema(description = "Whether sortable")
        private Boolean sortable;

        @Schema(description = "Whether summary column")
        private Boolean summary;

    }

    @Schema(description = "Report summary card")
    @Data
    @Accessors(chain = true)
    public static class SummaryCardRespVO {

        private String title;
        private Object value;
        private String unit;

    }

    @Schema(description = "Report result section")
    @Data
    @Accessors(chain = true)
    public static class SectionRespVO {

        private String sectionCode;
        private String title;
        private List<ColumnRespVO> columns;
        private List<Map<String, Object>> rows;
        private Long total;
        private String totalUnit;

    }

}
