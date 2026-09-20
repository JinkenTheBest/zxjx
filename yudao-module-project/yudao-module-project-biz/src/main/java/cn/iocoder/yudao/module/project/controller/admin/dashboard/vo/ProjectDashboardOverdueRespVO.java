package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Admin - Project dashboard overdue project response")
@Data
@Accessors(chain = true)
public class ProjectDashboardOverdueRespVO {

    @Schema(description = "Overdue project count", example = "5")
    private Long overdueCount;

    @Schema(description = "Overdue project list sorted by planned finish date ascending")
    private List<OverdueProjectRespVO> overdueProjectList;

    @Schema(description = "Overdue project item")
    @Data
    @Accessors(chain = true)
    public static class OverdueProjectRespVO {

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

        @Schema(description = "Overdue days", example = "3")
        private Long overdueDays;

    }

}
