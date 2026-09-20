package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;
import java.util.Map;

@Schema(description = "Admin - project material requisition change Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectMaterialRequisitionChangeReqVO extends ProjectMaterialRequisitionSaveReqVO {

    @Schema(description = "Start-user selected approvers")
    private Map<String, List<Long>> startUserSelectAssignees;

}
