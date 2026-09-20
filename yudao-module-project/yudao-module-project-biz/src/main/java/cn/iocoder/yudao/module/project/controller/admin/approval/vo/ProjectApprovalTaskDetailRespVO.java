package cn.iocoder.yudao.module.project.controller.admin.approval.vo;

import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanPurchaseItemVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

@Schema(description = "Admin - Project approval task detail Response VO")
@Data
@Accessors(chain = true)
public class ProjectApprovalTaskDetailRespVO {

    @Schema(description = "Project application summary")
    private ProjectApprovalTaskRespVO application;

    @Schema(description = "Yudao BPM approval detail")
    private BpmApprovalDetailRespVO approvalDetail;

    @Schema(description = "Yudao BPM history tasks")
    private List<BpmTaskRespVO> historyTasks;

    @Schema(description = "Application version chain")
    private List<ProjectApprovalApplicationVersionRespVO> versionChain;

    @Schema(description = "Latest AI assistant analysis result")
    private ProjectAiResultRespVO aiResult;

    @Schema(description = "当前审批单据版本的领料明细")
    private List<ProjectMaterialRequisitionRespVO.Item> materialItems;

    @Schema(description = "当前计划审批的采购明细")
    private List<ProjectPlanPurchaseItemVO> purchaseItems;

}
