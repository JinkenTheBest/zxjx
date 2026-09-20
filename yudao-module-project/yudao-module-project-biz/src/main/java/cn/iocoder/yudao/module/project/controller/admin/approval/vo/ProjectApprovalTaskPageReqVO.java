package cn.iocoder.yudao.module.project.controller.admin.approval.vo;

import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskPageReqVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "Admin - Project approval task page Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectApprovalTaskPageReqVO extends BpmTaskPageReqVO {

    @Schema(description = "Application type: cost_apply/material_requisition/plan_approval", example = "cost_apply")
    private String applicationType;

}
