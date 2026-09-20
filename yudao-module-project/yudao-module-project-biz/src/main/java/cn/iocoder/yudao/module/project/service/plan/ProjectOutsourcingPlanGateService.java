package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;

/**
 * Validates and locks an approved outsourcing plan for aggregate updates.
 */
public interface ProjectOutsourcingPlanGateService {

    ProjectPlanApprovalDO validateApprovedOutsourcingPlanForUpdate(Long planApprovalId, Long projectId);

}
