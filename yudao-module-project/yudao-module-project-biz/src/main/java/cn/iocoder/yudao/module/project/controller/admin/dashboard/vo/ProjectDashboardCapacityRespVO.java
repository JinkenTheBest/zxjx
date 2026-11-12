package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 逐工序数量统计")
@Data
@Accessors(chain = true)
public class ProjectDashboardCapacityRespVO {
    private Long taskCount;
    private Long finishedTaskCount;
    private Long reportCount;
    @Deprecated
    @JsonIgnore
    private BigDecimal workHours;
    private List<ProcessCapacityRespVO> processList;

    @Schema(description = "单一工序任务的数量及状态统计")
    @Data
    @EqualsAndHashCode(callSuper = true)
    @Accessors(chain = true)
    public static class ProcessCapacityRespVO extends ProjectDashboardWorkHoursRespVO.TaskQuantityRespVO {
        private Long taskCount;
        private Long finishedTaskCount;
    }
}
