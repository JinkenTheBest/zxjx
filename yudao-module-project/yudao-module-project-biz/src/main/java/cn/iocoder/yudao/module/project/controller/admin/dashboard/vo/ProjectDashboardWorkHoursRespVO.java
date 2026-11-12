package cn.iocoder.yudao.module.project.controller.admin.dashboard.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 按历史项目、部门、人员分组的工序报工数量")
@Data
@Accessors(chain = true)
public class ProjectDashboardWorkHoursRespVO {
    /** 仅保留旧 Java 调用方编译兼容，不再输出或计算工时。 */
    @Deprecated
    @JsonIgnore
    private BigDecimal totalWorkHours;
    private Long reportCount;
    private List<ProjectWorkHoursRespVO> projectWorkHoursList;
    private List<DeptWorkHoursRespVO> deptWorkHoursList;
    private List<UserWorkHoursRespVO> userWorkHoursList;

    @Schema(description = "单一工序的数量事实；目标及进度不可跨工序求和")
    @Data
    @Accessors(chain = true)
    public static class TaskQuantityRespVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long projectId;
        private String projectCode;
        private String projectName;
        @JsonSerialize(using = ToStringSerializer.class)
        private Long processTaskId;
        private String processCode;
        private String processName;
        @Schema(description = "全工序目标数量，不是个人或部门目标")
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal targetQty;
        @Schema(description = "本组在该工序的有效报工贡献量")
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal groupReportedQty;
        @Schema(description = "全工序累计有效报工量")
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal taskReportedQty;
        @Schema(description = "全工序数量进度；报满不代表工序已完成")
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal taskProgressPercent;
        @Schema(description = "数量事实异常原因；异常数量保持空，不猜测补值")
        @JsonInclude(JsonInclude.Include.ALWAYS)
        private String quantityError;
        private Long reportCount;
        @Deprecated
        @JsonIgnore
        private BigDecimal workHours;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Accessors(chain = true)
    public static class ProjectWorkHoursRespVO extends TaskQuantityRespVO {
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Accessors(chain = true)
    public static class DeptWorkHoursRespVO extends TaskQuantityRespVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long deptId;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Accessors(chain = true)
    public static class UserWorkHoursRespVO extends TaskQuantityRespVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long userId;
    }
}
