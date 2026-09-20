package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - Project dashboard work-hour statistics response")
@Data
@Accessors(chain = true)
public class ProjectDashboardWorkHoursRespVO {

    @Schema(description = "Total work hours", example = "128.5000")
    private BigDecimal totalWorkHours;

    @Schema(description = "Work report count", example = "32")
    private Long reportCount;

    @Schema(description = "Work hours grouped by project")
    private List<ProjectWorkHoursRespVO> projectWorkHoursList;

    @Schema(description = "Work hours grouped by department")
    private List<DeptWorkHoursRespVO> deptWorkHoursList;

    @Schema(description = "Work hours grouped by user")
    private List<UserWorkHoursRespVO> userWorkHoursList;

    @Schema(description = "Project work-hour statistics item")
    @Data
    @Accessors(chain = true)
    public static class ProjectWorkHoursRespVO {

        @Schema(description = "Project ID", example = "1024")
        private Long projectId;

        @Schema(description = "Project code", example = "PJ-2026-001")
        private String projectCode;

        @Schema(description = "Project name", example = "Hydraulic support overhaul")
        private String projectName;

        @Schema(description = "Work hours", example = "48.5000")
        private BigDecimal workHours;

        @Schema(description = "Work report count", example = "12")
        private Long reportCount;

    }

    @Schema(description = "Department work-hour statistics item")
    @Data
    @Accessors(chain = true)
    public static class DeptWorkHoursRespVO {

        @Schema(description = "Department ID", example = "10")
        private Long deptId;

        @Schema(description = "Work hours", example = "32.0000")
        private BigDecimal workHours;

        @Schema(description = "Work report count", example = "8")
        private Long reportCount;

    }

    @Schema(description = "User work-hour statistics item")
    @Data
    @Accessors(chain = true)
    public static class UserWorkHoursRespVO {

        @Schema(description = "User ID", example = "100")
        private Long userId;

        @Schema(description = "Work hours", example = "18.5000")
        private BigDecimal workHours;

        @Schema(description = "Work report count", example = "5")
        private Long reportCount;

    }

}
