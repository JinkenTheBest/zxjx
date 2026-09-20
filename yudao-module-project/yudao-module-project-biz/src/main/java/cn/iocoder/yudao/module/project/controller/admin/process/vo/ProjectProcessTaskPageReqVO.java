package cn.iocoder.yudao.module.project.controller.admin.process.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessTaskCategoryEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "Admin/Mobile - Project process task page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectProcessTaskPageReqVO extends PageParam {

    @Schema(description = "Project ID", example = "1001")
    private Long projectId;

    @Schema(description = "Process status", example = "in_progress")
    private String status;

    @Schema(description = "Mobile task category", example = "unfinished")
    @InEnum(value = ProjectProcessTaskCategoryEnum.class, message = "工序分类必须是 {value}")
    private String category;

    @Schema(description = "Process code", example = "disassemble")
    private String processCode;

    @Schema(description = "Process name", example = "Disassemble")
    private String processName;

}
