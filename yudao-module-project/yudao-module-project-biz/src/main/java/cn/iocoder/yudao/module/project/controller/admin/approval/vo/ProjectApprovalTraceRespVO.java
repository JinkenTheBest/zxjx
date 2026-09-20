package cn.iocoder.yudao.module.project.controller.admin.approval.vo;

import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 业务审批轨迹 Response VO")
@Data
public class ProjectApprovalTraceRespVO {

    @Schema(description = "是否已发起流程", requiredMode = Schema.RequiredMode.REQUIRED)
    private boolean started;

    @Schema(description = "审批来源业务类型", requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"cost-apply", "material-requisition", "plan-approval"})
    private String sourceType;

    @Schema(description = "审批来源单号")
    private String sourceNo;

    @Schema(description = "流程实例状态，未发起时为空")
    private Integer status;

    @Schema(description = "流程活动节点，未发起时为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<BpmApprovalDetailRespVO.ActivityNode> activityNodes;

}
