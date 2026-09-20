package cn.iocoder.yudao.module.project.service.plan;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_STATUS_INVALID;

@Service
@Validated
public class ProjectPlanApprovalGateServiceImpl implements ProjectPlanApprovalGateService {

    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;

    @Override
    public void validateApprovedPlan(Long projectId, Long planApprovalId) {
        if (planApprovalId == null) {
            return;
        }
        // 关联已通过计划不要求同一申请人；仅忽略这一条查询的数据范围，租户/逻辑删除过滤保留。
        ProjectPlanApprovalDO planApproval = DataPermissionUtils.executeIgnore(
                () -> projectPlanApprovalMapper.selectById(planApprovalId));
        if (planApproval == null || ObjectUtil.notEqual(projectId, planApproval.getProjectId())) {
            throw exception(PLAN_APPROVAL_NOT_EXISTS);
        }
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.APPROVED.getStatus(), planApproval.getStatus())) {
            throw exception(PLAN_APPROVAL_STATUS_INVALID);
        }
    }

}
