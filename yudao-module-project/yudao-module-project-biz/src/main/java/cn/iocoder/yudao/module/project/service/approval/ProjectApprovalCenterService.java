package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRejectReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskDetailRespVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;

import javax.validation.Valid;

public interface ProjectApprovalCenterService {

    String APPLICATION_TYPE_COST_APPLY = "cost_apply";
    String APPLICATION_TYPE_MATERIAL_REQUISITION = "material_requisition";
    String APPLICATION_TYPE_PLAN_APPROVAL = "plan_approval";
    String APPLICATION_TYPE_INBOUND_REVERSAL = "inbound_reversal";
    String APPLICATION_TYPE_STOCK_COST_ADJUSTMENT = "stock_cost_adjustment";

    PageResult<ProjectApprovalTaskRespVO> getTodoTaskPage(Long userId, ProjectApprovalTaskPageReqVO pageReqVO);

    PageResult<ProjectApprovalTaskRespVO> getDoneTaskPage(Long userId, ProjectApprovalTaskPageReqVO pageReqVO);

    ProjectApprovalTaskDetailRespVO getTaskDetail(Long userId, String processInstanceId, String taskId);

    void approveTask(Long userId, @Valid BpmTaskApproveReqVO reqVO);

    void rejectTask(Long userId, @Valid BpmTaskRejectReqVO reqVO);

}
