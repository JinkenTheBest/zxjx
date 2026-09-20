package cn.iocoder.yudao.module.project.service.plan;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PLAN_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PLAN_NOT_APPROVED;

@Service
@Validated
public class ProjectOutsourcingPlanGateServiceImpl implements ProjectOutsourcingPlanGateService {

    private static final String OUTSOURCING_PLAN_TYPE = "outsourcing";

    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;

    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public ProjectPlanApprovalDO validateApprovedOutsourcingPlanForUpdate(Long planApprovalId, Long projectId) {
        if (projectBaseMapper.selectByIdForApplication(projectId) == null) {
            throw exception(OUTSOURCING_PLAN_INVALID);
        }
        ProjectPlanApprovalDO planApproval = DataPermissionUtils.executeIgnore(
                () -> projectPlanApprovalMapper.selectById(planApprovalId));
        validatePlan(planApproval, planApprovalId, projectId);
        ProjectPlanApprovalDO lockedPlanApproval = DataPermissionUtils.executeIgnore(
                () -> projectPlanApprovalMapper.selectByIdForUpdate(planApprovalId));
        validatePlan(lockedPlanApproval, planApprovalId, projectId);
        return lockedPlanApproval;
    }

    private void validatePlan(ProjectPlanApprovalDO planApproval, Long planApprovalId, Long projectId) {
        if (planApproval == null
                || ObjectUtil.notEqual(planApprovalId, planApproval.getId())
                || ObjectUtil.notEqual(projectId, planApproval.getProjectId())
                || (!OUTSOURCING_PLAN_TYPE.equals(planApproval.getPlanType())
                    && !"外协".equals(planApproval.getPlanType()))) {
            throw exception(OUTSOURCING_PLAN_INVALID);
        }
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.APPROVED.getStatus(), planApproval.getStatus())) {
            throw exception(OUTSOURCING_PLAN_NOT_APPROVED);
        }
    }

}
