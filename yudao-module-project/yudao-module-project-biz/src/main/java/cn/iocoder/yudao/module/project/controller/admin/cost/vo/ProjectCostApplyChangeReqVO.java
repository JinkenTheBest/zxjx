package cn.iocoder.yudao.module.project.controller.admin.cost.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;
import java.util.Map;

@Schema(description = "Admin - project cost application change Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectCostApplyChangeReqVO extends ProjectCostApplySaveReqVO {

    @Schema(description = "Start-user selected approvers")
    private Map<String, List<Long>> startUserSelectAssignees;

}
