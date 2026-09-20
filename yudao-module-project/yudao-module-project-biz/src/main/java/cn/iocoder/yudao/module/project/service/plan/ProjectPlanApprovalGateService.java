package cn.iocoder.yudao.module.project.service.plan;

/**
 * Validates whether an optional plan approval can authorize a project application.
 */
public interface ProjectPlanApprovalGateService {

    void validateApprovedPlan(Long projectId, Long planApprovalId);

}
