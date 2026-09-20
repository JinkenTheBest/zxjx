package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Admin - Project dashboard capacity statistics response")
@Data
@Accessors(chain = true)
public class ProjectDashboardCapacityRespVO {

    @Schema(description = "Process task count", example = "12")
    private Long taskCount;

    @Schema(description = "Finished process task count", example = "8")
    private Long finishedTaskCount;

    @Schema(description = "Normal work report count", example = "24")
    private Long reportCount;

    @Schema(description = "Normal work report hours", example = "128.5000")
    private BigDecimal workHours;

    @Schema(description = "Capacity statistics grouped by process")
    private List<ProcessCapacityRespVO> processList;

    @Schema(description = "Process capacity statistics item")
    @Data
    @Accessors(chain = true)
    public static class ProcessCapacityRespVO {

        @Schema(description = "Process code", example = "WELD")
        private String processCode;

        @Schema(description = "Process name", example = "Welding")
        private String processName;

        @Schema(description = "Process task count", example = "4")
        private Long taskCount;

        @Schema(description = "Finished process task count", example = "3")
        private Long finishedTaskCount;

        @Schema(description = "Normal work report count", example = "10")
        private Long reportCount;

        @Schema(description = "Normal work report hours", example = "48.5000")
        private BigDecimal workHours;

    }

}
