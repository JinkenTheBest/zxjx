package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - Project dashboard rework statistics response")
@Data
@Accessors(chain = true)
public class ProjectDashboardReworkRespVO {

    @Schema(description = "Project count with an initial acceptance", example = "12")
    private Long acceptedProjectCount;

    @Schema(description = "Project count with a rework record", example = "4")
    private Long reworkedProjectCount;

    @Schema(description = "Reworked project rate", example = "0.3333")
    private BigDecimal reworkRate;

    @Schema(description = "Initial acceptance record count", example = "18")
    private Long initialAcceptanceCount;

    @Schema(description = "Initial acceptance batch quantity", example = "320.0000")
    private BigDecimal initialBatchQty;

    @Schema(description = "Initial acceptance qualified quantity", example = "300.0000")
    private BigDecimal qualifiedQty;

    @Schema(description = "Initial acceptance unqualified quantity", example = "20.0000")
    private BigDecimal unqualifiedQty;

    @Schema(description = "Initial acceptance unqualified quantity rate", example = "0.0625")
    private BigDecimal unqualifiedQtyRate;

    @Schema(description = "Rework record count", example = "6")
    private Long reworkRecordCount;

    @Schema(description = "Active rework record count", example = "2")
    private Long activeReworkRecordCount;

    @Schema(description = "Completed rework record count", example = "4")
    private Long completedReworkCount;

    @Schema(description = "Maximum rework round number", example = "3")
    private Integer maxRoundNo;

    @Schema(description = "Total rework cost amount", example = "12800.00")
    private BigDecimal reworkCostAmount;

    @Schema(description = "Rework statistics grouped by project")
    private List<ProjectReworkRespVO> projectReworkList;

    @Schema(description = "Rework statistics grouped by status")
    private List<StatusRespVO> statusList;

    @Schema(description = "Project rework statistics item")
    @Data
    @Accessors(chain = true)
    public static class ProjectReworkRespVO {

        @Schema(description = "Project ID", example = "1024")
        private Long projectId;

        @Schema(description = "Project code", example = "PJ-2026-001")
        private String projectCode;

        @Schema(description = "Project name", example = "Hydraulic support overhaul")
        private String projectName;

        @Schema(description = "Initial acceptance record count", example = "2")
        private Long initialAcceptanceCount;

        @Schema(description = "Rework record count", example = "3")
        private Long reworkRecordCount;

        @Schema(description = "Maximum rework round number", example = "2")
        private Integer maxRoundNo;

        @Schema(description = "Initial acceptance unqualified quantity", example = "8.0000")
        private BigDecimal initialUnqualifiedQty;

        @Schema(description = "Rework cost amount", example = "3200.00")
        private BigDecimal reworkCostAmount;

        @Schema(description = "Latest rework status", example = "pending_recheck")
        private String latestStatus;

    }

    @Schema(description = "Rework status statistics item")
    @Data
    @Accessors(chain = true)
    public static class StatusRespVO {

        @Schema(description = "Rework status", example = "rectifying")
        private String status;

        @Schema(description = "Rework record count", example = "3")
        private Long reworkRecordCount;

        @Schema(description = "Rework cost amount", example = "3200.00")
        private BigDecimal reworkCostAmount;

    }

}
