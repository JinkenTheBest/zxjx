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

    @Schema(description = "入库数量冲销本次申请与全部历史申请")
    private cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundReversalDetailRespVO inboundReversal;

    @Schema(description = "库存成本调整完整只读详情")
    private cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.Detail stockCostAdjustment;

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

    @Schema(description = "当前待办是否允许当前用户填写采购单价")
    private Boolean canPricePurchase = false;

}
