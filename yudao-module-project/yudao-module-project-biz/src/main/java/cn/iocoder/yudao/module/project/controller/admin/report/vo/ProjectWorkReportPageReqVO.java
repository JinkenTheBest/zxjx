package cn.iocoder.yudao.module.project.controller.admin.report.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "Admin - Project work report page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectWorkReportPageReqVO extends PageParam {

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Project process task ID", example = "2001")
    private Long processTaskId;

    @Schema(description = "Reporter user ID", example = "3001")
    private Long reportUserId;

    @Schema(description = "Reporter department ID", example = "4001")
    private Long reportDeptId;

    @Schema(description = "Report date begin")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate reportDateBegin;

    @Schema(description = "Report date end")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate reportDateEnd;

    @Schema(description = "Status", example = "normal")
    private String status;

}
