package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;

import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;

public interface ProjectPlanApprovalService {

    Long createPlanApproval(Long loginUserId, Long loginDeptId, ProjectPlanApprovalSaveReqVO createReqVO);

    void updatePlanApproval(Long loginUserId, Long loginDeptId, ProjectPlanApprovalSaveReqVO updateReqVO);

    void submitPlanApproval(Long loginUserId, Long loginDeptId, Long id,
            Map<String, List<Long>> startUserSelectAssignees);

    void deletePlanApproval(Long loginUserId, Long loginDeptId, Long id);

    void withdrawPlanApproval(Long loginUserId, Long loginDeptId, Long id, String reason);

    void approvePlanApproval(String processInstanceId, Long operatorUserId, String approvalOpinion);

    void rejectPlanApproval(String processInstanceId, Long operatorUserId, String reason);

    void markFirstApprovalNodeCompleted(String processInstanceId, String taskId, String taskDefinitionKey,
            Long tenantId, LocalDateTime completedAt);

    ProjectPlanApprovalDO getPlanApproval(Long id);

    ProjectPlanApprovalDO validatePlanApproval(Long id);

    ProjectPlanApprovalDO validateMyPlanApproval(Long applicantUserId, Long id);

    PageResult<ProjectPlanApprovalDO> getPlanApprovalPage(ProjectPlanApprovalPageReqVO pageReqVO);

    PageResult<ProjectPlanApprovalDO> getMyPlanApprovalPage(ProjectPlanApprovalPageReqVO pageReqVO);

}
