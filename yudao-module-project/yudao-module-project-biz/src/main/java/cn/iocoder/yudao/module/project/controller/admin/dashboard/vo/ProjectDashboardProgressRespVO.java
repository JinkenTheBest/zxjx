package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Admin - Project dashboard progress chart response")
@Data
@Accessors(chain = true)
public class ProjectDashboardProgressRespVO {

    @Schema(description = "Project progress bucket distribution")
    private List<ProgressBucketRespVO> progressBuckets;

    @Schema(description = "Project status distribution")
    private List<StatusDistributionRespVO> statusDistribution;

    @Schema(description = "Project progress list sorted by progress descending")
    private List<ProjectProgressItemRespVO> projectProgressList;

    @Schema(description = "Project progress bucket")
    @Data
    @Accessors(chain = true)
    public static class ProgressBucketRespVO {

        @Schema(description = "Bucket label", example = "25-50")
        private String label;

        @Schema(description = "Project count", example = "8")
        private Long count;

    }

    @Schema(description = "Project status distribution item")
    @Data
    @Accessors(chain = true)
    public static class StatusDistributionRespVO {

        @Schema(description = "Project status", example = "in_progress")
        private String status;

        @Schema(description = "Project count", example = "12")
        private Long count;

    }

    @Schema(description = "Project progress list item")
    @Data
    @Accessors(chain = true)
    public static class ProjectProgressItemRespVO {

        @Schema(description = "Project ID", example = "1024")
        private Long projectId;

        @Schema(description = "Project code", example = "PJ-2026-001")
        private String projectCode;

        @Schema(description = "Project name", example = "Hydraulic support overhaul")
        private String projectName;

        @Schema(description = "Project status", example = "in_progress")
        private String status;

        @Schema(description = "Project progress percent", example = "35.5000")
        private BigDecimal progressPercent;

        @Schema(description = "Planned finish date")
        private LocalDate planFinishDate;

    }

}
