package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

@Schema(description = "Admin - Project dashboard status distribution response")
@Data
@Accessors(chain = true)
public class ProjectDashboardProjectStatusRespVO {

    @Schema(description = "Total project count", example = "128")
    private Long totalProjectCount;

    @Schema(description = "Project status distribution")
    private List<StatusDistributionRespVO> statusDistributionList;

    @Schema(description = "Project status distribution item")
    @Data
    @Accessors(chain = true)
    public static class StatusDistributionRespVO {

        @Schema(description = "Project status", example = "in_progress")
        private String status;

        @Schema(description = "Project count", example = "12")
        private Long count;

    }

}
