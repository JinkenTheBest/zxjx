package cn.iocoder.yudao.module.project.service.approval;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTraceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PLAN_INVALID;

/**
 * Read-only approval trace for visible business documents, without approval-center permissions.
 */
@Service
public class ProjectApprovalTraceService {

    @Resource
    private ProjectCostApplyService costApplyService;
    @Resource
    private ProjectMaterialRequisitionService materialRequisitionService;
    @Resource
    private ProjectPlanApprovalService planApprovalService;
    @Resource
    private ProjectOutsourcingOrderService outsourcingOrderService;
    @Resource
    private BpmProcessInstanceService processInstanceService;

    public ProjectApprovalTraceRespVO getCostApplyTrace(Long loginUserId, Long id) {
        ProjectCostApplyDO apply = costApplyService.validateCostApply(id);
        return getTrace(loginUserId, SourceType.COST_APPLY, apply.getApplyNo(), apply.getProcessInstanceId());
    }

    public ProjectApprovalTraceRespVO getMaterialRequisitionTrace(Long loginUserId, Long id) {
        ProjectMaterialRequisitionDO requisition = materialRequisitionService.validateMaterialRequisition(id);
        return getTrace(loginUserId, SourceType.MATERIAL_REQUISITION,
                requisition.getRequisitionNo(), requisition.getProcessInstanceId());
    }

    public ProjectApprovalTraceRespVO getPlanApprovalTrace(Long loginUserId, Long id) {
        ProjectPlanApprovalDO plan = planApprovalService.validatePlanApproval(id);
        return getTrace(loginUserId, SourceType.PLAN_APPROVAL, plan.getPlanNo(), plan.getProcessInstanceId());
    }

    public ProjectApprovalTraceRespVO getOutsourcingOrderTrace(Long loginUserId, Long id) {
        ProjectOutsourcingOrderDO order = outsourcingOrderService.getOrder(id);
        if (order == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        // The linked plan must independently remain visible through its original data-permission path.
        ProjectPlanApprovalDO plan = planApprovalService.validatePlanApproval(order.getPlanApprovalId());
        if (!Objects.equals(order.getProjectId(), plan.getProjectId())) {
            throw exception(OUTSOURCING_PLAN_INVALID);
        }
        return getTrace(loginUserId, SourceType.PLAN_APPROVAL, plan.getPlanNo(), plan.getProcessInstanceId());
    }

    public ProjectApprovalTraceRespVO getMyCostApplyTrace(Long loginUserId, Long id) {
        ProjectCostApplyDO apply = costApplyService.getMyCostApply(loginUserId, id);
        return getTrace(loginUserId, SourceType.COST_APPLY, apply.getApplyNo(), apply.getProcessInstanceId());
    }

    public ProjectApprovalTraceRespVO getMyMaterialRequisitionTrace(Long loginUserId, Long id) {
        ProjectMaterialRequisitionDO requisition = materialRequisitionService.getMyMaterialRequisition(loginUserId, id);
        return getTrace(loginUserId, SourceType.MATERIAL_REQUISITION,
                requisition.getRequisitionNo(), requisition.getProcessInstanceId());
    }

    public ProjectApprovalTraceRespVO getMyPlanApprovalTrace(Long loginUserId, Long id) {
        ProjectPlanApprovalDO plan = planApprovalService.validateMyPlanApproval(loginUserId, id);
        return getTrace(loginUserId, SourceType.PLAN_APPROVAL, plan.getPlanNo(), plan.getProcessInstanceId());
    }

    private ProjectApprovalTraceRespVO getTrace(Long loginUserId, SourceType sourceType, String sourceNo,
            String processInstanceId) {
        ProjectApprovalTraceRespVO result = new ProjectApprovalTraceRespVO();
        result.setSourceType(sourceType.getType());
        result.setSourceNo(sourceNo);
        result.setActivityNodes(Collections.emptyList());
        if (StrUtil.isBlank(processInstanceId)) {
            return result;
        }
        // Only use this document version's persisted instance; never accept client variables or switch versions.
        BpmApprovalDetailReqVO request = new BpmApprovalDetailReqVO();
        request.setProcessInstanceId(processInstanceId);
        BpmApprovalDetailRespVO detail = processInstanceService.getApprovalDetail(loginUserId, request);
        result.setStarted(true);
        result.setStatus(detail.getStatus());
        result.setActivityNodes(detail.getActivityNodes());
        return result;
    }

    @Getter
    @RequiredArgsConstructor
    private enum SourceType {
        COST_APPLY("cost-apply"),
        MATERIAL_REQUISITION("material-requisition"),
        PLAN_APPROVAL("plan-approval");

        private final String type;
    }

}
